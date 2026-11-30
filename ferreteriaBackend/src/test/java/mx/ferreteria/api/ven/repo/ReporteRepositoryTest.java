package mx.ferreteria.api.ven.repo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import jakarta.persistence.Tuple;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;

import mx.ferreteria.api.ven.dto.ReportDtos.CierreDiarioResponse;
import mx.ferreteria.api.ven.dto.ReportDtos.MejorClienteResponse;
import mx.ferreteria.api.ven.dto.ReportDtos.MejorVendedorResponse;
import mx.ferreteria.api.ven.dto.ReportDtos.MejoresCategoriasResponse;
import mx.ferreteria.api.ven.dto.ReportDtos.ProductosSinMovimientoResponse;
import mx.ferreteria.api.ven.dto.ReportDtos.TopProductoResponse;
import mx.ferreteria.api.ven.dto.ReportDtos.VentaTotalResponse;

class ReporteRepositoryTest {

    @Test
    void resumenDashboard_mapeaAgotadosYBajoStockPorSeparado() {
        LocalDate inicio = LocalDate.of(2026, 11, 1);
        LocalDate fin = LocalDate.of(2026, 11, 30);
        Object[] fila = {
                new BigDecimal("100.00"), 2L, new BigDecimal("50.00"),
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("800.00"),
                1L, 3L, 2L, 1L, 0L, BigDecimal.ZERO,
        };
        ReporteRepository repository = mock(ReporteRepository.class, Answers.CALLS_REAL_METHODS);
        doReturn(new Object[] { fila }).when(repository).findResumenDashboardRaw(inicio, fin);

        var resumen = repository.findResumenDashboard(inicio, fin);

        assertThat(resumen.productosAgotados()).isEqualTo(1L);
        assertThat(resumen.productosBajoStock()).isEqualTo(3L);
    }

    @Test
    void findTopProductos_mapsLocalDateFromNativeTuple() {
        LocalDate mes = LocalDate.of(2026, 11, 27);
        Map<String, Object> values = Map.ofEntries(
                Map.entry("mes", mes),
                Map.entry("productoId", 1L),
                Map.entry("codigo", "P-001"),
                Map.entry("producto", "Martillo"),
                Map.entry("categoria", "Herramientas"),
                Map.entry("unidadesVendidas", new BigDecimal("4.00")),
                Map.entry("ingresoTotal", new BigDecimal("100.00")),
                Map.entry("costoTotal", new BigDecimal("60.00")),
                Map.entry("utilidad", new BigDecimal("40.00")),
                Map.entry("rankingMes", 1L),
                Map.entry("rankingUnidades", 1L));
        Tuple tuple = mock(Tuple.class, invocation -> {
            if (!invocation.getMethod().getName().equals("get")) {
                return Answers.RETURNS_DEFAULTS.answer(invocation);
            }
            String alias = invocation.getArgument(0);
            Object value = values.get(alias);
            if (invocation.getArguments().length == 2 && value != null) {
                Class<?> requestedType = invocation.getArgument(1);
                return requestedType.cast(value);
            }
            return value;
        });
        ReporteRepository repository = mock(ReporteRepository.class, Answers.CALLS_REAL_METHODS);
        doReturn(List.of(tuple)).when(repository).findTopProductosRaw(mes, mes);

        List<TopProductoResponse> result = repository.findTopProductos(mes, mes);

        assertThat(result).containsExactly(new TopProductoResponse(
                mes, 1L, "P-001", "Martillo", "Herramientas",
                new BigDecimal("4.00"), new BigDecimal("100.00"), new BigDecimal("60.00"),
                new BigDecimal("40.00"), 1L, 1L));
    }

    @Test
    void nativeReportDateMappings_acceptLocalDate() {
        LocalDate fecha = LocalDate.of(2026, 11, 27);
        Tuple tuple = tuple(fecha, fecha);
        List<Tuple> rows = List.of(tuple);
        ReporteRepository repository = mock(ReporteRepository.class, Answers.CALLS_REAL_METHODS);
        doReturn(rows).when(repository).findTopProductosRaw(fecha, fecha);
        doReturn(rows).when(repository).findMejoresClientesRaw(fecha, fecha);
        doReturn(rows).when(repository).findVentasTotalesRaw(fecha, fecha);
        doReturn(rows).when(repository).findMejoresVendedoresRaw(fecha, fecha);
        doReturn(rows).when(repository).findCierreDiarioRaw(fecha, fecha);
        doReturn(rows).when(repository).findProductosSinMovimientoRaw();
        doReturn(rows).when(repository).findMejoresCategoriasRaw(fecha, fecha);

        assertThat(repository.findTopProductos(fecha, fecha))
                .extracting(TopProductoResponse::mes).containsExactly(fecha);
        assertThat(repository.findMejoresClientes(fecha, fecha))
                .extracting(MejorClienteResponse::mes).containsExactly(fecha);
        assertThat(repository.findVentasTotales(fecha, fecha))
                .extracting(VentaTotalResponse::fecha).containsExactly(fecha);
        assertThat(repository.findMejoresVendedores(fecha, fecha))
                .extracting(MejorVendedorResponse::mes).containsExactly(fecha);
        assertThat(repository.findCierreDiario(fecha, fecha))
                .extracting(CierreDiarioResponse::fecha).containsExactly(fecha);
        assertThat(repository.findProductosSinMovimiento())
                .extracting(ProductosSinMovimientoResponse::ultimaVenta).containsExactly(fecha);
        assertThat(repository.findMejoresCategorias(fecha, fecha))
                .extracting(MejoresCategoriasResponse::mes).containsExactly(fecha);
    }

