-- DELTA: corrige la vista de ventas diarias para consolidar por fecha local.
-- Espejo de V38__reporte_ventas_totales_diarias.sql (Flyway, backend).
CREATE INDEX IF NOT EXISTS idx_devoluciones_compra_fecha
    ON com.devoluciones_compra(fecha DESC);

CREATE OR REPLACE VIEW ven.vw_ventas_totales AS
WITH detalle_costo AS (
    SELECT d.venta_id,
           SUM(d.cantidad * d.costo_unitario) AS costo_ventas
    FROM ven.venta_detalles d
    GROUP BY d.venta_id
), ventas_con_costo AS (
    SELECT v.venta_id, v.fecha_local, v.subtotal, v.iva,
           v.descuento_total, v.total,
           COALESCE(dc.costo_ventas, 0) AS costo_ventas
    FROM ven.ventas v
    LEFT JOIN detalle_costo dc ON dc.venta_id = v.venta_id
    WHERE v.estado = 'COMPLETADA'
)
SELECT fecha_local                                    AS fecha,
       COUNT(*)                                       AS num_ventas,
       SUM(subtotal)::numeric(14,2)                   AS subtotal,
       SUM(iva)::numeric(14,2)                        AS iva,
       SUM(descuento_total)::numeric(14,2)            AS descuentos,
       SUM(total)::numeric(14,2)                      AS total_vendido,
       ROUND(AVG(total), 2)                           AS ticket_promedio,
       SUM(costo_ventas)::numeric(14,2)               AS costo_ventas,
       (SUM(subtotal) - SUM(costo_ventas))::numeric(14,2) AS utilidad_bruta
FROM ventas_con_costo
GROUP BY fecha_local
ORDER BY fecha DESC;