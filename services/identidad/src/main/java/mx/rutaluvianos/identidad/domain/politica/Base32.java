package mx.rutaluvianos.identidad.domain.politica;

import java.util.Objects;

/**
 * Base32 de RFC 4648 sin relleno: el formato en que las apps autenticadoras reciben el secreto.
 *
 * <p>Solo codifica: el servidor nunca necesita leer un secreto en Base32, porque lo guarda en bytes.</p>
 */
public final class Base32 {

    private static final char[] ALFABETO = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".toCharArray();

    private Base32() {
    }

    public static String codificar(byte[] bytes) {
        Objects.requireNonNull(bytes, "Los bytes son obligatorios");
        StringBuilder texto = new StringBuilder((bytes.length * 8 + 4) / 5);
        int acumulado = 0;
        int bits = 0;
        for (byte actual : bytes) {
            acumulado = (acumulado << 8) | (actual & 0xFF);
            bits += 8;
            while (bits >= 5) {
                texto.append(ALFABETO[(acumulado >> (bits - 5)) & 0x1F]);
                bits -= 5;
            }
            acumulado &= (1 << bits) - 1;
        }
        if (bits > 0) {
            texto.append(ALFABETO[(acumulado << (5 - bits)) & 0x1F]);
        }
        return texto.toString();
    }
}
