package mx.rutaluvianos.catalogo.domain.valor;

import java.math.BigDecimal;

import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;

/**
 * Un número entero de 0 o más que llega como número de JSON: el stock de un artículo y los límites del plan. Se recibe como
 * {@link BigDecimal} (no como entero) a propósito: Jackson convertiría {@code 5.5} en {@code 5} sin avisar, y aquí un decimal
 * es un 400. Se rechaza lo negativo, lo que tiene decimales y lo que no cabe en un entero de 32 bits, sin crear nunca un
 * número enorme ({@code 1e999}). Los errores no repiten lo recibido.
 */
public final class Cantidad {

    private static final int MAXIMO_DE_DIGITOS = 10;

    private Cantidad() {
    }

    /** Obligatoria: un entero de 0 o más. */
    public static int entera(BigDecimal crudo, String queEs) {
        if (crudo == null) {
            throw new SolicitudDeCatalogoInvalida("Falta %s".formatted(queEs));
        }
        if (crudo.signum() < 0) {
            throw new SolicitudDeCatalogoInvalida("%s no puede ser negativo".formatted(mayuscula(queEs)));
        }
        if ((long) crudo.precision() - crudo.scale() > MAXIMO_DE_DIGITOS) {
            throw new SolicitudDeCatalogoInvalida("%s es demasiado grande".formatted(mayuscula(queEs)));
        }
        // Sin ceros de la cola: 5.0 es 5; 5.5 y 1e-999999999 no son enteros (y nunca se calcula una potencia enorme).
        BigDecimal limpio = crudo.stripTrailingZeros();
        if (limpio.scale() > 0) {
            throw new SolicitudDeCatalogoInvalida("%s debe ser un número entero".formatted(mayuscula(queEs)));
        }
        try {
            return limpio.intValueExact();
        } catch (ArithmeticException e) {
            throw new SolicitudDeCatalogoInvalida("%s es demasiado grande".formatted(mayuscula(queEs)));
        }
    }

    /** Opcional: {@code null} significa «sin límite»; si viene, un entero de 0 o más. */
    public static Integer enteraONula(BigDecimal crudo, String queEs) {
        return crudo == null ? null : entera(crudo, queEs);
    }

    private static String mayuscula(String texto) {
        return Character.toUpperCase(texto.charAt(0)) + texto.substring(1);
    }
}
