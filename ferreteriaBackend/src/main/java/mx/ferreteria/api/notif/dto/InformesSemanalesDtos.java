package mx.ferreteria.api.notif.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public final class InformesSemanalesDtos {
    private InformesSemanalesDtos() {
    }

    public record SinMovEnvioResponse(
            LocalDate fecha,
            int destinatarios,
            int emailsEnviados,
            int whatsappsEnviados,
            int productos,
            BigDecimal dineroDetenido) {
    }

    public record SinMovEstadoResponse(
            LocalDate fecha,
            boolean yaEnviado,
            String estado,
            Instant enviadoEn) {
    }

    public record ResumenSemanalEnvioResponse(
            LocalDate inicio,
            LocalDate fin,
            int destinatarios,
            int emailsEnviados,
            int whatsappsEnviados,
            BigDecimal ventas,
            int topProductos,
            int mejoresVendedores) {
    }

    public record ResumenSemanalEstadoResponse(
            LocalDate inicio,
            LocalDate fin,
            boolean yaEnviado,
            String estado,
            Instant enviadoEn) {
    }
}
