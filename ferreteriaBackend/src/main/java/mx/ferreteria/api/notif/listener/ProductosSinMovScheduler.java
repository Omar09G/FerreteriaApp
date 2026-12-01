package mx.ferreteria.api.notif.listener;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import mx.ferreteria.api.notif.service.ProductosSinMovInformeService;

/**
 * JOB semanal de productos sin movimiento a GERENTES y ADMINISTRADORES:
 * lunes a las 09:25 (zona {@code app.informes.sinmov-zona}). Requiere
 * notificaciones habilitadas ({@code app.notif.enabled=true}); si el envío
 * falla queda en ERROR en {@code notif.notificacion_jobs} y se reintenta
 * con el botón manual de Reportes → Inventario sin movimiento.
 */
@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(name = { "app.notif.enabled", "app.informes.sinmov-job-enabled" }, havingValue = "true")
public class ProductosSinMovScheduler {

    private final ProductosSinMovInformeService sinMovService;

    @Scheduled(cron = "${app.informes.sinmov-cron:0 25 9 * * 1}", zone = "${app.informes.sinmov-zona:America/Mexico_City}")
    public void enviarInformeSemanal() {
        try {
            var r = sinMovService.enviar();
            log.info("productos-sin-mov automatico ok destinatarios={} emails={} "
                    + "whatsapps={} productos={} dinero={}",
                    r.destinatarios(), r.emailsEnviados(), r.whatsappsEnviados(),
                    r.productos(), r.dineroDetenido());
        } catch (Exception e) {
            log.warn("productos-sin-mov automatico fallo err={}", e.getMessage());
        }
    }
}
