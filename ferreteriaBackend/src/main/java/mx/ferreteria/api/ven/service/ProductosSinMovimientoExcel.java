package mx.ferreteria.api.ven.service;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.List;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import mx.ferreteria.api.ven.dto.ReportDtos;

/**
 * Excel del informe semanal de productos sin movimiento: una fila por
 * producto con stock, costo, dinero detenido y días sin vender. Sin estado
 * Spring (función pura), espejo del patrón de {@code StockBajoExcel}.
 */
public final class ProductosSinMovimientoExcel {

    /** Tope de filas del detalle (anti-archivos gigantes). */
    public static final int MAX_FILAS = 2000;

    private ProductosSinMovimientoExcel() {
    }

    public static byte[] generar(List<ReportDtos.ProductosSinMovimientoResponse> filas) {
        List<ReportDtos.ProductosSinMovimientoResponse> recorte = filas.size() > MAX_FILAS
                ? filas.subList(0, MAX_FILAS)
                : filas;
        try (Workbook libro = new XSSFWorkbook();
                ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            Sheet hoja = libro.createSheet("Sin movimiento");
            String[] encabezados = { "Código", "Producto", "Categoría", "Stock",
                    "Costo actual", "Dinero detenido", "Última venta", "Días sin vender" };

            CellStyle cabecera = libro.createCellStyle();
            Font negrita = libro.createFont();
            negrita.setBold(true);
            negrita.setColor(IndexedColors.WHITE.getIndex());
            cabecera.setFont(negrita);
            cabecera.setFillForegroundColor(IndexedColors.ORANGE.getIndex());
            cabecera.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            cabecera.setAlignment(HorizontalAlignment.CENTER);
            cabecera.setBorderBottom(BorderStyle.THIN);

            CellStyle moneda = libro.createCellStyle();
            moneda.setDataFormat(libro.getCreationHelper().createDataFormat()
                    .getFormat("#,##0.00"));
            CellStyle entero = libro.createCellStyle();
            entero.setDataFormat(libro.getCreationHelper().createDataFormat().getFormat("#,##0"));

            Row hdr = hoja.createRow(0);
            for (int i = 0; i < encabezados.length; i++) {
                Cell c = hdr.createCell(i);
                c.setCellValue(encabezados[i]);
                c.setCellStyle(cabecera);
            }

            int filaIdx = 1;
            for (ReportDtos.ProductosSinMovimientoResponse f : recorte) {
                Row r = hoja.createRow(filaIdx++);
                r.createCell(0).setCellValue(nvl(f.codigo()));
                r.createCell(1).setCellValue(nvl(f.producto()));
                r.createCell(2).setCellValue(nvl(f.categoria()));
                celdaNumero(r.createCell(3), f.stock(), entero);
                celdaNumero(r.createCell(4), f.costoActual(), moneda);
                celdaNumero(r.createCell(5), f.dineroDetenidoEnEstante(), moneda);
                r.createCell(6).setCellValue(f.ultimaVenta() != null
                        ? f.ultimaVenta().toString() : "—");
                r.createCell(7).setCellValue(f.diasSinVender() != null
                        ? f.diasSinVender() : 0L);
            }

            for (int i = 0; i < encabezados.length; i++) {
                hoja.autoSizeColumn(i);
            }
            libro.write(salida);
            return salida.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException(
                    "No se pudo generar el Excel de productos sin movimiento", e);
        }
    }

    private static String nvl(String v) {
        return v == null ? "" : v;
    }

    private static void celdaNumero(Cell c, BigDecimal v, CellStyle estilo) {
        c.setCellValue(v == null ? 0 : v.doubleValue());
        c.setCellStyle(estilo);
    }
}
