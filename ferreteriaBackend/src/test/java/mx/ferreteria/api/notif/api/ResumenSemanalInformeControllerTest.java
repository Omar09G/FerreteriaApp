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
import mx.ferreteria.api.notif.dto.InformesSemanalesDtos.ResumenSemanalEnvioResponse;
import mx.ferreteria.api.notif.dto.InformesSemanalesDtos.ResumenSemanalEstadoResponse;
import mx.ferreteria.api.notif.service.ResumenSemanalInformeService;

@WebMvcTest(controllers = ResumenSemanalInformeController.class, excludeAutoConfiguration = SecurityAutoConfiguration.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({ DbErrorTranslator.class, WebMvcTestProps.class,
        ResumenSemanalInformeControllerTest.SliceConfig.class })
@MockitoBean(types = { mx.ferreteria.api.common.security.JwtAuthFilter.class,
                mx.ferreteria.api.common.security.RestAuthEntryPoint.class,
                mx.ferreteria.api.common.security.JwtService.class })
class ResumenSemanalInformeControllerTest {

        @Autowired
        MockMvc mvc;

        @MockitoBean
        ResumenSemanalInformeService resumenService;

        @org.springframework.boot.test.context.TestConfiguration
        static class SliceConfig {
                @org.springframework.context.annotation.Bean
                mx.ferreteria.api.common.web.RequestIdProperties requestIdProperties() {
                        return new mx.ferreteria.api.common.web.RequestIdProperties(
                                        mx.ferreteria.api.common.web.RequestIdProperties.Mode.GENERATE);
                }
        }

        @Test
        @DisplayName("POST /api/v1/reportes/resumen-semanal/informe -> 200")
        void enviar_returns200() throws Exception {
                var r = new ResumenSemanalEnvioResponse(LocalDate.of(2026, 11, 23),
                                LocalDate.of(2026, 11, 27), 2, 2, 1,
                                new BigDecimal("15000.00"), 10, 10);
                when(resumenService.enviar(null, null)).thenReturn(r);

                mvc.perform(post("/api/v1/reportes/resumen-semanal/informe"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.success").value(true))
                                .andExpect(jsonPath("$.data.destinatarios").value(2))
                                .andExpect(jsonPath("$.data.topProductos").value(10));
        }

        @Test
        @DisplayName("GET .../informe/estado -> 200 con yaEnviado")
        void estado_returns200() throws Exception {
                var r = new ResumenSemanalEstadoResponse(LocalDate.of(2026, 11, 23),
                                LocalDate.of(2026, 11, 27), false, null, null);
                when(resumenService.estado()).thenReturn(r);

                mvc.perform(get("/api/v1/reportes/resumen-semanal/informe/estado"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.success").value(true))
                                .andExpect(jsonPath("$.data.yaEnviado").value(false));
        }
}
