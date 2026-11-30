package mx.ferreteria.api.db;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.DriverManager;
import java.sql.Statement;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class VentasTotalesViewIT {

    @Container
    @SuppressWarnings("resource")
    static PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:17-alpine").withDatabaseName("ferreteria");

    @Test
    @DisplayName("V38 consolida ventas con costos distintos en una fila por fecha local")
    void consolidaVentasDiariasConCostosDistintos() throws Exception {
        try (var connection = DriverManager.getConnection(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA ven");
            statement.execute("CREATE SCHEMA com");
            statement.execute("CREATE TABLE com.devoluciones_compra (fecha TIMESTAMPTZ NOT NULL)");
            statement.execute("""
                    CREATE TABLE ven.ventas (
                        venta_id BIGINT PRIMARY KEY,
                        fecha_local DATE NOT NULL,
                        estado TEXT NOT NULL,
                        subtotal NUMERIC(14,2) NOT NULL,
                        iva NUMERIC(14,2) NOT NULL,
                        descuento_total NUMERIC(14,2) NOT NULL,
                        total NUMERIC(14,2) NOT NULL
                    )
                    """);
            statement.execute("""
                    CREATE TABLE ven.venta_detalles (
                        venta_id BIGINT NOT NULL,
                        cantidad NUMERIC(12,3) NOT NULL,
                        costo_unitario NUMERIC(12,2) NOT NULL
                    )
                    """);
            statement.execute("""
                    INSERT INTO ven.ventas VALUES
                    (1, DATE '2026-03-10', 'COMPLETADA', 100, 16, 0, 116),
                    (2, DATE '2026-03-10', 'COMPLETADA', 200, 32, 0, 232),
                    (3, DATE '2026-03-10', 'COMPLETADA', 50, 8, 0, 58),
                    (4, DATE '2026-03-10', 'CANCELADA', 20, 3.2, 0, 23.2),
                    (5, DATE '2026-03-11', 'COMPLETADA', 10, 1.6, 0, 11.6)
                    """);
            statement.execute("""
                    INSERT INTO ven.venta_detalles VALUES
                    (1, 1, 60), (2, 1, 140), (3, 1, 20), (4, 1, 10), (5, 1, 5)
                    """);

            ScriptUtils.executeSqlScript(connection,
                    new ClassPathResource("db/migration/V38__reporte_ventas_totales_diarias.sql"));

            try (var result = statement.executeQuery(
                    "SELECT * FROM ven.vw_ventas_totales ORDER BY fecha")) {
                assertThat(result.next()).isTrue();
                assertThat(result.getDate("fecha").toLocalDate()).isEqualTo(java.time.LocalDate.of(2026, 3, 10));
                assertThat(result.getLong("num_ventas")).isEqualTo(3L);
                assertThat(result.getBigDecimal("subtotal")).isEqualByComparingTo("350.00");
                assertThat(result.getBigDecimal("total_vendido")).isEqualByComparingTo("406.00");
                assertThat(result.getBigDecimal("costo_ventas")).isEqualByComparingTo("220.00");
                assertThat(result.getBigDecimal("utilidad_bruta")).isEqualByComparingTo("130.00");

                assertThat(result.next()).isTrue();
                assertThat(result.getDate("fecha").toLocalDate()).isEqualTo(java.time.LocalDate.of(2026, 3, 11));
                assertThat(result.getLong("num_ventas")).isEqualTo(1L);
                assertThat(result.next()).isFalse();
            }
        }
    }
}