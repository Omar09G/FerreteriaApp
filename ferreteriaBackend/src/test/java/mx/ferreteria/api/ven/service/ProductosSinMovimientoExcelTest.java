package mx.ferreteria.api.ven.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.ferreteria.api.ven.dto.ReportDtos;

class ProductosSinMovimientoExcelTest {

    @Test
    @DisplayName("generar: cabeceras y una fila por producto")
    void generar_conFilas_ok() throws Exception {
        var filas = List.of(
                new ReportDtos.ProductosSinMovimientoResponse(1L, "T-1", "Tornillo",
                        "Fijación", new BigDecimal("10"), new BigDecimal("2.50"),
                        new BigDecimal("25.00"), LocalDate.of(2026, 9, 1), 90L,
                        "ALTA", null),
                new ReportDtos.ProductosSinMovimientoResponse(2L, "T-2", "Clavo",
                        "Fijación", new BigDecimal("0"), BigDecimal.ZERO,
                        BigDecimal.ZERO, null, 120L, "CRITICA", null));

        byte[] bytes = ProductosSinMovimientoExcel.generar(filas);

        assertThat(bytes).isNotEmpty();
        try (Workbook wb = new XSSFWorkbook(new java.io.ByteArrayInputStream(bytes))) {
            Sheet hoja = wb.getSheetAt(0);
            assertThat(hoja.getLastRowNum()).isEqualTo(2);
            assertThat(hoja.getRow(0).getCell(0).getStringCellValue())
                    .isEqualTo("Código");
            assertThat(hoja.getRow(1).getCell(1).getStringCellValue())
                    .isEqualTo("Tornillo");
            assertThat(hoja.getRow(2).getCell(6).getStringCellValue()).isEqualTo("—");
        }
    }

    @Test
    @DisplayName("generar: lista vacía produce solo cabeceras")
    void generar_vacio_ok() throws Exception {
        byte[] bytes = ProductosSinMovimientoExcel.generar(List.of());

        try (Workbook wb = new XSSFWorkbook(new java.io.ByteArrayInputStream(bytes))) {
            assertThat(wb.getSheetAt(0).getLastRowNum()).isZero();
        }
    }
}
