package mx.rutaluvianos.identidad.domain.valor;

import mx.rutaluvianos.identidad.domain.error.TelefonoInvalido;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Telefono mexicano en formato E.164 (+52 y 10 digitos nacionales).
 * Acepta diez digitos, la forma con 00, la de 52 y la de +52; siempre guarda la de +52.
 *
 * <p>El valor de diez ceros esta <strong>reservado</strong> como marcador de cuenta dada de
 * baja: solo se crea con {@link #anonimizado()} y el constructor normal lo rechaza, para que
 * ningun usuario real pueda quedarse con el y choque con el indice unico parcial (docs/39 3 bis).</p>
 */
public final class Telefono {

    private static final String PREFIJO_PAIS = "+52";
    private static final String MARCADOR_ANONIMO = "0000000000";
    private static final Pattern DIEZ_DIGITOS = Pattern.compile("^\\d{10}$");
    private static final Pattern DOCE_DIGITOS = Pattern.compile("^\\d{12}$");
    private static final Pattern SOLO_CEROS = Pattern.compile("^0{10}$");

    private final String valor;

    public Telefono(String valor) {
        String limpio = valor == null ? "" : valor.replaceAll("[\\s().\\-]", "");
        if (limpio.matches("^00\\d{12}$")) {
            limpio = "+" + limpio.substring(2);
        }
        if (DOCE_DIGITOS.matcher(limpio).matches() && limpio.startsWith("52")) {
            limpio = "+" + limpio;
        }
        String nacional = limpio.startsWith(PREFIJO_PAIS)
                ? limpio.substring(PREFIJO_PAIS.length())
                : limpio;
        if (!DIEZ_DIGITOS.matcher(nacional).matches()) {
            throw new TelefonoInvalido("El teléfono debe tener 10 dígitos");
        }
        if (SOLO_CEROS.matcher(nacional).matches()) {
            throw new TelefonoInvalido("Ese teléfono no es válido");
        }
        this.valor = PREFIJO_PAIS + nacional;
    }

    /** Solo para {@link #anonimizado()}: es el unico camino que produce el marcador reservado. */
    private Telefono() {
        this.valor = PREFIJO_PAIS + MARCADOR_ANONIMO;
    }

    public static Telefono de(String valor) {
        return new Telefono(valor);
    }

    /** Telefono que se guarda cuando la cuenta se da de baja: ya no identifica a nadie. */
    public static Telefono anonimizado() {
        return new Telefono();
    }

    /** Los 10 digitos nacionales, sin prefijo de pais. */
    public String nacional() {
        return valor.substring(PREFIJO_PAIS.length());
    }

    public String valor() {
        return valor;
    }

    public boolean mismoQue(Telefono otro) {
        return otro != null && valor.equals(otro.valor);
    }

    @Override
    public String toString() {
        return valor;
    }

    @Override
    public boolean equals(Object otro) {
        return otro instanceof Telefono telefono && valor.equals(telefono.valor);
    }

    @Override
    public int hashCode() {
        return Objects.hash(valor);
    }
}
