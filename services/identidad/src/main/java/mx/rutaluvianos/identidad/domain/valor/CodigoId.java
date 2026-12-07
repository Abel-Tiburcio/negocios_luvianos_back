package mx.rutaluvianos.identidad.domain.valor;

import java.util.Objects;
import java.util.UUID;

/**
 * Identificador del codigo de acceso de 6 digitos (docs/54 seccion 6.2).
 *
 * <p>Es un UUID como {@link UsuarioId}: lo genera la aplicacion, nunca la base de datos.
 * Se tipa aparte para que no se pueda confundir con un identificador de usuario al pasarlo
 * de un metodo a otro.</p>
 */
public record CodigoId(UUID valor) {

    public CodigoId {
        Objects.requireNonNull(valor, "El identificador del código es obligatorio");
    }

    public static CodigoId generar() {
        return new CodigoId(UUID.randomUUID());
    }

    public static CodigoId de(String texto) {
        Objects.requireNonNull(texto, "El identificador del código es obligatorio");
        return new CodigoId(UUID.fromString(texto.trim()));
    }

    @Override
    public String toString() {
        return valor.toString();
    }
}
