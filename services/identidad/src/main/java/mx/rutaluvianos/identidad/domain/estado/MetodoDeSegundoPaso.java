package mx.rutaluvianos.identidad.domain.estado;

import java.util.Optional;

/**
 * Qué eligió la persona como segundo paso (decisión 231): app autenticadora o código por correo.
 *
 * <p>El código ({@link #codigo()}) es lo que viaja por la API y lo que se guarda.</p>
 */
public enum MetodoDeSegundoPaso {

    /** App autenticadora en el celular (TOTP, RFC 6238): lo normal. */
    APP("app"),

    /** Código de 6 dígitos por correo: el respaldo. */
    CORREO("correo");

    private final String codigo;

    MetodoDeSegundoPaso(String codigo) {
        this.codigo = codigo;
    }

    public String codigo() {
        return codigo;
    }

    public static Optional<MetodoDeSegundoPaso> buscar(String codigo) {
        if (codigo == null) {
            return Optional.empty();
        }
        for (MetodoDeSegundoPaso metodo : values()) {
            if (metodo.codigo.equalsIgnoreCase(codigo.trim())) {
                return Optional.of(metodo);
            }
        }
        return Optional.empty();
    }
}