    @Test
    void productosSinMovimiento_preservesNullLastSaleDate() {
        LocalDate fecha = LocalDate.of(2026, 11, 27);
        Tuple tuple = tuple(fecha, null);
        ReporteRepository repository = mock(ReporteRepository.class, Answers.CALLS_REAL_METHODS);
        doReturn(List.of(tuple)).when(repository).findProductosSinMovimientoRaw();

        List<ProductosSinMovimientoResponse> result = repository.findProductosSinMovimiento();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).ultimaVenta()).isNull();
    }

    @Test
    void productosSinMovimiento_preservaStockFraccionario() {
        LocalDate fecha = LocalDate.of(2026, 11, 27);
        Tuple tuple = tuple(Map.ofEntries(
                Map.entry("productoId", 1L),
                Map.entry("codigo", "P-001"),
                Map.entry("producto", "Tornillo"),
                Map.entry("categoria", "Fijación"),
                Map.entry("stock", new BigDecimal("3.750")),
                Map.entry("costoActual", new BigDecimal("10.00")),
                Map.entry("dineroDetenidoEnEstante", new BigDecimal("37.50")),
                Map.entry("ultimaVenta", fecha),
                Map.entry("diasSinVender", 75L),
                Map.entry("prioridadPromocion", "ALTO_MAYOR_60D"),
                Map.entry("imagenUrl", "https://example.test/tornillo.png")));
        ReporteRepository repository = mock(ReporteRepository.class, Answers.CALLS_REAL_METHODS);
        doReturn(List.of(tuple)).when(repository).findProductosSinMovimientoRaw();

        List<ProductosSinMovimientoResponse> result = repository.findProductosSinMovimiento();

        assertThat(result.get(0).stock()).isEqualByComparingTo("3.750");
        assertThat(result.get(0).dineroDetenidoEnEstante()).isEqualByComparingTo("37.50");
    }

    @Test
    void mejoresCategorias_preservaUnidadesFraccionarias() {
        LocalDate fecha = LocalDate.of(2026, 11, 27);
        Tuple tuple = tuple(Map.ofEntries(
                Map.entry("mes", fecha),
                Map.entry("categoriaId", 2L),
                Map.entry("categoria", "Fijación"),
                Map.entry("unidadesVendidas", new BigDecimal("1.250")),
                Map.entry("ingreso", new BigDecimal("25.00")),
                Map.entry("utilidad", new BigDecimal("10.00")),
                Map.entry("rankingMes", 1L),
                Map.entry("rankingHistorico", 3L)));
        ReporteRepository repository = mock(ReporteRepository.class, Answers.CALLS_REAL_METHODS);
        doReturn(List.of(tuple)).when(repository).findMejoresCategoriasRaw(fecha, fecha);

        List<MejoresCategoriasResponse> result = repository.findMejoresCategorias(fecha, fecha);

        assertThat(result.get(0).unidadesVendidas()).isEqualByComparingTo("1.250");
    }

    private static Tuple tuple(Map<String, Object> values) {
        return mock(Tuple.class, invocation -> {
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

    private static Tuple tuple(LocalDate fecha, LocalDate ultimaVenta) {
        return mock(Tuple.class, invocation -> {
            if (!invocation.getMethod().getName().equals("get")) {
                return Answers.RETURNS_DEFAULTS.answer(invocation);
            }
            String alias = invocation.getArgument(0);
            if (invocation.getArguments().length == 1) {
                return 1L;
            }
            Class<?> requestedType = invocation.getArgument(1);
            if (requestedType == LocalDate.class) {
                return alias.equals("ultimaVenta") ? ultimaVenta : fecha;
            }
            if (requestedType == String.class) {
                return "valor";
            }
            if (requestedType == BigDecimal.class) {
                return BigDecimal.ONE;
            }
            if (requestedType == Boolean.class) {
                return true;
            }
            return requestedType.cast(1L);
        });
    }
}