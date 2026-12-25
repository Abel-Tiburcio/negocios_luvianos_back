package mx.rutaluvianos.catalogo.adapter.out.transaccion;

import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import mx.rutaluvianos.catalogo.application.port.salida.Transaccion;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDeAdministracion;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDeAdministracionDeNegocio;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDelDueno;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDeServicio;

/**
 * Implementación del puerto {@link Transaccion} con Spring, y la <strong>única pieza que fija el negocio
 * activo</strong> de la base (aislamiento por RLS).
 *
 * <p><strong>Cómo se fija:</strong> dentro de la transacción, antes del trabajo, corre
 * {@code SELECT set_config('app.negocio_id', <uuid>, true)}. El tercer argumento ({@code true}) hace el
 * valor <em>local a la transacción</em>: PostgreSQL lo borra al confirmar o revertir. Con
 * {@code false} el valor se quedaría en la conexión del pool y la petición siguiente —de otro
 * negocio— lo heredaría; esa es la fuga que las pruebas vigilan.</p>
 *
 * <p><strong>No se anida:</strong> {@link #ejecutarEnNegocio} se niega a correr si ya hay una
 * transacción abierta en el hilo, porque se uniría a ella y el negocio activo cambiaría a mitad de
 * camino. El valor sale de un {@link UUID} ya validado, nunca de texto de la petición.</p>
 */
@Component
public class TransaccionSpring implements Transaccion, TransaccionDeAdministracion,
        TransaccionDeAdministracionDeNegocio, TransaccionDelDueno, mx.rutaluvianos.catalogo.application.port.salida.TransaccionPublica,
        TransaccionDeServicio {

    private static final String FIJAR_NEGOCIO = """
            SELECT set_config('app.negocio_id', CAST(:negocio AS text), true)
            """;

    /**
     * Fija el administrador activo de la transacción (tablas globales: categorías y atributos). Valor fijo, nunca
     * de la petición; {@code true} lo borra al confirmar o revertir, igual que el negocio activo.
     */
    private static final String FIJAR_ADMINISTRADOR = """
            SELECT set_config('app.admin', 'true', true)
            """;

    /**
     * Fija la persona dueña de la transacción (para leer «mis negocios» sin un negocio activo). El valor sale del
     * {@code sub} del token ya validado, como {@link UUID}; {@code true} lo borra al confirmar o revertir.
     */
    private static final String FIJAR_DUENO = """
            SELECT set_config('app.dueno_id', CAST(:dueno AS text), true)
            """;

    /** Marca la lectura pública de la transacción (fichas de productos publicados). Valor fijo; {@code true} lo borra al terminar. */
    private static final String FIJAR_PUBLICO = """
            SELECT set_config('app.publico', 'true', true)
            """;

    /**
     * Marca que quien actúa es un servicio de la plataforma (reservas de stock y su caducidad). Valor fijo, nunca de la
     * petición; {@code true} lo borra al confirmar o revertir. Solo la usan los casos de uso de reservas, después de que la
     * seguridad validó un token de servicio.
     */
    private static final String FIJAR_SERVICIO = """
            SELECT set_config('app.servicio', 'true', true)
            """;

    private final TransactionTemplate plantilla;

    @PersistenceContext
    private EntityManager em;

    public TransaccionSpring(PlatformTransactionManager gestorDeTransacciones) {
        Objects.requireNonNull(gestorDeTransacciones, "El gestor de transacciones es obligatorio");
        this.plantilla = new TransactionTemplate(gestorDeTransacciones);
        this.plantilla.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);
    }

    @Override
    public <T> T ejecutar(Supplier<T> trabajo) {
        Objects.requireNonNull(trabajo, "El trabajo a ejecutar es obligatorio");
        return plantilla.execute(estado -> trabajo.get());
    }

    @Override
    public <T> T ejecutarEnNegocio(UUID negocioId, Supplier<T> trabajo) {
        Objects.requireNonNull(negocioId, "El negocio es obligatorio");
        Objects.requireNonNull(trabajo, "El trabajo a ejecutar es obligatorio");
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("No se puede fijar el negocio activo dentro de otra transaccion");
        }
        return plantilla.execute(estado -> {
            em.createNativeQuery(FIJAR_NEGOCIO)
                    .setParameter("negocio", negocioId.toString())
                    .getSingleResult();
            return trabajo.get();
        });
    }

    @Override
    public <T> T ejecutarComoAdmin(Supplier<T> trabajo) {
        Objects.requireNonNull(trabajo, "El trabajo a ejecutar es obligatorio");
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("No se puede fijar el administrador activo dentro de otra transaccion");
        }
        return plantilla.execute(estado -> {
            em.createNativeQuery(FIJAR_ADMINISTRADOR).getSingleResult();
            return trabajo.get();
        });
    }

    @Override
    public <T> T ejecutarComoAdminEnNegocio(UUID negocioId, Supplier<T> trabajo) {
        Objects.requireNonNull(negocioId, "El negocio es obligatorio");
        Objects.requireNonNull(trabajo, "El trabajo a ejecutar es obligatorio");
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("No se puede fijar el administrador activo dentro de otra transaccion");
        }
        return plantilla.execute(estado -> {
            em.createNativeQuery(FIJAR_ADMINISTRADOR).getSingleResult();
            em.createNativeQuery(FIJAR_NEGOCIO).setParameter("negocio", negocioId.toString()).getSingleResult();
            return trabajo.get();
        });
    }

    @Override
    public <T> T ejecutarComoDueno(UUID usuarioId, Supplier<T> trabajo) {
        Objects.requireNonNull(usuarioId, "La persona duena es obligatoria");
        Objects.requireNonNull(trabajo, "El trabajo a ejecutar es obligatorio");
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("No se puede fijar la persona duena dentro de otra transaccion");
        }
        return plantilla.execute(estado -> {
            em.createNativeQuery(FIJAR_DUENO).setParameter("dueno", usuarioId.toString()).getSingleResult();
            return trabajo.get();
        });
    }

    @Override
    public <T> T ejecutarComoPublico(Supplier<T> trabajo) {
        Objects.requireNonNull(trabajo, "El trabajo a ejecutar es obligatorio");
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("No se puede fijar la lectura publica dentro de otra transaccion");
        }
        return plantilla.execute(estado -> {
            em.createNativeQuery(FIJAR_PUBLICO).getSingleResult();
            return trabajo.get();
        });
    }

    @Override
    public <T> T ejecutarComoServicio(Supplier<T> trabajo) {
        Objects.requireNonNull(trabajo, "El trabajo a ejecutar es obligatorio");
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("No se puede fijar el modo servicio dentro de otra transaccion");
        }
        return plantilla.execute(estado -> {
            em.createNativeQuery(FIJAR_SERVICIO).getSingleResult();
            return trabajo.get();
        });
    }
}
