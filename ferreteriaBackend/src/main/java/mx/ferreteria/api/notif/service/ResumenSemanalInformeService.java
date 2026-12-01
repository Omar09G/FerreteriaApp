package mx.ferreteria.api.notif.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import mx.ferreteria.api.common.error.ValidacionException;
import mx.ferreteria.api.common.i18n.ErrorCode;
import mx.ferreteria.api.common.time.ZonaHoraria;
import mx.ferreteria.api.notif.dto.InformesSemanalesDtos;
import mx.ferreteria.api.notif.entity.NotificacionBandeja;
import mx.ferreteria.api.notif.entity.NotificacionJob;
import mx.ferreteria.api.notif.repo.NotificacionJobRepository;
import mx.ferreteria.api.seg.repo.InformeDestinatarioRepository;
import mx.ferreteria.api.seg.repo.InformeDestinatarioRepository.DestinatarioInforme;
import mx.ferreteria.api.ven.dto.ReportDtos;
import mx.ferreteria.api.ven.service.ReporteService;

/**
 * Resumen semanal comercial a GERENTES y ADMINISTRADORES: KPIs del periodo
 * (lunes a viernes de la semana en curso o rango manual) + top productos y
 * mejores vendedores. Correo con tablas HTML y WhatsApp con el total de
 * ventas. Auditoría semanal (tipo RESUMEN_SEMANAL, ref_id = epoch day del
 * lunes del rango: un registro por semana).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ResumenSemanalInformeService {

    static final int TOP_N = 10;

    private final ReporteService reporteService;
    private final InformeDestinatarioRepository destinatarioRepo;
    private final NotificacionJobService jobService;
    private final NotificacionJobRepository jobRepo;
    private final ObjectProvider<EmailNotificacionSender> emailSender;
    private final ObjectProvider<WhatsAppNotificacionSender> whatsappSender;
    private final BandejaService bandejaService;

    /**
     * Rango por defecto: lunes de la semana en curso → hoy. El job de
     * viernes envía lun–vie; un reenvío manual el mismo día usa el mismo
     * lunes como clave de idempotencia.
     */
    public static LocalDate lunesDeSemana(LocalDate hoy) {
        return hoy.with(java.time.DayOfWeek.MONDAY);
    }

    @Transactional(readOnly = true)
    public InformesSemanalesDtos.ResumenSemanalEstadoResponse estado() {
        LocalDate hoy = ZonaHoraria.hoy();
        LocalDate lunes = lunesDeSemana(hoy);
        var job = jobRepo
                .findByTipoAndRefId(NotificacionJob.TIPO_RESUMEN_SEMANAL, lunes.toEpochDay())
                .orElse(null);
        boolean yaEnviado = job != null && NotificacionJob.ESTADO_ENVIADA.equals(job.getEstado());
        return new InformesSemanalesDtos.ResumenSemanalEstadoResponse(
                lunes, hoy, yaEnviado,
                job != null ? job.getEstado() : null,
                job != null ? job.getEnviadoEn() : null);
    }

    @Transactional
    public InformesSemanalesDtos.ResumenSemanalEnvioResponse enviar() {
        return enviar(null, null);
    }

    @Transactional
    public InformesSemanalesDtos.ResumenSemanalEnvioResponse enviar(
            LocalDate fechaInicio, LocalDate fechaFin) {
        LocalDate hoy = ZonaHoraria.hoy();
        LocalDate inicio = fechaInicio != null ? fechaInicio : lunesDeSemana(hoy);
        LocalDate fin = fechaFin != null ? fechaFin : hoy;
        if (inicio.isAfter(fin)) {
            throw new ValidacionException(ErrorCode.VALOR_INVALIDO, "fechaInicio");
        }

        var resumen = reporteService.resumenDashboard(inicio, fin);
        var top = reporteService.topProductos(inicio, fin);
        var vendedores = reporteService.mejoresVendedores(inicio, fin);
        BigDecimal ventas = resumen.ventasEnRango() == null
                ? BigDecimal.ZERO : resumen.ventasEnRango();

        NotificacionJob job = jobService.crearResumenSemanal(inicio);
        jobService.marcarProcesando(job);
        try {
            if ((top.isEmpty() && vendedores.isEmpty()) || ventas.signum() == 0) {
                jobService.marcarEnviada(job, null);
                log.info("resumen-semanal sin ventas rango={}/{}", inicio, fin);
                return new InformesSemanalesDtos.ResumenSemanalEnvioResponse(
                        inicio, fin, 0, 0, 0, ventas, 0, 0);
            }
            List<DestinatarioInforme> destinatarios = destinatarioRepo
                    .findGerentesYAdministradores();
            if (destinatarios.stream().noneMatch(d -> d.email() != null && !d.email().isBlank())) {
                throw new ValidacionException(ErrorCode.RESUMEN_SIN_DESTINATARIOS);
            }
            EmailNotificacionSender email = emailSender.getIfAvailable();
            WhatsAppNotificacionSender whatsapp = whatsappSender.getIfAvailable();
            if (email == null && whatsapp == null) {
                jobService.marcarError(job, "sin canales disponibles");
                throw new ValidacionException(ErrorCode.SERVICIO_NO_DISPONIBLE);
            }
            int topN = Math.min(top.size(), TOP_N);
            int vendN = Math.min(vendedores.size(), TOP_N);
            int emails = 0;
            int whatsapps = 0;
            String resumenWa = resumenWhatsApp(inicio, fin, ventas,
                    topN > 0 ? top.get(0) : null);
            for (DestinatarioInforme d : destinatarios) {
                if (email != null && d.email() != null && !d.email().isBlank()) {
                    try {
                        email.sendResumenSemanal(d.email(), inicio, fin, resumen,
                                top, vendedores);
                        emails++;
                    } catch (RuntimeException e) {
                        log.warn("resumen-semanal email fallo to={} err={}",
                                d.email(), e.getMessage());
                    }
                }
                if (whatsapp != null && d.whatsapp() != null && !d.whatsapp().isBlank()) {
                    try {
                        if (whatsapp.sendTexto(d.whatsapp(), resumenWa)) {
                            whatsapps++;
                        }
                    } catch (RuntimeException e) {
                        log.warn("resumen-semanal whatsapp fallo err={}", e.getMessage());
                    }
                }
            }
            if (emails == 0 && whatsapps == 0) {
                jobService.marcarError(job, "sin entregas");
                throw new ValidacionException(ErrorCode.SERVICIO_NO_DISPONIBLE);
            }
            jobService.marcarEnviada(job, null);
            bandejaService.publicarParaGerencia(NotificacionBandeja.TIPO_RESUMEN_SEMANAL,
                    NotificacionBandeja.REF_SEMANA, inicio.toEpochDay(),
                    "Resumen semanal listo",
                    "Periodo " + inicio + " al " + fin
                            + ". Detalle en su correo.");
            log.info("resumen-semanal enviado rango={}/{} destinatarios={} emails={} "
                    + "whatsapps={} ventas={} top={} vendedores={}",
                    inicio, fin, destinatarios.size(), emails, whatsapps,
                    ventas, topN, vendN);
            return new InformesSemanalesDtos.ResumenSemanalEnvioResponse(
                    inicio, fin, destinatarios.size(), emails, whatsapps,
                    ventas, topN, vendN);
        } catch (RuntimeException e) {
            if (NotificacionJob.ESTADO_PROCESANDO.equals(job.getEstado())) {
                jobService.marcarError(job, e.getMessage());
            }
            throw e;
        }
    }

    static String resumenWhatsApp(LocalDate inicio, LocalDate fin, BigDecimal ventas,
            ReportDtos.TopProductoResponse estrella) {
        StringBuilder sb = new StringBuilder("El Tornillo Feliz — Resumen semanal ")
                .append(inicio).append(" al ").append(fin)
                .append(": ventas $").append(ventas);
        if (estrella != null && estrella.producto() != null) {
            sb.append(". Producto top: ").append(estrella.producto());
        }
        sb.append(". Detalle en su correo. Revise Reportes.");
        return sb.toString();
    }
}
