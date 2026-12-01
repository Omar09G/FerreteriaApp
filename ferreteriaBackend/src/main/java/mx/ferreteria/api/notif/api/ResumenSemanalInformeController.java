package mx.ferreteria.api.notif.api;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import mx.ferreteria.api.common.web.RateLimited;
import mx.ferreteria.api.notif.dto.InformesSemanalesDtos;
import mx.ferreteria.api.notif.service.ResumenSemanalInformeService;

/**
 * Envío manual del resumen semanal comercial (KPIs + top productos y
 * vendedores) a GERENTES y ADMINISTRADORES. Mismo contenido del JOB de
 * viernes 18:00 ({@code app.informes.semana-cron}); sin parámetros usa
 * lunes de la semana en curso → hoy.
 */
@RestController
@RequestMapping("/api/v1/reportes/resumen-semanal/informe")
@RequiredArgsConstructor
@Validated
@PreAuthorize("hasAnyRole('ADMINISTRADOR','GERENTE')")
public class ResumenSemanalInformeController {

    private final ResumenSemanalInformeService resumenService;

    /** Estado del resumen de la semana en curso (lee notif.notificacion_jobs). */
    @GetMapping("/estado")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','GERENTE')")
    public InformesSemanalesDtos.ResumenSemanalEstadoResponse estado() {
        return resumenService.estado();
    }

    /**
     * Envío manual del resumen (bucket "auth" anti-spam). Rango opcional:
     * por defecto lunes de la semana en curso → hoy.
     */
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','GERENTE')")
    @RateLimited("auth")
    public InformesSemanalesDtos.ResumenSemanalEnvioResponse enviar(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            java.time.LocalDate fechaInicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            java.time.LocalDate fechaFin) {
        return resumenService.enviar(fechaInicio, fechaFin);
    }
}
