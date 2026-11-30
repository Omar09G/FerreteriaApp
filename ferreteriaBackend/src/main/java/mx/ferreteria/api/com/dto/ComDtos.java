package mx.ferreteria.api.com.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

/** DTOs del módulo com (compras, cuentas por pagar y reportes de proveedor). */
public final class ComDtos {
    private ComDtos() {
    }

    // ─── Compra ────────────────────────────────────────────────────
    public record CompraRequest(
            @NotNull Integer proveedorId,
            @NotNull Integer almacenId,
            @NotNull Integer formaPagoId,
            String facturaProveedor,
            Long ordenCompraId,
            Integer cajaId,
            String notas,
            @Valid @NotNull List<CompraDetalleRequest> detalles) {
    }

    public record CompraDetalleRequest(
            @NotNull Long productoId,
            @NotNull @DecimalMin("0.001") BigDecimal cantidad,
            @NotNull @DecimalMin("0") BigDecimal costoUnitario) {
    }

    public record CompraDetalleResponse(
            Long compraDetalleId, Long productoId, String producto,
            BigDecimal cantidad, BigDecimal costoUnitario,
            BigDecimal importeLinea) {
    }

    public record CompraResponse(
            Long compraId, String folio, String facturaProveedor,
            Integer proveedorId, String proveedor,
            Integer almacenId, String almacen,
            Instant fecha, Integer formaPagoId, String formaPago,
            BigDecimal subtotal, BigDecimal iva,
            BigDecimal descuentoTotal, BigDecimal total,
            String estado, Integer usuarioId, Long turnoCajaId,
            String notas, List<CompraDetalleResponse> detalles) {
    }

    public record CompraAnalisisResponse(
            LocalDate fechaInicio, LocalDate fechaFin,
            Long numCompras, Long numProveedores,
            BigDecimal totalComprado, BigDecimal totalDevuelto,
            BigDecimal netoComprado, BigDecimal ticketPromedio,
            List<CompraAnalisisDiaResponse> comprasPorDia,
            List<CompraAnalisisProveedorResponse> principalesProveedores) {
    }

    public record CompraAnalisisDiaResponse(
            LocalDate fecha, Long numCompras,
            BigDecimal totalComprado, BigDecimal totalDevuelto,
            BigDecimal netoComprado) {
    }

    public record CompraAnalisisProveedorResponse(
            Integer proveedorId, String proveedor, Long numCompras,
            BigDecimal totalComprado, BigDecimal totalDevuelto,
            BigDecimal netoComprado, BigDecimal ticketPromedio) {
    }

    public record CompraAnalisisTotalesResponse(
            Long numCompras, Long numProveedores,
            BigDecimal totalComprado, BigDecimal totalDevuelto,
            BigDecimal ticketPromedio) {
    }

    // ─── Cuentas por pagar (com.vw_cuentas_pagar) ───────────────────
    public record CuentasPagarResponse(
            Long cuentaPagarId, String compraFolio, String proveedor,
            BigDecimal montoTotal, BigDecimal montoPagado, BigDecimal saldo,
            LocalDate fechaVencimiento, Integer diasVencido, String estado,
            String fotoUrl) {
    }

    // ─── Abono a cuenta por pagar (com.pagos_proveedor) ──────────────
    public record PagoProveedorRequest(
            @NotNull @DecimalMin("0.01") BigDecimal monto,
            @NotNull Integer formaPagoId,
            Integer cajaId,
            String referencia) {
    }

    public record PagoProveedorResponse(
            Long pagoProveedorId, String estado, BigDecimal montoTotal,
            BigDecimal montoPagado, BigDecimal saldo, String compraFolio,
            Integer formaPagoId, Long turnoCajaId, BigDecimal monto) {
    }

    /** Contexto de una cuenta por pagar para registrar abonos (com.cuentas_pagar + com.compras). */
    public record CuentaPagoDetalle(
            Long cuentaPagarId, String compraFolio, String estado,
            BigDecimal montoTotal, BigDecimal montoPagado, BigDecimal saldo,
            Integer almacenId) {
    }

    // ─── Facturas del proveedor (com.vw_ultimas_facturas_proveedor) ─
    public record FacturaProveedorResponse(
            Integer numeroMasReciente, Integer proveedorId, String proveedor,
            String compraFolio, String facturaProveedor, LocalDate fecha,
            BigDecimal subtotal, BigDecimal iva, BigDecimal total,
            BigDecimal montoTotal, BigDecimal montoPagado, BigDecimal saldo,
            String estadoPago, LocalDate fechaVencimiento, String fotoUrl) {
    }

    // ─── Vencidas (com.vw_facturas_vencidas) ────────────────────────
    public record FacturaVencidaResponse(
            Long cuentaPagarId, String compraFolio, String facturaProveedor,
            Integer proveedorId, String proveedor, String contactoTelefono,
            LocalDate fechaCompra, BigDecimal montoTotal, BigDecimal montoPagado,
            BigDecimal saldo, LocalDate fechaVencimiento,
            Integer diasVencido, String antiguedad, String fotoUrl) {
    }

    // ─── Pendientes (com.vw_facturas_pendientes) ────────────────────
    public record FacturaPendienteResponse(
            Long cuentaPagarId, String compraFolio, String facturaProveedor,
            Integer proveedorId, String proveedor, LocalDate fechaCompra,
            BigDecimal montoTotal, BigDecimal montoPagado, BigDecimal saldo,
            String estadoPago, LocalDate fechaVencimiento,
            Integer diasParaVencer, String alerta, String fotoUrl) {
    }
}