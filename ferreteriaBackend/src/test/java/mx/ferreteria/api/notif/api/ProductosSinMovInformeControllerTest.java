package mx.ferreteria.api.notif.api;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import mx.ferreteria.api.common.error.DbErrorTranslator;
import mx.ferreteria.api.common.web.WebMvcTestProps;
import mx.ferreteria.api.notif.dto.InformesSemanalesDtos.SinMovEnvioResponse;
import mx.ferreteria.api.notif.dto.InformesSemanalesDtos.SinMovEstadoResponse;
import mx.ferreteria.api.notif.service.ProductosSinMovInformeService;

@WebMvcTest(controllers = ProductosSinMovInformeController.class, excludeAutoConfiguration = SecurityAutoConfiguration.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({ DbErrorTranslator.class, WebMvcTestProps.class,
        ProductosSinMovInformeControllerTest.SliceConfig.class })
@MockitoBean(types = { mx.ferreteria.api.common.security.JwtAuthFilter.class,
                mx.ferreteria.api.common.security.RestAuthEntryPoint.class,
                mx.ferreteria.api.common.security.JwtService.class })
class ProductosSinMovInformeControllerTest {

        @Autowired
        MockMvc mvc;

        @MockitoBean
        ProductosSinMovInformeService sinMovService;

        @org.springframework.boot.test.context.TestConfiguration
        static class SliceConfig {
                @org.springframework.context.annotation.Bean
                mx.ferreteria.api.common.web.RequestIdProperties requestIdProperties() {
                        return new mx.ferreteria.api.common.web.RequestIdProperties(
                                        mx.ferreteria.api.common.web.RequestIdProperties.Mode.GENERATE);
                }
        }

        @Test
        @DisplayName("POST /api/v1/reportes/productos-sin-movimiento/informe -> 200")
        void enviar_returns200() throws Exception {
                var r = new SinMovEnvioResponse(LocalDate.of(2026, 11, 23), 2, 2, 1,
                                10, new BigDecimal("250.00"));
                when(sinMovService.enviar()).thenReturn(r);

                mvc.perform(post("/api/v1/reportes/productos-sin-movimiento/informe"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.success").value(true))
                                .andExpect(jsonPath("$.data.destinatarios").value(2))
                                .andExpect(jsonPath("$.data.productos").value(10));
        }

        @Test
        @DisplayName("GET .../informe/estado -> 200 con yaEnviado")
        void estado_returns200() throws Exception {
                var r = new SinMovEstadoResponse(LocalDate.of(2026, 11, 23), false,
                                null, null);
                when(sinMovService.estado()).thenReturn(r);

                mvc.perform(get("/api/v1/reportes/productos-sin-movimiento/informe/estado"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.success").value(true))
                                .andExpect(jsonPath("$.data.yaEnviado").value(false));
        }
}
