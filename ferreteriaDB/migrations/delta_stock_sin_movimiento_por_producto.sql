-- DELTA: agrega el inventario consolidado por producto al reporte sin movimiento.
-- Espejo de V39__stock_sin_movimiento_por_producto.sql (Flyway, backend).
CREATE OR REPLACE VIEW inv.vw_productos_sin_movimiento AS
WITH ultima_venta AS (
    SELECT m.producto_id, MAX(m.creado_en) AS ultima
    FROM inv.movimientos_inventario m
    JOIN cat.motivos_movimiento mo ON mo.motivo_id = m.motivo_id AND mo.clave = 'VENTA'
    GROUP BY m.producto_id
)
SELECT p.producto_id,
       p.codigo,
       p.nombre                                              AS producto,
       c.nombre                                              AS categoria,
       SUM(i.stock)::numeric(12,3)                           AS stock,
       p.costo_actual,
       SUM(i.stock * p.costo_actual)::numeric(14,2)           AS dinero_detenido_en_estante,
       uv.ultima                                             AS ultima_venta,
       CASE WHEN uv.ultima IS NULL THEN 9999
            ELSE EXTRACT(day FROM now() - uv.ultima)::int
       END                                                   AS dias_sin_vender,
       CASE WHEN uv.ultima IS NULL                    THEN 'NUNCA_VENDIDO'
            WHEN now() - uv.ultima > interval '90 days' THEN 'CRITICO_MAYOR_90D'
            WHEN now() - uv.ultima > interval '60 days' THEN 'ALTO_MAYOR_60D'
            ELSE 'MODERADO' END                              AS prioridad_promocion,
       p.imagen_url                                          AS imagen_url
FROM inv.productos p
JOIN inv.inventario i ON i.producto_id = p.producto_id
                     AND p.tipo = 'PRODUCTO' AND p.activo
LEFT JOIN cat.categorias c ON c.categoria_id = p.categoria_id
LEFT JOIN ultima_venta uv  ON uv.producto_id = i.producto_id
WHERE uv.ultima IS NULL OR now() - uv.ultima > interval '60 days'
GROUP BY p.producto_id, p.codigo, p.nombre, c.nombre, p.costo_actual,
         uv.ultima, p.imagen_url
HAVING SUM(i.stock) > 0
ORDER BY dinero_detenido_en_estante DESC;