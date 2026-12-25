package mx.rutaluvianos.catalogo.domain.valor;

import java.util.Set;

import mx.rutaluvianos.catalogo.domain.error.FormatoDeImagenNoSoportado;
import mx.rutaluvianos.catalogo.domain.error.ImagenInvalida;

/**
 * El formato de una foto de entrada, decidido <strong>por la firma de sus bytes</strong> (docs/90 F7): el {@code Content-Type},
 * la extensión y el nombre del archivo no cuentan. Solo JPG, PNG y WebP; HEIC/HEIF se rechaza con un mensaje propio porque no hay
 * decodificador en Java (docs/90 decisión 3) y el front debe convertirlo antes de subir.
 */
public enum FormatoDeImagen {

    JPEG,
    PNG,
    WEBP;

    private static final byte[] FIRMA_PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};

    /** Las marcas de la caja {@code ftyp} que usan HEIC y HEIF (iPhone). */
    private static final Set<String> MARCAS_HEIF = Set.of("heic", "heix", "hevc", "hevx", "heim", "heis", "hevm", "hevs",
            "mif1", "msf1");

    /**
     * @throws ImagenInvalida                si el archivo está vacío
     * @throws FormatoDeImagenNoSoportado    si no es JPG, PNG ni WebP (HEIC con su mensaje propio)
     */
    public static FormatoDeImagen detectar(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new ImagenInvalida("El archivo está vacío");
        }
        if (empiezaCon(bytes, new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF})) {
            return JPEG;
        }
        if (empiezaCon(bytes, FIRMA_PNG)) {
            return PNG;
        }
        if (bytes.length >= 12 && texto(bytes, 0, 4).equals("RIFF") && texto(bytes, 8, 4).equals("WEBP")) {
            return WEBP;
        }
        if (bytes.length >= 12 && texto(bytes, 4, 4).equals("ftyp") && MARCAS_HEIF.contains(texto(bytes, 8, 4).toLowerCase(java.util.Locale.ROOT))) {
            throw new FormatoDeImagenNoSoportado(
                    "Las fotos HEIC o HEIF no se aceptan: conviértela a JPG, PNG o WebP antes de subirla");
        }
        throw new FormatoDeImagenNoSoportado("El archivo no es una foto JPG, PNG ni WebP");
    }

    private static boolean empiezaCon(byte[] bytes, byte[] firma) {
        if (bytes.length < firma.length) {
            return false;
        }
        for (int i = 0; i < firma.length; i++) {
            if (bytes[i] != firma[i]) {
                return false;
            }
        }
        return true;
    }

    private static String texto(byte[] bytes, int desde, int largo) {
        StringBuilder texto = new StringBuilder(largo);
        for (int i = desde; i < desde + largo; i++) {
            texto.append((char) (bytes[i] & 0x7F));
        }
        return texto.toString();
    }
}
