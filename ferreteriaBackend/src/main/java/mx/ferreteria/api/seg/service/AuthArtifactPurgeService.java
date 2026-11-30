package mx.ferreteria.api.seg.service;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

/** Repite transacciones pequeñas con un límite para no monopolizar la base. */
@Service
@RequiredArgsConstructor
public class AuthArtifactPurgeService {

    public static final int MAX_LOTES_POR_EJECUCION = 100;

    private final AuthArtifactPurgeBatch batch;

    public Resultado purgarExpirados() {
        int desafios = 0;
        int tokens = 0;
        int lotes = 0;
        boolean bloqueoAdquirido = false;

        while (lotes < MAX_LOTES_POR_EJECUCION) {
            AuthArtifactPurgeBatch.ResultadoLote resultado =
                    batch.purgarLote(AuthArtifactPurgeBatch.MAX_TAMANO_LOTE);
            if (!resultado.bloqueoAdquirido()) {
                return new Resultado(desafios, tokens, lotes, bloqueoAdquirido, false);
            }

            bloqueoAdquirido = true;
            lotes++;
            desafios += resultado.desafiosOtp();
            tokens += resultado.refreshTokens();
            if (resultado.total() == 0) {
                return new Resultado(desafios, tokens, lotes, true, false);
            }
        }

        return new Resultado(desafios, tokens, lotes, bloqueoAdquirido, true);
    }

    public record Resultado(
            int desafiosOtp,
            int refreshTokens,
            int lotes,
            boolean bloqueoAdquirido,
            boolean limiteDeLotesAlcanzado) {
    }
}