package mx.rutaluvianos.identidad.adapter.out.persistencia.soporte;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import jakarta.persistence.OptimisticLockException;

import org.hibernate.StaleStateException;
import org.springframework.dao.OptimisticLockingFailureException;

/**
 * Recuerda <strong>qué versión se entregó</strong> junto con cada agregado leído por un
 * repositorio, para que el guardado pueda condicionar el {@code UPDATE} a esa versión
 * (decisión 158, docs/56 §10.1).
 *
 * <p>El dominio no sabe nada de versiones (docs/56 §4): {@code Usuario}, {@code Sesion} y
 * {@code CodigoAcceso} son Java puro y el mapeador no copia la columna {@code version} en ningún
 * sentido. Si el adaptador se limitara a copiar la versión <em>actual</em> de la fila antes del
 * {@code merge}, toda escritura tendría éxito y una copia obsoleta podría revertir la contraseña o
 * el monto. Por eso el adaptador recuerda la versión que le entregó a cada instancia: al guardar
 * esa misma instancia usa <em>su</em> versión, y si la fila cambió en medio JPA lanza
 * {@link OptimisticLockException}.</p>
 *
 * <p>La llave es la instancia del agregado. Las tres clases de dominio no redefinen
 * {@code equals}, así que {@link WeakHashMap} compara por identidad; además la llave es débil: la
 * entrada desaparece cuando el agregado deja de estar referenciado, y con él la posibilidad de
 * guardarlo. No hay fuga de memoria ni estado global: cada repositorio tiene su propia
 * memoria.</p>
 *
 * <p>Si el agregado <strong>no</strong> viene de una lectura de este repositorio (por ejemplo, se
 * reconstruyó en una prueba o es un alta nueva), no hay versión conocida y el repositorio adopta
 * la versión actual de la fila: sin versión leída no se puede inventar un conflicto, y un alta no
 * tiene fila. Ese camino conserva el comportamiento anterior (gana la última escritura) solo para
 * objetos que nunca pasaron por aquí.</p>
 */
public final class VersionesOptimistas {

    /** Versión leída por instancia del agregado. Llave débil y comparación por identidad. */
    private final Map<Object, Long> porInstancia =
            Collections.synchronizedMap(new WeakHashMap<>());

    /** Anota la versión que se entregó (o que quedó escrita) para ese agregado. */
    public void anotar(Object agregado, long version) {
        porInstancia.put(agregado, version);
    }

    /** Versión que se entregó con ese agregado, o {@code null} si no lo leyó este repositorio. */
    public Long versionDe(Object agregado) {
        return porInstancia.get(agregado);
    }

    /**
     * Dice si el error es un choque de versiones: Hibernate lo reporta como
     * {@link OptimisticLockException} o {@link StaleStateException}, y Spring puede envolverlo en
     * {@link OptimisticLockingFailureException}. Se mira toda la cadena de causas porque el
     * envoltorio cambia según el punto exacto del {@code flush}.
     */
    public static boolean esConflicto(Throwable error) {
        for (Throwable causa = error; causa != null; causa = causa.getCause()) {
            if (causa instanceof OptimisticLockException
                    || causa instanceof StaleStateException
                    || causa instanceof OptimisticLockingFailureException) {
                return true;
            }
        }
        return false;
    }
}
