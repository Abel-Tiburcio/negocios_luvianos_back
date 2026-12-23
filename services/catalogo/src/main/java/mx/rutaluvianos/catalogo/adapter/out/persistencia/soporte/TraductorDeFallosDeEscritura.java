package mx.rutaluvianos.catalogo.adapter.out.persistencia.soporte;

import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.PersistenceException;

import org.hibernate.exception.ConstraintViolationException;

import mx.rutaluvianos.catalogo.domain.error.NombreRepetido;
import mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada;

/**
 * Convierte lo que la base dice de una escritura en el error del dominio que la persona entiende: otra persona
 * cambió lo mismo a la vez (control optimista) o se le adelantó con el mismo nombre (índice único). Cualquier otro
 * fallo se devuelve igual: es un error de verdad y sale como 500 sin detalles.
 */
public final class TraductorDeFallosDeEscritura {

    private TraductorDeFallosDeEscritura() {
    }

    /** Solo el control optimista: otra persona cambió lo mismo a la vez ({@link VersionDesactualizada}); lo demás, igual. */
    public static RuntimeException traducirVersion(PersistenceException fallo) {
        for (Throwable actual = fallo; actual != null; actual = actual.getCause() == actual ? null : actual.getCause()) {
            if (actual instanceof OptimisticLockException || actual instanceof org.hibernate.StaleStateException) {
                return new VersionDesactualizada();
            }
        }
        return fallo;
    }

    /**
     * @param indiceDeNombre nombre del índice único que protege el nombre ({@code uq_categoria_nombre}, ...)
     * @param mensajeRepetido lo que se le dice a la persona si el nombre ya existe
     */
    public static RuntimeException traducir(PersistenceException fallo, String indiceDeNombre, String mensajeRepetido) {
        for (Throwable actual = fallo; actual != null; actual = actual.getCause() == actual ? null : actual.getCause()) {
            if (actual instanceof OptimisticLockException || actual instanceof org.hibernate.StaleStateException) {
                return new VersionDesactualizada();
            }
            if (actual instanceof ConstraintViolationException violacion
                    && indiceDeNombre.equals(violacion.getConstraintName())) {
                return new NombreRepetido(mensajeRepetido);
            }
        }
        return fallo;
    }
}
