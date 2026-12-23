package mx.rutaluvianos.catalogo.domain.valor;

import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;

/**
 * El teléfono del local: de 10 a 15 dígitos (el máximo de E.164) con un {@code +} opcional al principio. Se aceptan
 * espacios, guiones, puntos y paréntesis al escribirlo y se guardan quitados. Nunca sale en una respuesta pública
 * (docs/84 §5.1) y en la auditoría solo se anota {@linkplain #enmascarado enmascarado}.
 */
public record Telefono(String numero) {

    private static final int MINIMO_DE_DIGITOS = 10;
    private static final int MAXIMO_DE_DIGITOS = 15;
    private static final String MENSAJE = "El teléfono no es válido: usa de 10 a 15 dígitos";

    public Telefono {
        if (numero == null || !numero.matches("\\+?[0-9]{%d,%d}".formatted(MINIMO_DE_DIGITOS, MAXIMO_DE_DIGITOS))) {
            throw new SolicitudDeCatalogoInvalida(MENSAJE);
        }
    }

    /** Valida lo que escribió la persona y lo deja sin separadores; no repite el texto en el error. */
    public static Telefono de(String crudo) {
        if (crudo == null) {
            throw new SolicitudDeCatalogoInvalida(MENSAJE);
        }
        StringBuilder limpio = new StringBuilder();
        for (int i = 0; i < crudo.length(); i++) {
            char c = crudo.charAt(i);
            if ((c >= '0' && c <= '9') || (c == '+' && i == 0)) {
                limpio.append(c);
            } else if (c != ' ' && c != '-' && c != '.' && c != '(' && c != ')') {
                throw new SolicitudDeCatalogoInvalida(MENSAJE);
            }
        }
        return new Telefono(limpio.toString());
    }

    /** Solo los últimos cuatro dígitos; para la auditoría. */
    public String enmascarado() {
        return "******%s".formatted(numero.substring(numero.length() - 4));
    }
}
