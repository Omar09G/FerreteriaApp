-- ============================================================================
-- V41__informes_semanales.sql
-- Informes semanales a GERENTES y ADMINISTRADORES: amplía
-- notif.notificacion_jobs y notif.notificacion_bandeja con
-- PRODUCTOS_SIN_MOV (ref SINMOV) y RESUMEN_SEMANAL (ref SEMANA).
-- Idempotente. Espejo: scripts/02_tablas.sql y
-- migrations/delta_informes_semanales.sql.
-- ============================================================================

ALTER TABLE notif.notificacion_jobs DROP CONSTRAINT IF EXISTS notificacion_jobs_tipo_check;
ALTER TABLE notif.notificacion_jobs
    ADD CONSTRAINT notificacion_jobs_tipo_check
    CHECK (tipo IN ('VENTA_TICKET','NOMINA_PAGADA','INFORME_DASHBOARD','CUENTAS_PAGAR',
                   'COBRANZA','RENTAS','STOCK_BAJO','TURNO_ABIERTO',
                   'PRODUCTOS_SIN_MOV','RESUMEN_SEMANAL'));

ALTER TABLE notif.notificacion_jobs DROP CONSTRAINT IF EXISTS notificacion_jobs_ref_tipo_check;
ALTER TABLE notif.notificacion_jobs
    ADD CONSTRAINT notificacion_jobs_ref_tipo_check
    CHECK (ref_tipo IN ('VENTA','NOMINA','INFORME','CUENTAS','COBRANZA','RENTAS','STOCK',
                       'TURNO','SINMOV','SEMANA'));

ALTER TABLE notif.notificacion_bandeja DROP CONSTRAINT IF EXISTS notificacion_bandeja_tipo_check;
ALTER TABLE notif.notificacion_bandeja
    ADD CONSTRAINT notificacion_bandeja_tipo_check
    CHECK (tipo IN ('VENTA_TICKET','NOMINA_PAGADA','INFORME_DASHBOARD','CUENTAS_PAGAR',
                   'COBRANZA','RENTAS','STOCK_BAJO','TURNO_ABIERTO',
                   'VENTA_CANCELADA','COMPRA_CREADA','TURNO_APERTURA','CORTE_CAJA',
                   'NOMINA_CREADA','CHAT_MENSAJE',
                   'PRODUCTOS_SIN_MOV','RESUMEN_SEMANAL'));

ALTER TABLE notif.notificacion_bandeja DROP CONSTRAINT IF EXISTS notificacion_bandeja_ref_tipo_check;
ALTER TABLE notif.notificacion_bandeja
    ADD CONSTRAINT notificacion_bandeja_ref_tipo_check
    CHECK (ref_tipo IN ('VENTA','NOMINA','INFORME','CUENTAS','COBRANZA','RENTAS','STOCK',
                       'TURNO','COMPRA','CORTE','CHAT','SINMOV','SEMANA'));
