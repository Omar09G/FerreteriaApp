package mx.ferreteria.api.common.web;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import mx.ferreteria.api.common.error.ValidacionException;
import mx.ferreteria.api.common.i18n.ErrorCode;
import mx.ferreteria.api.common.time.ZonaHoraria;

/**
 * Rango de fechas para consultas por periodo de reportes, dashboard,
 * inventario (movimientos) y demás lecturas diarias. Default: el día actual
 * (fechaInicio = fechaFin = hoy). fechaInicio después de fechaFin -> 400
 * VALOR_INVALIDO. El acotar por fechas empuja los filtros a índices del día
 * (performance) y permite consultar valores que cambian día a día. El máximo
 * de 366 fechas limita agregaciones y lecturas históricas en una sola petición.
 */
public record RangoFechas(LocalDate inicio, LocalDate fin) {

    public static final int MAX_DIAS = 366;

    public static RangoFechas of(LocalDate inicio, LocalDate fin) {
        LocalDate i = inicio != null ? inicio : ZonaHoraria.hoy();
        LocalDate f = fin != null ? fin : i;
        if (f.isBefore(i) || ChronoUnit.DAYS.between(i, f) >= MAX_DIAS) {
            throw new ValidacionException(ErrorCode.VALOR_INVALIDO);
        }
        return new RangoFechas(i, f);
    }
}