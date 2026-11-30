package mx.ferreteria.api.seg.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AuthArtifactPurgeServiceTest {

    @Mock
    AuthArtifactPurgeBatch batch;

    @InjectMocks
    AuthArtifactPurgeService service;

    @Test
    @DisplayName("purgarExpirados: acumula lotes y termina al encontrar uno vacío")
    void purgarExpirados_acumulaLotes() {
        when(batch.purgarLote(1_000))
                .thenReturn(new AuthArtifactPurgeBatch.ResultadoLote(1_000, 17, true))
                .thenReturn(new AuthArtifactPurgeBatch.ResultadoLote(25, 3, true))
                .thenReturn(new AuthArtifactPurgeBatch.ResultadoLote(0, 0, true));

        AuthArtifactPurgeService.Resultado resultado = service.purgarExpirados();

        assertThat(resultado.desafiosOtp()).isEqualTo(1_025);
        assertThat(resultado.refreshTokens()).isEqualTo(20);
        assertThat(resultado.lotes()).isEqualTo(3);
        assertThat(resultado.limiteDeLotesAlcanzado()).isFalse();
        verify(batch, times(3)).purgarLote(1_000);
    }

    @Test
    @DisplayName("purgarExpirados: no compite si otra réplica tiene el bloqueo")
    void purgarExpirados_omiteSiBloqueoOcupado() {
        when(batch.purgarLote(1_000))
                .thenReturn(new AuthArtifactPurgeBatch.ResultadoLote(0, 0, false));

        AuthArtifactPurgeService.Resultado resultado = service.purgarExpirados();

        assertThat(resultado.desafiosOtp()).isZero();
        assertThat(resultado.refreshTokens()).isZero();
        assertThat(resultado.lotes()).isZero();
        assertThat(resultado.bloqueoAdquirido()).isFalse();
        verify(batch).purgarLote(1_000);
    }

    @Test
    @DisplayName("purgarExpirados: limita el trabajo por ejecución y deja el rezago para la siguiente")
    void purgarExpirados_respetaMaximoDeLotes() {
        when(batch.purgarLote(1_000))
                .thenReturn(new AuthArtifactPurgeBatch.ResultadoLote(1_000, 1_000, true));

        AuthArtifactPurgeService.Resultado resultado = service.purgarExpirados();

        assertThat(resultado.lotes()).isEqualTo(AuthArtifactPurgeService.MAX_LOTES_POR_EJECUCION);
        assertThat(resultado.limiteDeLotesAlcanzado()).isTrue();
        assertThat(resultado.desafiosOtp()).isEqualTo(100_000);
        assertThat(resultado.refreshTokens()).isEqualTo(100_000);
        verify(batch, times(AuthArtifactPurgeService.MAX_LOTES_POR_EJECUCION)).purgarLote(1_000);
    }
}