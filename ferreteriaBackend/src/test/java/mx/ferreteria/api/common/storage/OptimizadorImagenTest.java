package mx.ferreteria.api.common.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.ferreteria.api.common.error.ValidacionException;
import mx.ferreteria.api.common.i18n.ErrorCode;

class OptimizadorImagenTest {

    private static byte[] imagen(String formato, int w, int h, boolean conAlfa) throws Exception {
        int tipo = conAlfa ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
        BufferedImage img = new BufferedImage(w, h, tipo);
        Graphics2D g = img.createGraphics();
        try {
            g.setColor(conAlfa ? new Color(255, 0, 0, 128) : Color.RED);
            g.fillRect(0, 0, w, h);
            g.setColor(Color.BLUE);
            g.fillRect(0, 0, w / 2, h / 2);
        } finally {
            g.dispose();
        }
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(img, formato, out);
            return out.toByteArray();
        }
    }

    private static byte[] pngConDimensiones(int ancho, int alto) {
        byte[] png = new byte[33];
        byte[] firma = { (byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10 };
        System.arraycopy(firma, 0, png, 0, firma.length);
        escribirInt(png, 8, 13);
        System.arraycopy("IHDR".getBytes(StandardCharsets.US_ASCII), 0, png, 12, 4);
        escribirInt(png, 16, ancho);
        escribirInt(png, 20, alto);
        png[24] = 8;
        png[25] = 2;
        CRC32 crc = new CRC32();
        crc.update(png, 12, 17);
        escribirInt(png, 29, (int) crc.getValue());
        return png;
    }

    private static void escribirInt(byte[] destino, int offset, int valor) {
        destino[offset] = (byte) (valor >>> 24);
        destino[offset + 1] = (byte) (valor >>> 16);
        destino[offset + 2] = (byte) (valor >>> 8);
        destino[offset + 3] = (byte) valor;
    }

    @Test
    @DisplayName("foto grande se reduce al lado máximo y sale como JPEG progresivo")
    void grandeSeReduceAJpeg() throws Exception {
        byte[] original = imagen("png", 2000, 1000, false);

        OptimizadorImagen.ImagenOptimizada r =
                OptimizadorImagen.optimizar(original);

        assertThat(r.contentType()).isEqualTo("image/jpeg");
        assertThat(r.extension()).isEqualTo(".jpg");
        int[] dims = OptimizadorImagen.dimensiones(r.datos());
        assertThat(dims).containsExactly(1600, 800);
        // Magia JPEG (SOI): el PNG plano de prueba comprime mejor que el
        // JPEG, así que no se afirma tamaño aquí.
        assertThat(r.datos()[0]).isEqualTo((byte) 0xFF);
        assertThat(r.datos()[1]).isEqualTo((byte) 0xD8);
        assertThat(r.datos()[2]).isEqualTo((byte) 0xFF);
    }

    @Test
    @DisplayName("PNG con alfa se compone a JPEG legible sin ampliar")
    void pngConAlfaNoSeAmplia() throws Exception {
        byte[] original = imagen("png", 100, 100, true);

        OptimizadorImagen.ImagenOptimizada r =
                OptimizadorImagen.optimizar(original);

        assertThat(r.contentType()).isEqualTo("image/jpeg");
        assertThat(OptimizadorImagen.dimensiones(r.datos())).containsExactly(100, 100);
    }

    @Test
    @DisplayName("bytes que no son una imagen válida se rechazan")
    void corruptosRechazados() {
        byte[] basura = { 0x01, 0x02, 0x03, 0x04 };

        assertThatThrownBy(() -> OptimizadorImagen.optimizar(basura))
                .isInstanceOf(ValidacionException.class)
                .matches(e -> ((ValidacionException) e).errorCode() == ErrorCode.VALOR_INVALIDO);
    }

    @Test
    @DisplayName("lado mayor a 8000 px se rechaza (bomba de descompresión)")
    void dimensionesAbsurdasSeRechazan() throws Exception {
        byte[] enorme = imagen("png", 8001, 10, false);

        assertThatThrownBy(() -> OptimizadorImagen.optimizar(enorme))
                .isInstanceOf(ValidacionException.class)
                .matches(e -> ((ValidacionException) e).errorCode() == ErrorCode.VALOR_INVALIDO);
    }

    @Test
    @DisplayName("más de 20 millones de píxeles se rechazan antes del decode")
    void demasiadosPixelesSeRechazanAntesDeDecodificar() throws Exception {
        byte[] enorme = pngConDimensiones(5000, 5000);

        assertThat(OptimizadorImagen.dimensiones(enorme)).containsExactly(5000, 5000);
        assertThatThrownBy(() -> OptimizadorImagen.optimizar(enorme))
                .isInstanceOf(ValidacionException.class)
                .matches(e -> ((ValidacionException) e).errorCode() == ErrorCode.VALOR_INVALIDO);
    }

    @Test
    @DisplayName("si el límite concurrente está ocupado, la imagen no se decodifica")
    void limiteConcurrente_rechazaCargaAdicional() throws Exception {
        byte[] imagen = imagen("png", 10, 10, false);
        OptimizadorImagen.PERMISOS_DECODIFICACION.acquire(2);
        try {
            assertThatThrownBy(() -> OptimizadorImagen.optimizar(imagen))
                    .isInstanceOf(ValidacionException.class)
                    .matches(e -> ((ValidacionException) e).errorCode()
                            == ErrorCode.SERVICIO_NO_DISPONIBLE);
        } finally {
            OptimizadorImagen.PERMISOS_DECODIFICACION.release(2);
        }
    }
}
