package mx.ferreteria.api.seg.listener;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import mx.ferreteria.api.seg.service.AuthArtifactPurgeService;

/** Purga mensual de OTP y refresh tokens ya vencidos, con margen de seguridad. */
@Component
@RequiredArgsConstructor
@Slf4j
public class AuthArtifactPurgeScheduler {

    private final AuthArtifactPurgeService purgeService;

    @Scheduled(cron = "0 30 3 1 * *", zone = "America/Mexico_City")
    public void purgarArtefactosExpirados() {
        try {
            AuthArtifactPurgeService.Resultado resultado = purgeService.purgarExpirados();
            if (!resultado.bloqueoAdquirido()) {
                log.debug("purga auth omitida: otra réplica tiene el bloqueo");
                return;
            }

            log.info("purga auth completada otp={} refresh={} lotes={}",
                    resultado.desafiosOtp(), resultado.refreshTokens(), resultado.lotes());
            if (resultado.limiteDeLotesAlcanzado()) {
                log.warn("purga auth alcanzó el tope de {} lotes; el rezago continúa el próximo mes",
                        AuthArtifactPurgeService.MAX_LOTES_POR_EJECUCION);
            }
        } catch (Exception e) {
            log.warn("falló la purga mensual de artefactos de autenticación", e);
        }
    }
}