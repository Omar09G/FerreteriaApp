package mx.ferreteria.api.com.repo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import jakarta.persistence.Tuple;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import mx.ferreteria.api.com.dto.ComDtos.CuentaPagoDetalle;
import mx.ferreteria.api.com.dto.ComDtos.CompraAnalisisDiaResponse;
import mx.ferreteria.api.com.dto.ComDtos.CompraAnalisisProveedorResponse;
import mx.ferreteria.api.com.dto.ComDtos.CompraAnalisisTotalesResponse;
import mx.ferreteria.api.com.dto.ComDtos.CuentasPagarResponse;
import mx.ferreteria.api.com.dto.ComDtos.FacturaPendienteResponse;
import mx.ferreteria.api.com.dto.ComDtos.FacturaProveedorResponse;
import mx.ferreteria.api.com.dto.ComDtos.FacturaVencidaResponse;
import mx.ferreteria.api.com.entity.Compra;

/**
 * Consultas nativas para los reportes del módulo com (vistas com.vw_*) y el
 * INSERT a com.pagos_proveedor con RETURNING. Reemplaza al uso de JdbcTemplate
 * en CompraService para mantener todo el acceso a BD dentro de repositorios.
 *
 * Se extiende JpaRepository&lt;Compra, Long&gt; únicamente para que Spring Data
 * detecte la interfaz como repositorio; los métodos CRUD heredados no se usan.
 */
public interface CompraReportRepository extends JpaRepository<Compra, Long> {

    @Query(value = "SELECT * FROM com.vw_cuentas_pagar", nativeQuery = true)
    List<Object[]> vwCuentasPagarRaw();

    @Query(value = "SELECT * FROM com.vw_cuentas_pagar WHERE estado = :estado",
            nativeQuery = true)
    List<Object[]> vwCuentasPagarPorEstadoRaw(@Param("estado") String estado);

    @Query(value = "SELECT * FROM com.vw_facturas_vencidas", nativeQuery = true)
    List<Object[]> vwFacturasVencidasRaw();

    @Query(value = "SELECT * FROM com.vw_facturas_pendientes", nativeQuery = true)
    List<Object[]> vwFacturasPendientesRaw();

    @Query(value = "SELECT * FROM com.vw_ultimas_facturas_proveedor "
            + "WHERE proveedor_id = :proveedorId", nativeQuery = true)
    List<Object[]> vwUltimasFacturasProveedorRaw(
            @Param("proveedorId") Integer proveedorId);

    @Query(value = """
            SELECT COUNT(*) AS "numCompras",
                   COUNT(DISTINCT c.proveedor_id) AS "numProveedores",
                   COALESCE(SUM(c.total), 0)::numeric(14,2) AS "totalComprado",
                   COALESCE((
                       SELECT SUM(d.total)
                       FROM com.devoluciones_compra d
                       JOIN com.compras c_dev ON c_dev.compra_id = d.compra_id
                       WHERE c_dev.estado = 'RECIBIDA'
                         AND d.fecha >= (CAST(:inicio AS date)::timestamp AT TIME ZONE 'America/Mexico_City')
                         AND d.fecha < ((CAST(:fin AS date) + 1)::timestamp AT TIME ZONE 'America/Mexico_City')
                   ), 0)::numeric(14,2) AS "totalDevuelto",
                   COALESCE(AVG(c.total), 0)::numeric(14,2) AS "ticketPromedio"
            FROM com.compras c
            WHERE c.estado = 'RECIBIDA'
              AND c.fecha_local BETWEEN :inicio AND :fin
            """, nativeQuery = true)
    List<Tuple> findAnalisisComprasTotalesRaw(
            @Param("inicio") LocalDate inicio, @Param("fin") LocalDate fin);

