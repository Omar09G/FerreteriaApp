package mx.ferreteria.api.notif.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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
class ResumenSemanalInformeServiceTest {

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

    private ResumenSemanalInformeService service() {
        return new ResumenSemanalInformeService(reporteService, destinatarioRepo,
                jobService, jobRepo, emailProvider, whatsappProvider, bandejaService);
    }

    private void mockDatos() {
        when(reporteService.resumenDashboard(any(), any()))
                .thenReturn(new ReportDtos.ResumenDashboardResponse(
                        new BigDecimal("15000.00"), 42L, new BigDecimal("357.14"),
                        new BigDecimal("8000"), new BigDecimal("2000"),
                        new BigDecimal("50000"), 5L, 12L, 3L, 2L, 0L, BigDecimal.ZERO));
        when(reporteService.topProductos(any(), any())).thenReturn(List.of(
                new ReportDtos.TopProductoResponse(null, 1L, "T-1", "Tornillo",
                        "Fijación", new BigDecimal("100"), new BigDecimal("2500"),
                        new BigDecimal("1000"), new BigDecimal("1500"), 1L, 1L)));
        when(reporteService.mejoresVendedores(any(), any())).thenReturn(List.of(
                new ReportDtos.MejorVendedorResponse(null, 1, "Ana", 10L,
                        new BigDecimal("5000"), new BigDecimal("500"),
                        new BigDecimal("1500"), 1L, 1L)));
    }

    private NotificacionJob job(String estado) {
        return NotificacionJob.builder().jobId(9L)
                .tipo(NotificacionJob.TIPO_RESUMEN_SEMANAL)
                .refTipo(NotificacionJob.REF_SEMANA).refId(1L)
                .estado(estado).build();
    }

    @Test
    @DisplayName("enviar con ventas: tablas HTML por correo y resumen por WhatsApp")
    void enviar_conVentas_ok() {
        var job = job(NotificacionJob.ESTADO_PENDIENTE);
        when(jobService.crearResumenSemanal(any())).thenReturn(job);
        mockDatos();
        when(destinatarioRepo.findGerentesYAdministradores()).thenReturn(List.of(
                new DestinatarioInforme("g@x.mx", "5215500000001")));
        when(emailProvider.getIfAvailable()).thenReturn(emailSender);
        when(whatsappProvider.getIfAvailable()).thenReturn(whatsappSender);
        when(whatsappSender.sendTexto(anyString(), anyString())).thenReturn(true);

        var r = service().enviar();

        assertThat(r.destinatarios()).isEqualTo(1);
        assertThat(r.emailsEnviados()).isEqualTo(1);
        assertThat(r.whatsappsEnviados()).isEqualTo(1);
        assertThat(r.ventas()).isEqualByComparingTo("15000.00");
        assertThat(r.topProductos()).isEqualTo(1);
        assertThat(r.mejoresVendedores()).isEqualTo(1);
        verify(emailSender).sendResumenSemanal(eq("g@x.mx"), any(), any(), any(),
                any(), any());
        verify(whatsappSender).sendTexto(eq("5215500000001"), anyString());
        verify(jobService).marcarEnviada(eq(job), eq(null));
    }

    @Test
    @DisplayName("sin ventas: no envía nada pero audita ENVIADA")
    void enviar_sinVentas_ok() {
        var job = job(NotificacionJob.ESTADO_PENDIENTE);
        when(jobService.crearResumenSemanal(any())).thenReturn(job);
        when(reporteService.resumenDashboard(any(), any()))
                .thenReturn(new ReportDtos.ResumenDashboardResponse(
                        BigDecimal.ZERO, 0L, BigDecimal.ZERO, BigDecimal.ZERO,
                        BigDecimal.ZERO, BigDecimal.ZERO, 0L, 0L, 0L, 0L, 0L,
                        BigDecimal.ZERO));
        when(reporteService.topProductos(any(), any())).thenReturn(List.of());
        when(reporteService.mejoresVendedores(any(), any())).thenReturn(List.of());

        var r = service().enviar();

        assertThat(r.emailsEnviados()).isZero();
        verify(emailSender, never()).sendResumenSemanal(anyString(), any(), any(),
                any(), any(), any());
        verify(jobService).marcarEnviada(eq(job), eq(null));
    }

    @Test
    @DisplayName("sin destinatarios con correo: 422 RESUMEN_SIN_DESTINATARIOS")
    void enviar_sinDestinatarios_422() {
        var job = job(NotificacionJob.ESTADO_PROCESANDO);
        when(jobService.crearResumenSemanal(any())).thenReturn(job);
        mockDatos();
        when(destinatarioRepo.findGerentesYAdministradores()).thenReturn(List.of());

        assertThatThrownBy(() -> service().enviar())
                .isInstanceOfSatisfying(ValidacionException.class,
                        e -> assertThat(e.errorCode())
                                .isEqualTo(ErrorCode.RESUMEN_SIN_DESTINATARIOS));
        verify(jobService).marcarError(eq(job), anyString());
    }

    @Test
    @DisplayName("estado sin job: yaEnviado=false; con job ENVIADA: true")
    void estado_ramos() {
        when(jobRepo.findByTipoAndRefId(eq(NotificacionJob.TIPO_RESUMEN_SEMANAL), any()))
                .thenReturn(Optional.empty());
        assertThat(service().estado().yaEnviado()).isFalse();

        var enviado = job(NotificacionJob.ESTADO_ENVIADA);
        when(jobRepo.findByTipoAndRefId(eq(NotificacionJob.TIPO_RESUMEN_SEMANAL), any()))
                .thenReturn(Optional.of(enviado));
        assertThat(service().estado().yaEnviado()).isTrue();
    }

    @Test
    @DisplayName("lunesDeSemana: lunes de la semana del hoy")
    void lunesDeSemana_esLunes() {
        var miercoles = LocalDate.of(2026, 11, 25);
        assertThat(ResumenSemanalInformeService.lunesDeSemana(miercoles))
                .isEqualTo(LocalDate.of(2026, 11, 23));
    }
}
