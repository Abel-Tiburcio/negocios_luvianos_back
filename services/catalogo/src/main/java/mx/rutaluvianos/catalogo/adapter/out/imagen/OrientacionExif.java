package mx.rutaluvianos.catalogo.adapter.out.imagen;

import java.awt.geom.AffineTransform;

/**
 * La orientación que la cámara anotó en el EXIF de un JPG (1 a 8). El servidor la LEE solo para enderezar la foto antes de borrar
 * todos los metadatos: sin esto, una foto vertical del celular quedaría acostada al quitarle el EXIF. Lo demás del EXIF (GPS,
 * modelo, fecha) no se lee ni se guarda. Cualquier cosa rara se interpreta como «sin orientación» (1).
 */
final class OrientacionExif {

    private OrientacionExif() {
    }

    /** La orientación (1 a 8) de un JPG, o 1 si no trae EXIF o está mal formado. */
    static int leer(byte[] jpg) {
        try {
            int pos = 2;
            while (pos + 4 <= jpg.length && (jpg[pos] & 0xFF) == 0xFF) {
                int marcador = jpg[pos + 1] & 0xFF;
                if (marcador == 0xD9 || marcador == 0xDA) {
                    return 1;
                }
                int largo = u16(jpg, pos + 2, false);
                if (marcador == 0xE1 && largo >= 16 && jpg[pos + 4] == 'E' && jpg[pos + 5] == 'x' && jpg[pos + 6] == 'i'
                        && jpg[pos + 7] == 'f' && jpg[pos + 8] == 0 && jpg[pos + 9] == 0) {
                    return enTiff(jpg, pos + 10, pos + 2 + largo);
                }
                pos += 2 + largo;
            }
        } catch (RuntimeException e) {
            return 1;
        }
        return 1;
    }

    private static int enTiff(byte[] b, int tiff, int fin) {
        boolean pequeno = b[tiff] == 'I' && b[tiff + 1] == 'I';
        if (!pequeno && !(b[tiff] == 'M' && b[tiff + 1] == 'M')) {
            return 1;
        }
        long ifd = u32(b, tiff + 4, pequeno);
        int entradas = u16(b, (int) (tiff + ifd), pequeno);
        for (int i = 0; i < entradas && i < 64; i++) {
            int e = (int) (tiff + ifd + 2 + 12L * i);
            if (e + 12 > fin) {
                return 1;
            }
            if (u16(b, e, pequeno) == 0x0112) {
                int valor = u16(b, e + 8, pequeno);
                return valor >= 1 && valor <= 8 ? valor : 1;
            }
        }
        return 1;
    }

    private static int u16(byte[] b, int i, boolean pequeno) {
        return pequeno ? (b[i] & 0xFF) | (b[i + 1] & 0xFF) << 8 : (b[i] & 0xFF) << 8 | (b[i + 1] & 0xFF);
    }

    private static long u32(byte[] b, int i, boolean pequeno) {
        return pequeno ? (u16(b, i, true) & 0xFFFFL) | (long) u16(b, i + 2, true) << 16
                : (long) u16(b, i, false) << 16 | u16(b, i + 2, false);
    }

    /** La transformación que endereza una imagen de {@code ancho} x {@code alto} con esa orientación; {@code null} si ya está derecha. */
    static AffineTransform transformacion(int orientacion, int ancho, int alto) {
        return switch (orientacion) {
            case 2 -> new AffineTransform(-1, 0, 0, 1, ancho, 0);
            case 3 -> new AffineTransform(-1, 0, 0, -1, ancho, alto);
            case 4 -> new AffineTransform(1, 0, 0, -1, 0, alto);
            case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
            case 6 -> new AffineTransform(0, 1, -1, 0, alto, 0);
            case 7 -> new AffineTransform(0, -1, -1, 0, alto, ancho);
            case 8 -> new AffineTransform(0, -1, 1, 0, 0, ancho);
            default -> null;
        };
    }

    /** {@code true} si la orientación intercambia ancho y alto (5 a 8). */
    static boolean intercambiaLados(int orientacion) {
        return orientacion >= 5 && orientacion <= 8;
    }
}
