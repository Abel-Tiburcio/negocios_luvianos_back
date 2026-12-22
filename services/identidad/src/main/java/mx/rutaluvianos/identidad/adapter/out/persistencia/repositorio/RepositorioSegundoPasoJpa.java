package mx.rutaluvianos.identidad.adapter.out.persistencia.repositorio;

import java.util.Optional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.identidad.adapter.out.persistencia.entidad.SegundoPasoFila;
import mx.rutaluvianos.identidad.adapter.out.persistencia.mapeo.MapeadorSegundoPaso;
import mx.rutaluvianos.identidad.adapter.out.persistencia.soporte.VersionesOptimistas;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioSegundoPaso;
import mx.rutaluvianos.identidad.domain.error.ConcurrenciaEnConflicto;
import mx.rutaluvianos.identidad.domain.modelo.SegundoPaso;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * {@link RepositorioSegundoPaso} sobre {@code identidad.segundo_paso} (V7).
 *
 * <p>Con bloqueo optimista ({@code version}): si dos peticiones leen la misma fila y las dos escriben,
 * la segunda recibe {@link ConcurrenciaEnConflicto}. Eso es lo que impide que dos intentos simultáneos
 * con el mismo código de la app pasen los dos (S9) o que una ráfaga de intentos se salte la cuenta de
 * fallos (S11).</p>
 */
@Repository
public class RepositorioSegundoPasoJpa implements RepositorioSegundoPaso {

    private final MapeadorSegundoPaso mapeador = new MapeadorSegundoPaso();

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional(readOnly = true)
    public Optional<SegundoPaso> buscarDe(UsuarioId usuarioId) {
        return Optional.ofNullable(em.find(SegundoPasoFila.class, usuarioId.valor()))
                .map(mapeador::aDominio);
    }

    @Override
    @Transactional
    public void guardar(SegundoPaso segundoPaso) {
        SegundoPasoFila fila = mapeador.aFila(segundoPaso);
        try {
            SegundoPasoFila existente = em.find(SegundoPasoFila.class, fila.getUsuarioId());
            if (existente == null) {
                fila.setVersion(0);
                em.persist(fila);
                em.flush();
                segundoPaso.anotarVersion(fila.getVersion());
            } else {
                // La versión que el agregado leyó: si cambió mientras tanto, el merge falla (S9, S11).
                SegundoPasoFila gestionada = em.merge(fila);
                em.flush();
                segundoPaso.anotarVersion(gestionada.getVersion());
            }
        } catch (OptimisticLockingFailureException error) {
            throw new ConcurrenciaEnConflicto();
        } catch (PersistenceException error) {
            if (VersionesOptimistas.esConflicto(error)) {
                throw new ConcurrenciaEnConflicto();
            }
            throw error;
        }
    }
}
