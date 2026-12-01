package mx.ferreteria.api.seg.service;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/** Ejecuta una unidad corta de depuración de credenciales ya inutilizables. */
@Component
@RequiredArgsConstructor
public class AuthArtifactPurgeBatch {

    static final int MAX_TAMANO_LOTE = 1_000;
    private static final long BLOQUEO_ADVISORY = 0x4645525245544552L;

    private final JdbcClient jdbc;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ResultadoLote purgarLote(int limite) {
        if (limite < 1 || limite > MAX_TAMANO_LOTE) {
            throw new IllegalArgumentException("El tamaño del lote debe estar entre 1 y 1000");
        }

        Boolean bloqueo = jdbc.sql("SELECT pg_try_advisory_xact_lock(:clave)")
                .param("clave", BLOQUEO_ADVISORY)
                .query(Boolean.class)
                .single();
        if (!Boolean.TRUE.equals(bloqueo)) {
            return new ResultadoLote(0, 0, false);
        }

        int desafios = jdbc.sql("""
                WITH lote AS (
                    SELECT otp_id
                    FROM seg.otp_desafios
                    WHERE expira_en < now() - interval '30 days'
                    ORDER BY expira_en, otp_id
                    LIMIT :limite
                    FOR UPDATE SKIP LOCKED
                )
                DELETE FROM seg.otp_desafios d
                USING lote
                WHERE d.otp_id = lote.otp_id
                """)
                .param("limite", limite)
                .update();

        int tokens = jdbc.sql("""
                WITH lote AS (
                    SELECT refresh_token_id
                    FROM seg.refresh_tokens
                    WHERE expires_at < now() - interval '90 days'
                    ORDER BY expires_at, refresh_token_id
                    LIMIT :limite
                    FOR UPDATE SKIP LOCKED
                )
                DELETE FROM seg.refresh_tokens t
                USING lote
                WHERE t.refresh_token_id = lote.refresh_token_id
                """)
                .param("limite", limite)
                .update();

        return new ResultadoLote(desafios, tokens, true);
    }

    public record ResultadoLote(int desafiosOtp, int refreshTokens, boolean bloqueoAdquirido) {

        public int total() {
            return desafiosOtp + refreshTokens;
        }
    }
}