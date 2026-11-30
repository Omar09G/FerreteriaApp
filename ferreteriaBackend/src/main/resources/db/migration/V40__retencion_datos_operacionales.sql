-- Índices para depuración por lotes de registros operacionales vencidos.
-- La migración es idempotente; OTP/bandeja también se declaran en
-- scripts/02_tablas.sql. Espejo completo: ferreteriaDB/migrations/delta_retencion_datos_operacionales.sql.
CREATE INDEX IF NOT EXISTS idx_otp_expira_purge
    ON seg.otp_desafios(expira_en, otp_id);

CREATE INDEX IF NOT EXISTS idx_refresh_expira_purge
    ON seg.refresh_tokens(expires_at, refresh_token_id);

CREATE INDEX IF NOT EXISTS idx_notif_bandeja_purge
    ON notif.notificacion_bandeja(creada_en, bandeja_id);