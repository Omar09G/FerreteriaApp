package mx.ferreteria.api.seg.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class AuthArtifactPurgeBatchIT {

    @Container
    @SuppressWarnings("resource")
    static PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:17-alpine").withDatabaseName("ferreteria");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    AuthArtifactPurgeBatch purgeBatch;

    private int usuarioId;
    private String prefijo;
    private int siguienteChallenge;

    @BeforeEach
    void crearUsuarioDePrueba() {
        prefijo = "purga-it-" + UUID.randomUUID().toString().substring(0, 8);
        usuarioId = jdbc.queryForObject("""
                INSERT INTO seg.usuarios (username, password_hash)
                VALUES (?, 'hash-de-prueba')
                RETURNING usuario_id
                """, Integer.class, prefijo);
    }

    @Test
    @DisplayName("solo elimina artefactos de autenticación fuera de retención y limita el lote a 1000")
    void purgarLote_respetaRetencionYLimite() {
        insertarDesafiosOtp(1_002, Instant.now().minus(31, ChronoUnit.DAYS));
        insertarDesafiosOtp(1, Instant.now().minus(29, ChronoUnit.DAYS));
        insertarRefreshToken("expired", Instant.now().minus(91, ChronoUnit.DAYS), null);
        insertarRefreshToken("recent", Instant.now().minus(89, ChronoUnit.DAYS), null);
        insertarRefreshToken("revoked-future", Instant.now().plus(30, ChronoUnit.DAYS),
                Instant.now().minus(91, ChronoUnit.DAYS));
        insertarRefreshToken("active", Instant.now().plus(30, ChronoUnit.DAYS), null);

        AuthArtifactPurgeBatch.ResultadoLote primerLote = purgeBatch.purgarLote(1_000);

        assertThat(primerLote.bloqueoAdquirido()).isTrue();
        assertThat(primerLote.desafiosOtp()).isEqualTo(1_000);
        assertThat(primerLote.refreshTokens()).isEqualTo(1);
        assertThat(contarDesafiosExpirados(30)).isEqualTo(2);
        assertThat(contarTokens()).isEqualTo(3);

        AuthArtifactPurgeBatch.ResultadoLote segundoLote = purgeBatch.purgarLote(1_000);

        assertThat(segundoLote.desafiosOtp()).isEqualTo(2);
        assertThat(contarDesafiosExpirados(30)).isZero();
        assertThat(contarTokens()).isEqualTo(3);
    }

    private void insertarDesafiosOtp(int cantidad, Instant expiraEn) {
        int inicio = siguienteChallenge;
        siguienteChallenge += cantidad;
        jdbc.batchUpdate("""
                INSERT INTO seg.otp_desafios (challenge_id, usuario_id, expira_en)
                VALUES (?, ?, ?)
                """, java.util.stream.IntStream.range(inicio, siguienteChallenge)
                .mapToObj(i -> new Object[]{prefijo + "-otp-" + i, usuarioId,
                        java.sql.Timestamp.from(expiraEn)})
                .toList());
    }

    private void insertarRefreshToken(String sufijo, Instant expiraEn, Instant revocadoEn) {
        jdbc.update("""
                INSERT INTO seg.refresh_tokens (usuario_id, token_hash, expires_at, revoked_at)
                VALUES (?, ?, ?, ?)
                """, usuarioId, prefijo + "-refresh-" + sufijo,
                java.sql.Timestamp.from(expiraEn),
                revocadoEn == null ? null : java.sql.Timestamp.from(revocadoEn));
    }

    private int contarDesafiosExpirados(int dias) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM seg.otp_desafios
                WHERE usuario_id = ? AND expira_en < now() - (? * interval '1 day')
                """, Integer.class, usuarioId, dias);
    }

    private int contarTokens() {
        return jdbc.queryForObject("""
                SELECT count(*) FROM seg.refresh_tokens WHERE usuario_id = ?
                """, Integer.class, usuarioId);
    }
}