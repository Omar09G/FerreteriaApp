package mx.ferreteria.api.com.repo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.Answers;

class CompraReportRepositoryTest {

    @Test
    void analisisCompras_mapeaTotalesDiasYProveedores() {
        LocalDate inicio = LocalDate.of(2026, 11, 1);
        LocalDate fin = LocalDate.of(2026, 11, 30);
        CompraReportRepository repository = mock(CompraReportRepository.class, Answers.CALLS_REAL_METHODS);
        doReturn(List.of(tuple(Map.of(
                "numCompras", 2L,
                "numProveedores", 1L,
                "totalComprado", new BigDecimal("200.00"),
                "totalDevuelto", new BigDecimal("20.00"),
                "ticketPromedio", new BigDecimal("100.00")))))
                .when(repository).findAnalisisComprasTotalesRaw(inicio, fin);
        doReturn(List.of(tuple(Map.of(
                "fecha", inicio,
                "numCompras", 1L,
                "totalComprado", new BigDecimal("120.00"),
                "totalDevuelto", new BigDecimal("20.00")))))
                .when(repository).findAnalisisComprasPorDiaRaw(inicio, fin);
        doReturn(List.of(tuple(Map.of(
                "proveedorId", 7,
                "proveedor", "Acme",
                "numCompras", 2L,
                "totalComprado", new BigDecimal("200.00"),
                "totalDevuelto", new BigDecimal("20.00"),
                "netoComprado", new BigDecimal("180.00"),
                "ticketPromedio", new BigDecimal("100.00")))))
                .when(repository).findAnalisisComprasProveedoresRaw(inicio, fin);

        var totales = repository.findAnalisisComprasTotales(inicio, fin);
        var dias = repository.findAnalisisComprasPorDia(inicio, fin);
        var proveedores = repository.findAnalisisComprasProveedores(inicio, fin);

        assertThat(totales.totalComprado()).isEqualByComparingTo("200.00");
        assertThat(totales.totalDevuelto()).isEqualByComparingTo("20.00");
        assertThat(dias).containsExactly(new mx.ferreteria.api.com.dto.ComDtos.CompraAnalisisDiaResponse(
                inicio, 1L, new BigDecimal("120.00"), new BigDecimal("20.00"), new BigDecimal("100.00")));
        assertThat(proveedores).containsExactly(
                new mx.ferreteria.api.com.dto.ComDtos.CompraAnalisisProveedorResponse(
                        7, "Acme", 2L, new BigDecimal("200.00"), new BigDecimal("20.00"),
                        new BigDecimal("180.00"), new BigDecimal("100.00")));
    }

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

    private static jakarta.persistence.Tuple tuple(Map<String, Object> values) {
        return mock(jakarta.persistence.Tuple.class, invocation -> {
            if (!invocation.getMethod().getName().equals("get")) {
                return Answers.RETURNS_DEFAULTS.answer(invocation);
            }
            Object value = values.get(invocation.getArgument(0));
            if (invocation.getArguments().length == 2 && value != null) {
                Class<?> requestedType = invocation.getArgument(1);
                return requestedType.cast(value);
            }
            return value;
        });
    }
}