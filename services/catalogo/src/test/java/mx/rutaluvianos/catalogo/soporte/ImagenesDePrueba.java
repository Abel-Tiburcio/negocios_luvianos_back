package mx.rutaluvianos.catalogo.soporte;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import java.util.stream.Stream;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

/** Fotos de mentira para las pruebas, hechas al vuelo (nada de binarios en el repositorio). */
public final class ImagenesDePrueba {

    /** Texto que se mete en el EXIF para comprobar después que ya no está en ningún archivo de salida. */
    public static final String MODELO_DE_CELULAR = "TelefonoSecretoXZ-9000";
    public static final String COORDENADA = "19.4326018N-99.1332049W";

    private ImagenesDePrueba() {
    }

    private static BufferedImage lienzo(int ancho, int alto, boolean alfa) {
        BufferedImage imagen = new BufferedImage(ancho, alto, alfa ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D g = imagen.createGraphics();
        try {
            g.setPaint(new java.awt.GradientPaint(0, 0, Color.ORANGE, ancho, alto, Color.BLUE));
            g.fillRect(0, 0, ancho, alto);
            g.setColor(Color.WHITE);
            g.fillOval(ancho / 4, alto / 4, Math.max(1, ancho / 2), Math.max(1, alto / 2));
        } finally {
            g.dispose();
        }
        return imagen;
    }

    public static byte[] jpg(int ancho, int alto) {
        return escribir(lienzo(ancho, alto, false), "jpeg");
    }

    public static byte[] png(int ancho, int alto) {
        return escribir(lienzo(ancho, alto, true), "png");
    }

    public static byte[] webp(int ancho, int alto) {
        ImageWriter escritor = ImageIO.getImageWritersByMIMEType("image/webp").next();
        try (ByteArrayOutputStream salida = new ByteArrayOutputStream(); ImageOutputStream flujo = ImageIO.createImageOutputStream(salida)) {
            ImageWriteParam p = escritor.getDefaultWriteParam();
            p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            p.setCompressionType("Lossy");
            p.setCompressionQuality(0.8f);
            escritor.setOutput(flujo);
            escritor.write(null, new IIOImage(lienzo(ancho, alto, false), null, null), p);
            flujo.flush();
            return salida.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } finally {
            escritor.dispose();
        }
    }

    private static byte[] escribir(BufferedImage imagen, String formato) {
        try (ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            ImageIO.write(imagen, formato, salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Un JPG con un segmento EXIF que lleva el modelo del celular, unas coordenadas y la orientación pedida (1 a 8). */
    public static byte[] jpgConExif(int ancho, int alto, int orientacion) {
        byte[] base = jpg(ancho, alto);
        byte[] texto = "%s %s".formatted(MODELO_DE_CELULAR, COORDENADA).getBytes(StandardCharsets.US_ASCII);
        ByteArrayOutputStream tiff = new ByteArrayOutputStream();
        // Cabecera TIFF little-endian y un IFD con 2 entradas: orientación (0x0112) y descripción de imagen (0x010E).
        escribir(tiff, 'I', 'I', 0x2A, 0x00, 8, 0, 0, 0);
        escribir(tiff, 2, 0);
        escribir(tiff, 0x0E, 0x01, 2, 0, texto.length + 1, 0, 0, 0, 38, 0, 0, 0);
        escribir(tiff, 0x12, 0x01, 3, 0, 1, 0, 0, 0, orientacion, 0, 0, 0);
        escribir(tiff, 0, 0, 0, 0);
        tiff.writeBytes(texto);
        tiff.write(0);
        byte[] datos = tiff.toByteArray();
        int largo = 2 + 6 + datos.length;
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        salida.write(base, 0, 2);
        escribir(salida, 0xFF, 0xE1, largo >> 8, largo & 0xFF, 'E', 'x', 'i', 'f', 0, 0);
        salida.writeBytes(datos);
        salida.write(base, 2, base.length - 2);
        return salida.toByteArray();
    }

    private static void escribir(ByteArrayOutputStream salida, int... bytes) {
        for (int b : bytes) {
            salida.write(b);
        }
    }

    /**
     * Un PNG válido en su cabecera que DICE medir ancho x alto pero cuyos datos son mínimos: una bomba de descompresión. Pesa
     * unos cientos de bytes; si se intentara decodificar pediría miles de millones de píxeles.
     */
    public static byte[] pngQueDiceMedir(int ancho, int alto) {
        byte[] real = png(2, 2);
        byte[] copia = real.clone();
        escribirEntero(copia, 16, ancho);
        escribirEntero(copia, 20, alto);
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        crc.update(copia, 12, 17);
        escribirEntero(copia, 29, (int) crc.getValue());
        return copia;
    }

    private static void escribirEntero(byte[] b, int pos, int valor) {
        b[pos] = (byte) (valor >>> 24);
        b[pos + 1] = (byte) (valor >>> 16);
        b[pos + 2] = (byte) (valor >>> 8);
        b[pos + 3] = (byte) valor;
    }

    /** Bytes con ruido de un tamaño dado envueltos en una firma JPG (para pasar de 5 MB sin que importe lo demás). */
    public static byte[] relleno(int bytes) {
        byte[] datos = new byte[bytes];
        new Random(42).nextBytes(datos);
        datos[0] = (byte) 0xFF;
        datos[1] = (byte) 0xD8;
        datos[2] = (byte) 0xFF;
        return datos;
    }

    /** Un archivo de otra cosa (ejecutable, HTML, SVG, PDF). */
    public static byte[] ejecutable() {
        return new byte[] {'M', 'Z', (byte) 0x90, 0, 3, 0, 0, 0, 4, 0, 0, 0, (byte) 0xFF, (byte) 0xFF, 0, 0};
    }

    public static byte[] html() {
        return "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8);
    }

    public static byte[] svg() {
        return "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>".getBytes(StandardCharsets.UTF_8);
    }

    public static byte[] pdf() {
        return "%PDF-1.7\n1 0 obj\n<<>>\nendobj\n".getBytes(StandardCharsets.US_ASCII);
    }

    /** Una cabecera ISO-BMFF de una foto HEIC (caja ftyp con la marca heic). */
    public static byte[] heic() {
        byte[] b = new byte[32];
        b[3] = 24;
        b[4] = 'f';
        b[5] = 't';
        b[6] = 'y';
        b[7] = 'p';
        b[8] = 'h';
        b[9] = 'e';
        b[10] = 'i';
        b[11] = 'c';
        return b;
    }

    /** Lo que hay en una carpeta (todos los archivos, recursivo). */
    public static long archivosEn(Path carpeta) {
        if (!Files.exists(carpeta)) {
            return 0;
        }
        try (Stream<Path> s = Files.walk(carpeta)) {
            return s.filter(Files::isRegularFile).count();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static boolean contiene(byte[] datos, byte[] aguja) {
        outer:
        for (int i = 0; i + aguja.length <= datos.length; i++) {
            for (int j = 0; j < aguja.length; j++) {
                if (datos[i + j] != aguja[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }

    public static boolean contiene(byte[] datos, String texto) {
        return contiene(datos, texto.getBytes(StandardCharsets.US_ASCII));
    }

    /** Borra una carpeta temporal de pruebas con todo lo que tenga (incluidos los enlaces, sin seguirlos). */
    public static void borrarRecursivo(Path carpeta) {
        if (carpeta == null || !Files.exists(carpeta, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try (Stream<Path> s = Files.walk(carpeta)) {
            s.sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException e) {
                    // un temporal que no se pudo borrar no cambia el resultado de la prueba
                }
            });
        } catch (IOException e) {
            // idem
        }
    }
}
