package mx.ferreteria.api.notif.api;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import mx.ferreteria.api.common.web.RateLimited;
import mx.ferreteria.api.notif.dto.InformesSemanalesDtos;
import mx.ferreteria.api.notif.service.ProductosSinMovInformeService;

/**
 * Envío manual del informe semanal de productos sin movimiento (resumen +
 * Excel) a GERENTES y ADMINISTRADORES. Mismo contenido del JOB de lunes
 * 09:25 ({@code app.informes.sinmov-cron}).
 */
@RestController
@RequestMapping("/api/v1/reportes/productos-sin-movimiento/informe")
@RequiredArgsConstructor
@Validated
@PreAuthorize("hasAnyRole('ADMINISTRADOR','GERENTE')")
public class ProductosSinMovInformeController {

    private final ProductosSinMovInformeService sinMovService;

    /** Estado del informe de hoy (lee notif.notificacion_jobs). */
    @GetMapping("/estado")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','GERENTE')")
    public InformesSemanalesDtos.SinMovEstadoResponse estado() {
        return sinMovService.estado();
    }

    /** Envío manual del informe (bucket "auth" anti-spam). */
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','GERENTE')")
    @RateLimited("auth")
    public InformesSemanalesDtos.SinMovEnvioResponse enviar() {
        return sinMovService.enviar();
    }
}
