package mx.rutaluvianos.identidad.domain.valor;

import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.error.NombreInvalido;
import java.util.regex.Pattern;

/**
 * Nombre y apellidos de una persona: 2 a 60 caracteres cada uno, solo letras, espacios,
 * apostrofos y guiones; nunca solo espacios ni numeros (CP-IDENT-010).
 */
public record NombrePersona(String nombre, String apellidos) {

    private static final Pattern PERMITIDO = Pattern.compile("^[\\p{L}][\\p{L}\\s'’\\-]{0,59}$");
    private static final int LONGITUD_MINIMA = 2;
    private static final int LONGITUD_MAXIMA = 60;

    public NombrePersona {
        nombre = normalizar(nombre, "El nombre");
        apellidos = normalizar(apellidos, "Los apellidos");
    }

    /** Nombre que se guarda al dar de baja la cuenta. */
    public static NombrePersona anonimizado() {
        return new NombrePersona("Usuario", "Anónimo");
    }

    public String nombreCompleto() {
        return nombre + " " + apellidos;
    }

    private static String normalizar(String valor, String campo) {
        String limpio = valor == null ? "" : valor.trim().replaceAll("\\s+", " ");
        boolean tieneLetras = limpio.chars().anyMatch(Character::isLetter);
        boolean tieneNumeros = limpio.chars().anyMatch(Character::isDigit);
        if (limpio.length() < LONGITUD_MINIMA
                || limpio.length() > LONGITUD_MAXIMA
                || !tieneLetras
                || tieneNumeros
                || !PERMITIDO.matcher(limpio).matches()) {
            throw new NombreInvalido(campo + " debe tener entre 2 y 60 letras, sin números");
        }
        return limpio;
    }

    @Override
    public String toString() {
        return nombreCompleto();
    }
}
