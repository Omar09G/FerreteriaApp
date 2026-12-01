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
import mx.ferreteria.api.ven.service.ProductosSinMovimientoExcel;
import mx.ferreteria.api.ven.service.ReporteService;

/**
 * Informe semanal de productos sin movimiento a GERENTES y ADMINISTRADORES:
 * correo con resumen + Excel del detalle y WhatsApp con totales. Misma
 * auditoría que los demás informes (tipo PRODUCTOS_SIN_MOV). Solo se
 * notifica si hay productos en la lista.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ProductosSinMovInformeService {

    private final ReporteService reporteService;
    private final InformeDestinatarioRepository destinatarioRepo;
    private final NotificacionJobService jobService;
    private final NotificacionJobRepository jobRepo;
    private final ObjectProvider<EmailNotificacionSender> emailSender;
    private final ObjectProvider<WhatsAppNotificacionSender> whatsappSender;
    private final BandejaService bandejaService;

    @Transactional(readOnly = true)
    public InformesSemanalesDtos.SinMovEstadoResponse estado() {
        LocalDate hoy = ZonaHoraria.hoy();
        var job = jobRepo
                .findByTipoAndRefId(NotificacionJob.TIPO_PRODUCTOS_SIN_MOV, hoy.toEpochDay())
                .orElse(null);
        boolean yaEnviado = job != null && NotificacionJob.ESTADO_ENVIADA.equals(job.getEstado());
        return new InformesSemanalesDtos.SinMovEstadoResponse(
                hoy, yaEnviado,
                job != null ? job.getEstado() : null,
                job != null ? job.getEnviadoEn() : null);
    }

    @Transactional
    public InformesSemanalesDtos.SinMovEnvioResponse enviar() {
        LocalDate hoy = ZonaHoraria.hoy();
        List<ReportDtos.ProductosSinMovimientoResponse> filas =
                reporteService.productosSinMovimiento();
        BigDecimal dinero = filas.stream()
                .map(f -> f.dineroDetenidoEnEstante() == null
                        ? BigDecimal.ZERO : f.dineroDetenidoEnEstante())
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        NotificacionJob job = jobService.crearProductosSinMov(hoy);
        jobService.marcarProcesando(job);
        try {
            if (filas.isEmpty()) {
                jobService.marcarEnviada(job, null);
                log.info("productos-sin-mov sin registros fecha={}", hoy);
                return new InformesSemanalesDtos.SinMovEnvioResponse(
                        hoy, 0, 0, 0, 0, BigDecimal.ZERO);
            }
            List<DestinatarioInforme> destinatarios = destinatarioRepo
                    .findGerentesYAdministradores();
            if (destinatarios.stream().noneMatch(d -> d.email() != null && !d.email().isBlank())) {
                throw new ValidacionException(ErrorCode.SINMOV_SIN_DESTINATARIOS);
            }
            EmailNotificacionSender email = emailSender.getIfAvailable();
            WhatsAppNotificacionSender whatsapp = whatsappSender.getIfAvailable();
            if (email == null && whatsapp == null) {
                jobService.marcarError(job, "sin canales disponibles");
                throw new ValidacionException(ErrorCode.SERVICIO_NO_DISPONIBLE);
            }
            byte[] xlsx = email == null ? null : ProductosSinMovimientoExcel.generar(filas);
            String nombreArchivo = "productos-sin-movimiento-" + hoy + ".xlsx";
            int emails = 0;
            int whatsapps = 0;
            String resumen = resumenWhatsApp(filas.size(), dinero);
            for (DestinatarioInforme d : destinatarios) {
                if (email != null && d.email() != null && !d.email().isBlank()) {
                    try {
                        email.sendProductosSinMov(d.email(), hoy, filas.size(), dinero,
                                xlsx, nombreArchivo);
                        emails++;
                    } catch (RuntimeException e) {
                        log.warn("productos-sin-mov email fallo to={} err={}",
                                d.email(), e.getMessage());
                    }
                }
                if (whatsapp != null && d.whatsapp() != null && !d.whatsapp().isBlank()) {
                    try {
                        if (whatsapp.sendTexto(d.whatsapp(), resumen)) {
                            whatsapps++;
                        }
                    } catch (RuntimeException e) {
                        log.warn("productos-sin-mov whatsapp fallo err={}", e.getMessage());
                    }
                }
            }
            if (emails == 0 && whatsapps == 0) {
                jobService.marcarError(job, "sin entregas");
                throw new ValidacionException(ErrorCode.SERVICIO_NO_DISPONIBLE);
            }
            jobService.marcarEnviada(job, null);
            bandejaService.publicarParaGerencia(NotificacionBandeja.TIPO_PRODUCTOS_SIN_MOV,
                    NotificacionBandeja.REF_SINMOV, hoy.toEpochDay(),
                    "Productos sin movimiento: " + filas.size(),
                    resumenWhatsApp(filas.size(), dinero));
            log.info("productos-sin-mov enviado fecha={} destinatarios={} emails={} "
                    + "whatsapps={} productos={} dinero={}",
                    hoy, destinatarios.size(), emails, whatsapps, filas.size(), dinero);
            return new InformesSemanalesDtos.SinMovEnvioResponse(hoy, destinatarios.size(),
                    emails, whatsapps, filas.size(), dinero);
        } catch (RuntimeException e) {
            if (NotificacionJob.ESTADO_PROCESANDO.equals(job.getEstado())) {
                jobService.marcarError(job, e.getMessage());
            }
            throw e;
        }
    }

    static String resumenWhatsApp(int productos, BigDecimal dinero) {
        return "El Tornillo Feliz — Productos sin movimiento: " + productos
                + " con $" + dinero + " detenidos en estante. Detalle en su correo. "
                + "Revise Reportes → Inventario sin movimiento.";
    }
}
