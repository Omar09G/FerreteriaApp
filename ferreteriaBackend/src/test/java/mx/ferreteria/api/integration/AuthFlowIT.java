package mx.ferreteria.api.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import mx.ferreteria.api.common.security.OtpProperties;
import mx.ferreteria.api.notif.service.WhatsAppMockBandeja;

/**
 * DoD: login en dos fases (password → OTP) contra PG real con el esquema
 * migrado por Flyway y roles semilla. El OTP viaja por WhatsApp mock
 * (bandeja en memoria, sin SMTP ni proveedor real). Sin docker/podman socket
 * se salta automáticamente (CI sí lo ejecuta).
 */
@Testcontainers(disabledWithoutDocker = true)
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuthFlowIT {

    @Container
    @SuppressWarnings("resource")
    static PostgreSQLContainer<?> pg =
            new PostgreSQLContainer<>("postgres:17-alpine").withDatabaseName("ferreteria");

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", pg::getJdbcUrl);
        r.add("spring.datasource.username", pg::getUsername);
        r.add("spring.datasource.password", pg::getPassword);
        r.add("app.jwt.secret", () -> "0123456789abcdef0123456789abcdef");
        r.add("app.rate-limit.enabled", () -> "false");
        r.add("app.auth.otp.max-intentos", () -> "5");
    }

    @Autowired
    TestRestTemplate rest;

    @LocalServerPort
    int serverPort;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    OtpProperties otpProperties;

    @Autowired
    WhatsAppMockBandeja bandeja;

    int usuarioId;
    private static String csrfToken;
    private static final Map<String, String> cookies = new LinkedHashMap<>();
    private CloseableHttpClient httpClient;

    @BeforeEach
    void seedUser() {
        httpClient = HttpClients.custom()
                .disableAutomaticRetries()
                .disableCookieManagement()
                .build();
        rest.getRestTemplate().setRequestFactory(new HttpComponentsClientHttpRequestFactory(httpClient));
        cookies.keySet().removeIf(nombre -> !"XSRF-TOKEN".equals(nombre));
        csrfToken = cookies.get("XSRF-TOKEN");
        var encoder = new BCryptPasswordEncoder();
        String hash = encoder.encode("Secreta123");
        jdbc.update("DELETE FROM seg.otp_desafios WHERE usuario_id IN "
                + "(SELECT usuario_id FROM seg.usuarios WHERE username='testuser')");
        jdbc.update("DELETE FROM seg.refresh_tokens WHERE usuario_id IN "
                + "(SELECT usuario_id FROM seg.usuarios WHERE username='testuser')");
        jdbc.update("DELETE FROM seg.sesiones WHERE usuario_id IN "
                + "(SELECT usuario_id FROM seg.usuarios WHERE username='testuser')");
        jdbc.update("DELETE FROM seg.usuario_roles WHERE usuario_id IN "
                + "(SELECT usuario_id FROM seg.usuarios WHERE username='testuser')");
        jdbc.update("DELETE FROM seg.usuarios WHERE username='testuser'");
        jdbc.update("DELETE FROM rh.empleados WHERE email='test@ferreteria.local'");
        Integer puestoId = jdbc.queryForObject(
                "SELECT puesto_id FROM cat.puestos WHERE nombre='Auxiliar administrativo'",
                Integer.class);
        Integer empleadoId = jdbc.queryForObject("""
                INSERT INTO rh.empleados (puesto_id, nombre, apellido_p, telefono, whatsapp, email)
                VALUES (?, 'Test', 'User', '5551234567', '5551234567', 'test@ferreteria.local')
                RETURNING empleado_id
                """, Integer.class, puestoId);
        jdbc.update("""
                INSERT INTO seg.usuarios (username, email, password_hash, activo, empleado_id)
                VALUES ('testuser', 'test@ferreteria.local', ?, true, ?)
                """, hash, empleadoId);
        usuarioId = jdbc.queryForObject(
                "SELECT usuario_id FROM seg.usuarios WHERE username='testuser'", Integer.class);
        Integer rolId = jdbc.queryForObject(
                "SELECT rol_id FROM seg.roles WHERE clave='ADMINISTRADOR'", Integer.class);
        jdbc.update("INSERT INTO seg.usuario_roles (usuario_id, rol_id) VALUES (?, ?)",
                usuarioId, rolId);
        bandeja.limpiar();
        ensureCsrfToken();
    }

    @AfterEach
    void cerrarClienteHttp() throws java.io.IOException {
        if (httpClient != null) {
            httpClient.close();
        }
    }

    private void ensureCsrfToken() {
        if (csrfToken != null) {
            return;
        }
        var csrf = rest.getForEntity("/api/v1/auth/csrf-init", String.class);
        assertThat(csrf.getStatusCode().is2xxSuccessful()).isTrue();
        rememberCookies(csrf);
        assertThat(csrfToken).as("csrf-init debe emitir XSRF-TOKEN").isNotBlank();
    }

    private void rememberCookies(ResponseEntity<String> response) {
        var responseCookies = response.getHeaders().get(HttpHeaders.SET_COOKIE);
        if (responseCookies == null) {
            return;
        }
        for (String cookie : responseCookies) {
            String pair = cookie.split(";", 2)[0];
            int separador = pair.indexOf('=');
            if (separador < 0) {
                continue;
            }
            String nombre = pair.substring(0, separador);
            String valor = pair.substring(separador + 1);
            boolean eliminada = valor.isBlank() || cookie.toLowerCase().contains("max-age=0");
            if (eliminada) {
                cookies.remove(nombre);
            } else {
                cookies.put(nombre, valor);
            }
            if ("XSRF-TOKEN".equals(nombre)) {
                csrfToken = eliminada ? null : valor;
            }
        }
    }

    private <T> HttpEntity<T> withCookies(HttpEntity<T> request) {
        HttpHeaders headers = new HttpHeaders();
        headers.putAll(request.getHeaders());
        if (!cookies.isEmpty()) {
            String value = cookies.entrySet().stream()
                    .map(cookie -> cookie.getKey() + "=" + cookie.getValue())
                    .collect(Collectors.joining("; "));
            headers.set(HttpHeaders.COOKIE, value);
        }
        return new HttpEntity<>(request.getBody(), headers);
    }

    private ResponseEntity<String> postJson(String path, HttpEntity<?> request) {
        ResponseEntity<String> response = rest.postForEntity(path, withCookies(request), String.class);
        rememberCookies(response);
        return response;
    }

    private HttpHeaders json() {
        ensureCsrfToken();
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        if (csrfToken != null) {
            h.set("X-XSRF-TOKEN", csrfToken);
        }
        return h;
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    record ChallengeResp(String challengeId, List<String> canales) { }

    record TokenResp(String accessToken, MeInner usuario) { }

    record MeInner(String username, java.util.List<String> roles) { }

    private final com.fasterxml.jackson.databind.ObjectMapper om =
            new com.fasterxml.jackson.databind.ObjectMapper();

    private ChallengeResp challenge(String json) {
        try {
            var node = om.readTree(json);
            return new ChallengeResp(node.path("challengeId").asText(),
                    om.readValue(node.path("canales").toString(), java.util.List.class));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private TokenResp tokens(String json) {
        try {
            var node = om.readTree(json);
            return new TokenResp(node.path("accessToken").asText(),
                    new MeInner(node.path("usuario").path("username").asText(),
                            om.readValue(node.path("usuario").path("roles").toString(),
                                    java.util.List.class)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Flujo completo: login → challenge → OTP por WhatsApp → sesión. */
    private TokenResp loginConOtp() {
        var okReq = new HttpEntity<>(
                "{\"username\":\"testuser\",\"password\":\"Secreta123\"}", json());
        var ok = postJson("/api/v1/auth/login", okReq);
        assertThat(ok.getStatusCode().value()).as("respuesta de login: %s", ok.getBody())
                .isEqualTo(200);
        ChallengeResp ch = challenge(body(ok));
        assertThat(ch.challengeId()).isNotBlank();
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM seg.otp_desafios WHERE challenge_id = ?",
                Integer.class, ch.challengeId())).isEqualTo(1);
        assertThat(ch.canales()).contains("email", "whatsapp");

        var envReq = new HttpEntity<>(
                "{\"challengeId\":\"" + ch.challengeId() + "\",\"canal\":\"whatsapp\"}",
                json());
        var env = postJson("/api/v1/auth/otp/enviar", envReq);
        assertThat(env.getStatusCode().value()).as("respuesta de otp/enviar: %s", env.getBody())
                .isEqualTo(200);

        assertThat(bandeja.mensajes()).hasSize(1);
        Matcher m = Pattern.compile("(\\d{6})")
                .matcher(bandeja.mensajes().get(0).asunto());
        assertThat(m.find()).isTrue();
        String codigo = m.group(1);

        var verReq = new HttpEntity<>(
                "{\"challengeId\":\"" + ch.challengeId() + "\",\"codigo\":\"" + codigo + "\"}",
                json());
        var ver = postJson("/api/v1/auth/otp/verificar", verReq);
        assertThat(ver.getStatusCode().value()).isEqualTo(200);
        TokenResp t = tokens(body(ver));
        assertThat(t.accessToken()).isNotBlank();
        assertThat(t.usuario().username()).isEqualTo("testuser");
        assertThat(t.usuario().roles()).containsExactly("ADMINISTRADOR");
        return t;
    }

    private static String body(
            org.springframework.http.ResponseEntity<String> r) {
        String json = r.getBody();
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper()
                    .readTree(json).path("data").toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    @DisplayName("CSRF inválido conserva 403 sin convertirse en TOKEN_EXPIRADO")
    void csrfInvalidoConserva403() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        var response = postJson("/api/v1/auth/otp/enviar",
                new HttpEntity<>("{\"challengeId\":\"invalido\",\"canal\":\"whatsapp\"}", headers));

        assertThat(response.getStatusCode().value())
                .as("respuesta de CSRF inválido: %s", response.getBody()).isEqualTo(403);
    }

    @Test
    @DisplayName("login -> OTP -> me(roles) -> logout -> refresh rechazado; mala pass -> 401")
    void fullAuthFlow() {
        // 1. password incorrecta
        var badReq = new HttpEntity<>(
                "{\"username\":\"testuser\",\"password\":\"mala\"}", json());
        var bad = postJson("/api/v1/auth/login", badReq);
        assertThat(bad.getStatusCode().value()).isEqualTo(401);
        assertThat(bad.getBody()).contains("CREDENCIALES_INVALIDAS");

        // 2. login feliz en dos fases
        TokenResp t = loginConOtp();

        // 3. me con Bearer
        HttpHeaders authed = json();
        authed.set(HttpHeaders.AUTHORIZATION, bearer(t.accessToken()));
        var me = rest.exchange("/api/v1/auth/me", org.springframework.http.HttpMethod.GET,
                new HttpEntity<>(authed), String.class);
        assertThat(me.getStatusCode().value()).isEqualTo(200);
        assertThat(me.getBody()).contains("testuser");

        // 4. me SIN token -> 401 TOKEN_EXPIRADO
        var anon = new TestRestTemplate().getForEntity(
                "http://localhost:" + serverPort + "/api/v1/auth/me", String.class);
        assertThat(anon.getStatusCode().value()).as("respuesta anónima: %s", anon.getBody())
                .isEqualTo(401);
        assertThat(anon.getBody()).contains("TOKEN_EXPIRADO");

        // 5. logout revoca (cookie rt viaja sola); refresh posterior falla
        var out = postJson("/api/v1/auth/logout", new HttpEntity<>("{}", json()));
        assertThat(out.getStatusCode().value()).isEqualTo(200);
        var afterLogout = postJson("/api/v1/auth/refresh", new HttpEntity<>("{}", json()));
        assertThat(afterLogout.getStatusCode().value()).isEqualTo(401);

        // 6. sesión registrada con inicio y cerrada por logout
        Integer sesiones = jdbc.queryForObject(
                "SELECT count(*) FROM seg.sesiones WHERE usuario_id=" + usuarioId
                + " AND fin IS NOT NULL AND cerrada_por_logout", Integer.class);
        assertThat(sesiones).isEqualTo(1);

        // 7. el desafío quedó consumido (un solo uso)
        Integer consumidos = jdbc.queryForObject(
                "SELECT count(*) FROM seg.otp_desafios WHERE usuario_id=" + usuarioId
                + " AND consumido_en IS NOT NULL", Integer.class);
        assertThat(consumidos).isEqualTo(1);
    }

    @Test
    @DisplayName("segundo equipo: challenge avisa sesionActiva, verificar sin forzar da 409 y con forzar hace takeover con aviso")
    void takeoverRequiereConfirmacion() {
        loginConOtp();
        bandeja.limpiar();

        // segundo login: el desafío informa que hay sesión activa en otro equipo
        var okReq = new HttpEntity<>(
                "{\"username\":\"testuser\",\"password\":\"Secreta123\"}", json());
        var ok = postJson("/api/v1/auth/login", okReq);
        assertThat(ok.getStatusCode().value()).isEqualTo(200);
        String challengeJson = body(ok);
        ChallengeResp ch;
        try {
            var node = om.readTree(challengeJson);
            ch = new ChallengeResp(node.path("challengeId").asText(),
                    om.readValue(node.path("canales").toString(), java.util.List.class));
            assertThat(node.path("sesionActiva").asBoolean()).isTrue();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }

        var envReq = new HttpEntity<>("{\"challengeId\":\"" + ch.challengeId()
                + "\",\"canal\":\"whatsapp\"}", json());
        assertThat(postJson("/api/v1/auth/otp/enviar", envReq)
                .getStatusCode().value()).isEqualTo(200);
        assertThat(bandeja.mensajes()).hasSize(1);
        Matcher m = Pattern.compile("(\\d{6})")
                .matcher(bandeja.mensajes().get(0).asunto());
        assertThat(m.find()).isTrue();
        String codigo = m.group(1);
        bandeja.limpiar();

        // sin confirmación: 409 SESION_ACTIVA y el desafío sigue válido
        var sinForzar = new HttpEntity<>("{\"challengeId\":\"" + ch.challengeId()
                + "\",\"codigo\":\"" + codigo + "\"}", json());
        var r409 = postJson("/api/v1/auth/otp/verificar", sinForzar);
        assertThat(r409.getStatusCode().value()).isEqualTo(409);
        assertThat(r409.getBody()).contains("SESION_ACTIVA");

        // con confirmación: takeover (200) + aviso de cierre por whatsapp
        var conForzar = new HttpEntity<>("{\"challengeId\":\"" + ch.challengeId()
                + "\",\"codigo\":\"" + codigo + "\",\"forzarCierre\":true}", json());
        var ok2 = postJson("/api/v1/auth/otp/verificar", conForzar);
        assertThat(ok2.getStatusCode().value()).as("respuesta de takeover: %s", ok2.getBody())
                .isEqualTo(200);
        TokenResp t2 = tokens(body(ok2));
        assertThat(t2.accessToken()).isNotBlank();
        assertThat(bandeja.mensajes()).hasSize(1);
        assertThat(bandeja.mensajes().get(0).asunto()).contains("sesión se cerró");

        // la sesión anterior quedó cerrada en la bitácora (solo la nueva sigue abierta)
        Integer abiertas = jdbc.queryForObject(
                "SELECT count(*) FROM seg.sesiones WHERE usuario_id=" + usuarioId
                + " AND fin IS NULL", Integer.class);
        assertThat(abiertas).isEqualTo(1);
        // sin base GeoIP en tests la ubicación queda null (fail-open)
        String ciudad = jdbc.queryForObject(
                "SELECT ciudad FROM seg.sesiones WHERE usuario_id=" + usuarioId
                + " AND fin IS NULL", String.class);
        assertThat(ciudad).isNull();
    }

    @Test
    @DisplayName("OTP erróneo repetido agota intentos; refresh rota revocando el hash viejo")
    void otpAgotadoYRefreshRotation() {
        assertThat(otpProperties.maxIntentos()).as("límite OTP de AuthFlowIT").isEqualTo(5);
        var okReq = new HttpEntity<>(
                "{\"username\":\"testuser\",\"password\":\"Secreta123\"}", json());
        var login = postJson("/api/v1/auth/login", okReq);
        assertThat(login.getStatusCode().value()).as("respuesta de login: %s", login.getBody())
                .isEqualTo(200);
        ChallengeResp ch = challenge(body(login));
        assertThat(ch.challengeId()).isNotBlank();
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM seg.otp_desafios WHERE challenge_id = ?",
                Integer.class, ch.challengeId())).isEqualTo(1);
        var envReq = new HttpEntity<>("{\"challengeId\":\"" + ch.challengeId()
                + "\",\"canal\":\"whatsapp\"}", json());
        var env = postJson("/api/v1/auth/otp/enviar", envReq);
        assertThat(env.getStatusCode().value()).as("respuesta de otp/enviar: %s", env.getBody())
                .isEqualTo(200);
        // 5 intentos erróneos agotan el desafío (los 4 primeros 401, el último 429)
        for (int i = 0; i < 5; i++) {
            var verReq = new HttpEntity<>("{\"challengeId\":\"" + ch.challengeId()
                    + "\",\"codigo\":\"00000" + i + "\"}", json());
            var ver = postJson("/api/v1/auth/otp/verificar", verReq);
            assertThat(jdbc.queryForObject(
                    "SELECT intentos FROM seg.otp_desafios WHERE challenge_id = ?",
                    Integer.class, ch.challengeId())).as("intentos persistidos tras paso %d", i)
                    .isEqualTo(i + 1);
            assertThat(ver.getStatusCode().value())
                    .as("respuesta de intento %d: %s", i, ver.getBody())
                    .isEqualTo(i < 4 ? 401 : 429);
            assertThat(ver.getBody()).contains(i < 4 ? "OTP_INVALIDO" : "OTP_AGOTADO");
        }
        bandeja.limpiar();

        // nuevo login + OTP válido para la parte de rotación
        TokenResp t1 = loginConOtp();
        var req = new HttpEntity<>("{}", json());
        TokenResp t2 = tokens(body(postJson("/api/v1/auth/refresh", req)));
        assertThat(t2.accessToken()).isNotBlank();
        assertThat(t2.accessToken()).isNotEqualTo(t1.accessToken());
    }
}
