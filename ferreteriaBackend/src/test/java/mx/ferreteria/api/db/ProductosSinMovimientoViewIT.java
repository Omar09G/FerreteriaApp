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
class ProductosSinMovimientoViewIT {

    @Container
    @SuppressWarnings("resource")
    static PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:17-alpine").withDatabaseName("ferreteria");

    @Test
    @DisplayName("V39 consolida stock y capital por producto sin perder fracciones")
    void consolidaStockPorProducto() throws Exception {
        try (var connection = DriverManager.getConnection(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA cat");
            statement.execute("CREATE SCHEMA inv");
            statement.execute("CREATE TABLE cat.categorias (categoria_id INTEGER PRIMARY KEY, nombre TEXT)");
            statement.execute("CREATE TABLE cat.motivos_movimiento (motivo_id INTEGER PRIMARY KEY, clave TEXT)");
            statement.execute("""
                    CREATE TABLE inv.productos (
                        producto_id BIGINT PRIMARY KEY, codigo TEXT, nombre TEXT,
                        tipo TEXT, activo BOOLEAN, categoria_id INTEGER,
                        costo_actual NUMERIC(12,2), imagen_url TEXT
                    )
                    """);
            statement.execute("CREATE TABLE inv.inventario (producto_id BIGINT, stock NUMERIC(12,3))");
            statement.execute("""
                    CREATE TABLE inv.movimientos_inventario (
                        producto_id BIGINT, creado_en TIMESTAMPTZ, motivo_id INTEGER
                    )
                    """);
            statement.execute("INSERT INTO cat.categorias VALUES (1, 'Fijación')");
            statement.execute("INSERT INTO cat.motivos_movimiento VALUES (1, 'VENTA')");
            statement.execute("""
                    INSERT INTO inv.productos VALUES
                    (1, 'T-001', 'Tornillo', 'PRODUCTO', TRUE, 1, 10.00, NULL),
                    (2, 'T-002', 'Tuerca agotada', 'PRODUCTO', TRUE, 1, 5.00, NULL),
                    (3, 'T-003', 'Clavo reciente', 'PRODUCTO', TRUE, 1, 2.00, NULL)
                    """);
            statement.execute("""
                    INSERT INTO inv.inventario VALUES
                    (1, 1.250), (1, 2.500), (2, 0), (3, 2.000)
                    """);
            statement.execute("""
                    INSERT INTO inv.movimientos_inventario VALUES
                    (1, now() - interval '75 days', 1),
                    (3, now() - interval '20 days', 1)
                    """);

            ScriptUtils.executeSqlScript(connection,
                    new ClassPathResource("db/migration/V39__stock_sin_movimiento_por_producto.sql"));

            try (var result = statement.executeQuery(
                    "SELECT * FROM inv.vw_productos_sin_movimiento")) {
                assertThat(result.next()).isTrue();
                assertThat(result.getLong("producto_id")).isEqualTo(1L);
                assertThat(result.getBigDecimal("stock")).isEqualByComparingTo("3.750");
                assertThat(result.getBigDecimal("dinero_detenido_en_estante"))
                        .isEqualByComparingTo("37.50");
                assertThat(result.getString("prioridad_promocion")).isEqualTo("ALTO_MAYOR_60D");
                assertThat(result.next()).isFalse();
            }
        }
    }
}