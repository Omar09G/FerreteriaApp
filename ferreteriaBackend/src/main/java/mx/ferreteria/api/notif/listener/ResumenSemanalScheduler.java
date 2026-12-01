package mx.ferreteria.api.notif.listener;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import mx.ferreteria.api.notif.service.ResumenSemanalInformeService;

/**
 * JOB semanal del resumen comercial a GERENTES y ADMINISTRADORES: viernes
 * a las 18:00 (zona {@code app.informes.semana-zona}), periodo lunes a
 * viernes de la semana en curso. Requiere notificaciones habilitadas
 * ({@code app.notif.enabled=true}); si el envío falla queda en ERROR en
 * {@code notif.notificacion_jobs} y se reintenta con el botón manual de
 * Reportes → Resumen semanal.
 */
@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(name = { "app.notif.enabled", "app.informes.semana-job-enabled" }, havingValue = "true")
public class ResumenSemanalScheduler {

    private final ResumenSemanalInformeService resumenService;

    @Scheduled(cron = "${app.informes.semana-cron:0 0 18 * * 5}", zone = "${app.informes.semana-zona:America/Mexico_City}")
    public void enviarResumenSemanal() {
        try {
            var r = resumenService.enviar();
            log.info("resumen-semanal automatico ok rango={}/{} destinatarios={} "
                    + "emails={} whatsapps={} ventas={}",
                    r.inicio(), r.fin(), r.destinatarios(), r.emailsEnviados(),
                    r.whatsappsEnviados(), r.ventas());
        } catch (Exception e) {
            log.warn("resumen-semanal automatico fallo err={}", e.getMessage());
        }
    }
}
