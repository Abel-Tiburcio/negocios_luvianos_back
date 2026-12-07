package mx.rutaluvianos.identidad.domain.valor;

import mx.rutaluvianos.identidad.domain.error.CorreoInvalido;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Correo electronico. Se normaliza a minusculas y sin espacios en los extremos para que
 * Maria@Correo.COM y maria@correo.com sean el mismo valor (CP-IDENT-002).
 */
public record Correo(String valor) {

    private static final Pattern FORMATO =
            Pattern.compile("^[a-z0-9._%+\\-]+@[a-z0-9.\\-]+\\.[a-z]{2,}$");
    private static final int LONGITUD_MAXIMA = 254;

    public Correo {
        String limpio = valor == null ? "" : valor.trim().toLowerCase(Locale.ROOT);
        if (limpio.isEmpty()
                || limpio.length() > LONGITUD_MAXIMA
                || !FORMATO.matcher(limpio).matches()
                || limpio.startsWith(".")
                || limpio.contains("..")
                || limpio.contains(".@")) {
            throw new CorreoInvalido("Revisa tu correo");
        }
        valor = limpio;
    }

    public static Correo de(String valor) {
        return new Correo(valor);
    }

    /** Parte despues de la arroba. */
    public String dominio() {
        return valor.substring(valor.indexOf('@') + 1);
    }

    public boolean mismoQue(Correo otro) {
        return otro != null && valor.equals(otro.valor);
    }

    @Override
    public String toString() {
        return valor;
    }
}
