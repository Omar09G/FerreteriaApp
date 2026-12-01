package mx.ferreteria.api.notif.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;

import mx.ferreteria.api.common.error.ValidacionException;
import mx.ferreteria.api.common.i18n.ErrorCode;
import mx.ferreteria.api.notif.entity.NotificacionJob;
import mx.ferreteria.api.notif.repo.NotificacionJobRepository;
import mx.ferreteria.api.seg.repo.InformeDestinatarioRepository;
import mx.ferreteria.api.seg.repo.InformeDestinatarioRepository.DestinatarioInforme;
import mx.ferreteria.api.ven.dto.ReportDtos;
import mx.ferreteria.api.ven.service.ReporteService;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProductosSinMovInformeServiceTest {

    @Mock
    ReporteService reporteService;
    @Mock
    InformeDestinatarioRepository destinatarioRepo;
    @Mock
    NotificacionJobService jobService;
    @Mock
    NotificacionJobRepository jobRepo;
    @Mock
    ObjectProvider<EmailNotificacionSender> emailProvider;
    @Mock
    ObjectProvider<WhatsAppNotificacionSender> whatsappProvider;
    @Mock
    EmailNotificacionSender emailSender;
    @Mock
    WhatsAppNotificacionSender whatsappSender;
    @Mock
    BandejaService bandejaService;

    private ProductosSinMovInformeService service() {
        return new ProductosSinMovInformeService(reporteService, destinatarioRepo,
                jobService, jobRepo, emailProvider, whatsappProvider, bandejaService);
    }

    private static ReportDtos.ProductosSinMovimientoResponse fila(String codigo) {
        return new ReportDtos.ProductosSinMovimientoResponse(1L, codigo, "Tornillo",
                "Fijación", new BigDecimal("10"), new BigDecimal("2.50"),
                new BigDecimal("25.00"), LocalDate.of(2026, 9, 1), 90L, "ALTA", null);
    }

    private NotificacionJob job(String estado) {
        return NotificacionJob.builder().jobId(9L)
                .tipo(NotificacionJob.TIPO_PRODUCTOS_SIN_MOV)
                .refTipo(NotificacionJob.REF_SINMOV).refId(1L)
                .estado(estado).build();
    }

    @Test
    @DisplayName("enviar con filas: Excel por correo y resumen por WhatsApp")
    void enviar_conRegistros_ok() {
        var job = job(NotificacionJob.ESTADO_PENDIENTE);
        when(jobService.crearProductosSinMov(any())).thenReturn(job);
        when(reporteService.productosSinMovimiento())
                .thenReturn(List.of(fila("T-1"), fila("T-2")));
        when(destinatarioRepo.findGerentesYAdministradores()).thenReturn(List.of(
                new DestinatarioInforme("g@x.mx", "5215500000001")));
        when(emailProvider.getIfAvailable()).thenReturn(emailSender);
        when(whatsappProvider.getIfAvailable()).thenReturn(whatsappSender);
        when(whatsappSender.sendTexto(anyString(), anyString())).thenReturn(true);

        var r = service().enviar();

        assertThat(r.destinatarios()).isEqualTo(1);
        assertThat(r.emailsEnviados()).isEqualTo(1);
        assertThat(r.whatsappsEnviados()).isEqualTo(1);
        assertThat(r.productos()).isEqualTo(2);
        assertThat(r.dineroDetenido()).isEqualByComparingTo("50.00");
        verify(emailSender).sendProductosSinMov(eq("g@x.mx"), any(), eq(2),
                eq(new BigDecimal("50.00")), any(), anyString());
        verify(whatsappSender).sendTexto(eq("5215500000001"), anyString());
        verify(jobService).marcarEnviada(eq(job), eq(null));
    }

    @Test
    @DisplayName("sin filas: no envía nada pero audita ENVIADA")
    void enviar_sinRegistros_ok() {
        var job = job(NotificacionJob.ESTADO_PENDIENTE);
        when(jobService.crearProductosSinMov(any())).thenReturn(job);
        when(reporteService.productosSinMovimiento()).thenReturn(List.of());

        var r = service().enviar();

        assertThat(r.productos()).isZero();
        verify(emailSender, never()).sendProductosSinMov(anyString(), any(), anyInt(),
                any(), any(), anyString());
        verify(jobService).marcarEnviada(eq(job), eq(null));
    }

    @Test
    @DisplayName("sin destinatarios con correo: 422 SINMOV_SIN_DESTINATARIOS")
    void enviar_sinDestinatarios_422() {
        var job = job(NotificacionJob.ESTADO_PROCESANDO);
        when(jobService.crearProductosSinMov(any())).thenReturn(job);
        when(reporteService.productosSinMovimiento())
                .thenReturn(List.of(fila("T-1")));
        when(destinatarioRepo.findGerentesYAdministradores()).thenReturn(List.of());

        assertThatThrownBy(() -> service().enviar())
                .isInstanceOfSatisfying(ValidacionException.class,
                        e -> assertThat(e.errorCode())
                                .isEqualTo(ErrorCode.SINMOV_SIN_DESTINATARIOS));
        verify(jobService).marcarError(eq(job), anyString());
    }

    @Test
    @DisplayName("estado sin job: yaEnviado=false; con job ENVIADA: true")
    void estado_ramos() {
        when(jobRepo.findByTipoAndRefId(eq(NotificacionJob.TIPO_PRODUCTOS_SIN_MOV), any()))
                .thenReturn(Optional.empty());
        assertThat(service().estado().yaEnviado()).isFalse();

        var enviado = job(NotificacionJob.ESTADO_ENVIADA);
        when(jobRepo.findByTipoAndRefId(eq(NotificacionJob.TIPO_PRODUCTOS_SIN_MOV), any()))
                .thenReturn(Optional.of(enviado));
        assertThat(service().estado().yaEnviado()).isTrue();
    }
}
