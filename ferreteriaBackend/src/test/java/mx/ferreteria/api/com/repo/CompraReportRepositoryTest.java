package mx.ferreteria.api.com.repo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.Answers;

class CompraReportRepositoryTest {

    @Test
    void vwCuentasPagar_mapsLocalDateFromNativeResult() {
        LocalDate fecha = LocalDate.of(2026, 11, 27);
        CompraReportRepository repository = repositoryWithFechaVencimiento(fecha);

        var result = repository.vwCuentasPagar();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).fechaVencimiento()).isEqualTo(fecha);
    }

    @Test
    void vwCuentasPagar_convertsSqlDateFromNativeResult() {
        LocalDate fecha = LocalDate.of(2026, 11, 27);
        CompraReportRepository repository = repositoryWithFechaVencimiento(java.sql.Date.valueOf(fecha));

        var result = repository.vwCuentasPagar();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).fechaVencimiento()).isEqualTo(fecha);
    }

    private static CompraReportRepository repositoryWithFechaVencimiento(Object fecha) {
        CompraReportRepository repository = mock(CompraReportRepository.class, Answers.CALLS_REAL_METHODS);
        Object[] row = {
                1L, "CMP-001", "Proveedor", new BigDecimal("100.00"), BigDecimal.ZERO,
                new BigDecimal("100.00"), fecha, 0, "PENDIENTE", null
        };
        doReturn(List.<Object[]>of(row)).when(repository).vwCuentasPagarRaw();
        return repository;
    }
}