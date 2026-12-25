package mx.rutaluvianos.catalogo.adapter.out.persistencia.repositorio;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.ImagenFila;
import mx.rutaluvianos.catalogo.adapter.out.persistencia.mapeo.MapeadorImagen;
import mx.rutaluvianos.catalogo.adapter.out.persistencia.soporte.TraductorDeFallosDeEscritura;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioImagenes;
import mx.rutaluvianos.catalogo.domain.modelo.ImagenProducto;

/**
 * Fotos sobre PostgreSQL con JPA. Exige la transacción ya abierta ({@code MANDATORY}): la del negocio (RLS) o la pública (solo
 * lectura). El orden único es DIFERIBLE: al reordenar o renumerar se difiere dentro de la transacción y la base lo comprueba al
 * confirmar. La principal (índice único parcial) NO es diferible: se quita la anterior antes de poner la nueva.
 */
@Repository
public class RepositorioImagenesJpa implements RepositorioImagenes {

    private static final String DE_PRODUCTO = """
            SELECT i FROM ImagenFila i WHERE i.productoId = :productoId ORDER BY i.orden
            """;

    private static final String DIFERIR_ORDEN = """
            SET CONSTRAINTS catalogo.uq_imagen_producto_orden DEFERRED
            """;

    private final MapeadorImagen mapeador = new MapeadorImagen();

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void guardar(ImagenProducto imagen) {
        try {
            em.persist(mapeador.aFilaNueva(imagen));
            em.flush();
        } catch (PersistenceException fallo) {
            throw TraductorDeFallosDeEscritura.traducirVersion(fallo);
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<ImagenProducto> buscar(UUID imagenId) {
        return Optional.ofNullable(em.find(ImagenFila.class, imagenId)).map(mapeador::aDominio);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<ImagenProducto> listarDeProducto(UUID productoId) {
        return em.createQuery(DE_PRODUCTO, ImagenFila.class).setParameter("productoId", productoId)
                .getResultList().stream().map(mapeador::aDominio).toList();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void borrarYRenumerar(UUID productoId, UUID imagenId) {
        try {
            em.createNativeQuery(DIFERIR_ORDEN).executeUpdate();
            List<ImagenFila> filas = em.createQuery(DE_PRODUCTO, ImagenFila.class).setParameter("productoId", productoId)
                    .getResultList();
            ImagenFila borrada = filas.stream().filter(f -> f.getId().equals(imagenId)).findFirst().orElseThrow();
            boolean eraPrincipal = borrada.isPrincipal();
            em.remove(borrada);
            em.flush();
            int lugar = 1;
            boolean falta = eraPrincipal;
            for (ImagenFila fila : filas) {
                if (fila == borrada) {
                    continue;
                }
                fila.setOrden(lugar++);
                if (falta) {
                    // La siguiente por orden releva a la principal borrada.
                    fila.setPrincipal(true);
                    falta = false;
                }
            }
            em.flush();
        } catch (PersistenceException fallo) {
            throw TraductorDeFallosDeEscritura.traducirVersion(fallo);
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<ImagenProducto> reordenar(UUID productoId, List<UUID> ordenNuevo, UUID principalId, Instant ahora) {
        try {
            em.createNativeQuery(DIFERIR_ORDEN).executeUpdate();
            Map<UUID, ImagenFila> filas = new HashMap<>();
            for (ImagenFila fila : em.createQuery(DE_PRODUCTO, ImagenFila.class).setParameter("productoId", productoId)
                    .getResultList()) {
                filas.put(fila.getId(), fila);
            }
            Instant momento = ahora.truncatedTo(ChronoUnit.MICROS);
            // Primero se baja la principal que deja de serlo (el índice parcial no es diferible), luego se sube la nueva.
            for (ImagenFila fila : filas.values()) {
                if (fila.isPrincipal() && !fila.getId().equals(principalId)) {
                    fila.setPrincipal(false);
                    fila.setActualizadoEn(momento);
                }
            }
            em.flush();
            int lugar = 1;
            for (UUID id : ordenNuevo) {
                ImagenFila fila = filas.get(id);
                boolean principal = id.equals(principalId);
                if (fila.getOrden() != lugar || fila.isPrincipal() != principal) {
                    fila.setOrden(lugar);
                    fila.setPrincipal(principal);
                    fila.setActualizadoEn(momento);
                }
                lugar++;
            }
            em.flush();
            return ordenNuevo.stream().map(filas::get).map(mapeador::aDominio).toList();
        } catch (PersistenceException fallo) {
            throw TraductorDeFallosDeEscritura.traducirVersion(fallo);
        }
    }
}
