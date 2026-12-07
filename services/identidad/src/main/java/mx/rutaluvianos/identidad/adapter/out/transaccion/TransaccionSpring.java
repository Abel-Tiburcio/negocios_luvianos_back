package mx.rutaluvianos.identidad.adapter.out.transaccion;

import java.util.function.Supplier;

import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import mx.rutaluvianos.identidad.application.port.salida.Transaccion;

/**
 * Implementacion del puerto {@link Transaccion} con Spring (decision 167, docs/56 seccion 11).
 *
 * <p>Usa un {@link TransactionTemplate} sobre el {@link PlatformTransactionManager} que inyecta
 * Spring (el de JPA). Es la <strong>unica</strong> pieza que sabe de transacciones de verdad: el
 * dominio y la aplicacion solo ven el puerto.</p>
 *
 * <p><strong>Propagacion {@code REQUIRED}:</strong> si el hilo ya trae una transaccion abierta,
 * este bloque se <em>une</em> a ella en vez de abrir otra. Asi, llamar al caso de uso desde un
 * controlador transaccional no parte el trabajo en dos transacciones, y el todo-o-nada sigue
 * siendo uno solo. Si no hay ninguna, se abre una y se cierra aqui.</p>
 *
 * <p>La plantilla revierte ante cualquier {@link RuntimeException} o {@link Error} (las unicas
 * que puede lanzar un {@link Supplier}) y vuelve a lanzar la excepcion original, que es lo que
 * el caso de uso necesita para no devolver un exito falso.</p>
 */
@Component
public class TransaccionSpring implements Transaccion {

    private final TransactionTemplate plantilla;

    public TransaccionSpring(PlatformTransactionManager gestorDeTransacciones) {
        if (gestorDeTransacciones == null) {
            throw new IllegalArgumentException("El gestor de transacciones es obligatorio");
        }
        this.plantilla = new TransactionTemplate(gestorDeTransacciones);
        // REQUIRED: unirse a la transaccion en curso; abrir una nueva solo si no hay.
        this.plantilla.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);
    }

    @Override
    public <T> T ejecutar(Supplier<T> trabajo) {
        if (trabajo == null) {
            throw new IllegalArgumentException("El trabajo a ejecutar es obligatorio");
        }
        return plantilla.execute(estado -> trabajo.get());
    }
}