    default CompraAnalisisTotalesResponse findAnalisisComprasTotales(LocalDate inicio, LocalDate fin) {
        List<Tuple> rows = findAnalisisComprasTotalesRaw(inicio, fin);
        if (rows.isEmpty()) {
            return new CompraAnalisisTotalesResponse(0L, 0L,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        }
        Tuple row = rows.get(0);
        return new CompraAnalisisTotalesResponse(
                toLong(row.get("numCompras")),
                toLong(row.get("numProveedores")),
                zero(row.get("totalComprado", BigDecimal.class)),
                zero(row.get("totalDevuelto", BigDecimal.class)),
                zero(row.get("ticketPromedio", BigDecimal.class)));
    }

    @Query(value = """
            WITH compras_dia AS (
                SELECT c.fecha_local AS fecha, COUNT(*) AS num_compras,
                       SUM(c.total)::numeric(14,2) AS total_comprado
                FROM com.compras c
                WHERE c.estado = 'RECIBIDA' AND c.fecha_local BETWEEN :inicio AND :fin
                GROUP BY c.fecha_local
            ), devoluciones_dia AS (
                SELECT (d.fecha AT TIME ZONE 'America/Mexico_City')::date AS fecha,
                       SUM(d.total)::numeric(14,2) AS total_devuelto
                FROM com.devoluciones_compra d
                JOIN com.compras c ON c.compra_id = d.compra_id AND c.estado = 'RECIBIDA'
                WHERE d.fecha >= (CAST(:inicio AS date)::timestamp AT TIME ZONE 'America/Mexico_City')
                  AND d.fecha < ((CAST(:fin AS date) + 1)::timestamp AT TIME ZONE 'America/Mexico_City')
                GROUP BY (d.fecha AT TIME ZONE 'America/Mexico_City')::date
            ), fechas AS (
                SELECT fecha FROM compras_dia
                UNION
                SELECT fecha FROM devoluciones_dia
            )
            SELECT f.fecha,
                   COALESCE(c.num_compras, 0) AS "numCompras",
                   COALESCE(c.total_comprado, 0)::numeric(14,2) AS "totalComprado",
                   COALESCE(d.total_devuelto, 0)::numeric(14,2) AS "totalDevuelto"
            FROM fechas f
            LEFT JOIN compras_dia c ON c.fecha = f.fecha
            LEFT JOIN devoluciones_dia d ON d.fecha = f.fecha
            ORDER BY f.fecha
            """, nativeQuery = true)
    List<Tuple> findAnalisisComprasPorDiaRaw(
            @Param("inicio") LocalDate inicio, @Param("fin") LocalDate fin);

    default List<CompraAnalisisDiaResponse> findAnalisisComprasPorDia(LocalDate inicio, LocalDate fin) {
        return findAnalisisComprasPorDiaRaw(inicio, fin).stream()
                .map(row -> {
                    BigDecimal compras = zero(row.get("totalComprado", BigDecimal.class));
                    BigDecimal devoluciones = zero(row.get("totalDevuelto", BigDecimal.class));
                    return new CompraAnalisisDiaResponse(
                            toLocalDate(row.get("fecha")),
                            toLong(row.get("numCompras")),
                            compras, devoluciones, compras.subtract(devoluciones));
                })
                .toList();
    }

    @Query(value = """
            WITH compras_proveedor AS (
                SELECT c.proveedor_id, COUNT(*) AS num_compras,
                       SUM(c.total)::numeric(14,2) AS total_comprado,
                       ROUND(AVG(c.total), 2) AS ticket_promedio
                FROM com.compras c
                WHERE c.estado = 'RECIBIDA' AND c.fecha_local BETWEEN :inicio AND :fin
                GROUP BY c.proveedor_id
            ), devoluciones_proveedor AS (
                SELECT d.proveedor_id, SUM(d.total)::numeric(14,2) AS total_devuelto
                FROM com.devoluciones_compra d
                JOIN com.compras c ON c.compra_id = d.compra_id AND c.estado = 'RECIBIDA'
                WHERE d.fecha >= (CAST(:inicio AS date)::timestamp AT TIME ZONE 'America/Mexico_City')
                  AND d.fecha < ((CAST(:fin AS date) + 1)::timestamp AT TIME ZONE 'America/Mexico_City')
                GROUP BY d.proveedor_id
            ), proveedores_periodo AS (
                SELECT proveedor_id FROM compras_proveedor
                UNION
                SELECT proveedor_id FROM devoluciones_proveedor
            )
            SELECT pp.proveedor_id AS "proveedorId",
                   p.razon_social AS proveedor,
                   COALESCE(cp.num_compras, 0) AS "numCompras",
                   COALESCE(cp.total_comprado, 0)::numeric(14,2) AS "totalComprado",
                   COALESCE(dp.total_devuelto, 0)::numeric(14,2) AS "totalDevuelto",
                   (COALESCE(cp.total_comprado, 0) - COALESCE(dp.total_devuelto, 0))::numeric(14,2)
                       AS "netoComprado",
                   COALESCE(cp.ticket_promedio, 0)::numeric(14,2) AS "ticketPromedio"
            FROM proveedores_periodo pp
            JOIN com.proveedores p ON p.proveedor_id = pp.proveedor_id
            LEFT JOIN compras_proveedor cp ON cp.proveedor_id = pp.proveedor_id
            LEFT JOIN devoluciones_proveedor dp ON dp.proveedor_id = pp.proveedor_id
            ORDER BY (COALESCE(cp.total_comprado, 0) - COALESCE(dp.total_devuelto, 0)) DESC,
                     p.razon_social
            LIMIT 10
            """, nativeQuery = true)
    List<Tuple> findAnalisisComprasProveedoresRaw(
            @Param("inicio") LocalDate inicio, @Param("fin") LocalDate fin);

    default List<CompraAnalisisProveedorResponse> findAnalisisComprasProveedores(
            LocalDate inicio, LocalDate fin) {
        return findAnalisisComprasProveedoresRaw(inicio, fin).stream()
                .map(row -> new CompraAnalisisProveedorResponse(
                        toInteger(row.get("proveedorId")),
                        toString(row.get("proveedor")),
                        toLong(row.get("numCompras")),
                        zero(row.get("totalComprado", BigDecimal.class)),
                        zero(row.get("totalDevuelto", BigDecimal.class)),
                        zero(row.get("netoComprado", BigDecimal.class)),
                        zero(row.get("ticketPromedio", BigDecimal.class))))
                .toList();
    }

    @Query(value = """
            SELECT cp.cuenta_pagar_id, c.folio, cp.estado,
                   cp.monto_total, cp.monto_pagado,
                   cp.monto_total - cp.monto_pagado, c.almacen_id
            FROM com.cuentas_pagar cp
            JOIN com.compras c ON c.compra_id = cp.compra_id
            WHERE cp.cuenta_pagar_id = :cuentaPagarId
            """, nativeQuery = true)
    List<Object[]> findCuentaPagoDetalleRaw(@Param("cuentaPagarId") Long cuentaPagarId);

    default List<CuentaPagoDetalle> findCuentaPagoDetalle(Long cuentaPagarId) {
        return findCuentaPagoDetalleRaw(cuentaPagarId).stream().map(r -> new CuentaPagoDetalle(
                toLong(r[0]), toString(r[1]), toString(r[2]),
                toBigDecimal(r[3]), toBigDecimal(r[4]), toBigDecimal(r[5]),
                toInteger(r[6]))).toList();
    }

    // ─── Helpers de conversión para las proyecciones nativas ────────────
    private static Long toLong(Object o) { return o == null ? null : ((Number) o).longValue(); }
    private static Integer toInteger(Object o) { return o == null ? null : ((Number) o).intValue(); }
    private static BigDecimal toBigDecimal(Object o) {
        if (o == null) return null;
        if (o instanceof BigDecimal bd) return bd;
        return new BigDecimal(o.toString());
    }
    private static BigDecimal zero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
    private static String toString(Object o) { return o == null ? null : o.toString(); }
    private static java.time.LocalDate toLocalDate(Object o) {
        if (o == null) return null;
        if (o instanceof java.time.LocalDate ld) return ld;
        if (o instanceof java.sql.Date d) return d.toLocalDate();
        return java.time.LocalDate.parse(o.toString());
    }

    default List<CuentasPagarResponse> vwCuentasPagar() {
        return vwCuentasPagarRaw().stream().map(r -> new CuentasPagarResponse(
                toLong(r[0]), toString(r[1]), toString(r[2]),
                toBigDecimal(r[3]), toBigDecimal(r[4]), toBigDecimal(r[5]),
                toLocalDate(r[6]), toInteger(r[7]), toString(r[8]),
                toString(r[9]))).toList();
    }

    default List<CuentasPagarResponse> vwCuentasPagarPorEstado(String estado) {
        return vwCuentasPagarPorEstadoRaw(estado).stream().map(r -> new CuentasPagarResponse(
                toLong(r[0]), toString(r[1]), toString(r[2]),
                toBigDecimal(r[3]), toBigDecimal(r[4]), toBigDecimal(r[5]),
                toLocalDate(r[6]), toInteger(r[7]), toString(r[8]),
                toString(r[9]))).toList();
    }

    default List<FacturaVencidaResponse> vwFacturasVencidas() {
        return vwFacturasVencidasRaw().stream().map(r -> new FacturaVencidaResponse(
                toLong(r[0]), toString(r[1]), toString(r[2]),
                toInteger(r[3]), toString(r[4]), toString(r[5]),
                toLocalDate(r[6]), toBigDecimal(r[7]), toBigDecimal(r[8]), toBigDecimal(r[9]),
                toLocalDate(r[10]), toInteger(r[11]), toString(r[12]),
                toString(r[13]))).toList();
    }

    default List<FacturaPendienteResponse> vwFacturasPendientes() {
        return vwFacturasPendientesRaw().stream().map(r -> new FacturaPendienteResponse(
                toLong(r[0]), toString(r[1]), toString(r[2]),
                toInteger(r[3]), toString(r[4]), toLocalDate(r[5]),
                toBigDecimal(r[6]), toBigDecimal(r[7]), toBigDecimal(r[8]),
                toString(r[9]), toLocalDate(r[10]), toInteger(r[11]), toString(r[12]),
                toString(r[13]))).toList();
    }

    default List<FacturaProveedorResponse> vwUltimasFacturasProveedor(Integer proveedorId) {
        return vwUltimasFacturasProveedorRaw(proveedorId).stream().map(r -> new FacturaProveedorResponse(
                toInteger(r[0]), toInteger(r[1]), toString(r[2]),
                toString(r[3]), toString(r[4]), toLocalDate(r[5]),
                toBigDecimal(r[6]), toBigDecimal(r[7]), toBigDecimal(r[8]),
                toBigDecimal(r[9]), toBigDecimal(r[10]), toBigDecimal(r[11]),
                toString(r[12]), toLocalDate(r[13]),
                toString(r[14]))).toList();
    }

    @Modifying
    @Query(value = """
            INSERT INTO com.pagos_proveedor
                (cuenta_pagar_id, forma_pago_id, referencia, monto, usuario_id, turno_caja_id)
            VALUES (:cuentaPagarId, :formaPagoId, :referencia, :monto, :usuarioId, :turnoCajaId)
            """, nativeQuery = true)
    int insertPagoProveedor(@Param("cuentaPagarId") Long cuentaPagarId,
            @Param("formaPagoId") Integer formaPagoId,
            @Param("referencia") String referencia,
            @Param("monto") BigDecimal monto,
            @Param("usuarioId") Integer usuarioId,
            @Param("turnoCajaId") Long turnoCajaId);
}