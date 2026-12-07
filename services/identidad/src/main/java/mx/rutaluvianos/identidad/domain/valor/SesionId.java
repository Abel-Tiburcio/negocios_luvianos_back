package mx.rutaluvianos.identidad.domain.valor;

import java.util.Objects;
import java.util.UUID;

/**
 * Identificador de una sesion abierta (docs/55 seccion 2.2).
 *
 * <p>Es un UUID como {@link UsuarioId}: lo genera la aplicacion, nunca la base de datos. Se tipa
 * aparte para que no se pueda confundir con el identificador de un usuario al pasarlo de un metodo
 * a otro.</p>
 */
public record SesionId(UUID valor) {

    public SesionId {
        Objects.requireNonNull(valor, "El identificador de la sesión es obligatorio");
    }

    public static SesionId generar() {
        return new SesionId(UUID.randomUUID());
    }

    public static SesionId de(String texto) {
        Objects.requireNonNull(texto, "El identificador de la sesión es obligatorio");
        return new SesionId(UUID.fromString(texto.trim()));
    }

    @Override
    public String toString() {
        return valor.toString();
    }
}
