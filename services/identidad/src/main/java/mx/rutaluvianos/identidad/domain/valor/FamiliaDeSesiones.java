package mx.rutaluvianos.identidad.domain.valor;

import java.util.Objects;
import java.util.UUID;

/**
 * Identificador de la <strong>familia</strong> de refrescos que nacieron del mismo inicio de sesion
 * (docs/71 §2.4, entrega 7b-2).
 *
 * <p>Cada login abre una familia; cada rotacion crea una fila nueva que hereda la familia. Si un
 * refresco ya rotado vuelve a llegar, se revoca la familia entera de golpe: el ladron no gana nada y
 * la persona se entera porque tendra que volver a entrar (docs/71 §2.3).</p>
 *
 * <p>La primera fila de una familia usa su propio identificador de sesion como familia, de modo que
 * la migracion {@code V3} puede rellenar las filas existentes con {@code familia = id}.</p>
 */
public record FamiliaDeSesiones(UUID valor) {

    public FamiliaDeSesiones {
        Objects.requireNonNull(valor, "El identificador de la familia es obligatorio");
    }

    public static FamiliaDeSesiones generar() {
        return new FamiliaDeSesiones(UUID.randomUUID());
    }

    public static FamiliaDeSesiones de(String texto) {
        Objects.requireNonNull(texto, "El identificador de la familia es obligatorio");
        return new FamiliaDeSesiones(UUID.fromString(texto.trim()));
    }

    @Override
    public String toString() {
        return valor.toString();
    }
}
