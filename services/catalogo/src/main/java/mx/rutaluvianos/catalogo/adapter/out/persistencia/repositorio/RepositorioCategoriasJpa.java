package mx.rutaluvianos.catalogo.adapter.out.persistencia.repositorio;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.CategoriaFila;
import mx.rutaluvianos.catalogo.adapter.out.persistencia.mapeo.MapeadorCategoria;
import mx.rutaluvianos.catalogo.adapter.out.persistencia.soporte.TraductorDeFallosDeEscritura;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioCategorias;
import mx.rutaluvianos.catalogo.domain.error.CategoriaNoEncontrada;
import mx.rutaluvianos.catalogo.domain.modelo.Categoria;

/**
 * Categorías sobre PostgreSQL con JPA. Todo exige una transacción abierta ({@code MANDATORY}); las escrituras, la de
 * administrador (la base lo exige con su política de escritura). Sin relaciones: el árbol entero son 1 consulta.
 */
@Repository
public class RepositorioCategoriasJpa implements RepositorioCategorias {

    static final String INDICE_DE_NOMBRE = "uq_categoria_nombre";
    static final String NOMBRE_REPETIDO = "Ya hay una categoría con ese nombre en ese lugar del árbol";

    private static final String TODAS = """
            SELECT c FROM CategoriaFila c ORDER BY c.nombreNormalizado, c.id
            """;

    private static final String HIJAS = """
            SELECT c FROM CategoriaFila c WHERE c.padreId = :padreId ORDER BY c.nombreNormalizado, c.id
            """;

    private static final String CONTAR_EN_RAIZ = """
            SELECT COUNT(c) FROM CategoriaFila c
            WHERE c.padreId IS NULL AND c.nombreNormalizado = :nombre AND c.id <> :excepto
            """;

    private static final String CONTAR_BAJO_PADRE = """
            SELECT COUNT(c) FROM CategoriaFila c
            WHERE c.padreId = :padreId AND c.nombreNormalizado = :nombre AND c.id <> :excepto
            """;

    /** Un identificador que nunca existe: sirve de «no excluyas a nadie» sin parámetros nulos. */
    private static final UUID NADIE = new UUID(0L, 0L);

    private final MapeadorCategoria mapeador = new MapeadorCategoria();

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Categoria> buscar(UUID id) {
        return Optional.ofNullable(em.find(CategoriaFila.class, id)).map(mapeador::aDominio);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Categoria> listarTodas() {
        return em.createQuery(TODAS, CategoriaFila.class).getResultList().stream().map(mapeador::aDominio).toList();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Categoria> listarHijas(UUID padreId) {
        return em.createQuery(HIJAS, CategoriaFila.class).setParameter("padreId", padreId)
                .getResultList().stream().map(mapeador::aDominio).toList();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean existeNombre(UUID padreId, String nombreNormalizado, UUID exceptoId) {
        var consulta = em.createQuery(padreId == null ? CONTAR_EN_RAIZ : CONTAR_BAJO_PADRE, Long.class)
                .setParameter("nombre", nombreNormalizado)
                .setParameter("excepto", exceptoId == null ? NADIE : exceptoId);
        if (padreId != null) {
            consulta.setParameter("padreId", padreId);
        }
        return consulta.getSingleResult() > 0;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void guardar(Categoria categoria) {
        try {
            em.persist(mapeador.aFilaNueva(categoria));
            em.flush();
        } catch (PersistenceException fallo) {
            throw TraductorDeFallosDeEscritura.traducir(fallo, INDICE_DE_NOMBRE, NOMBRE_REPETIDO);
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Categoria actualizar(Categoria categoria) {
        CategoriaFila fila = em.find(CategoriaFila.class, categoria.id());
        if (fila == null) {
            throw new CategoriaNoEncontrada();
        }
        try {
            mapeador.copiarCambiable(categoria, fila);
            em.flush();
        } catch (PersistenceException fallo) {
            throw TraductorDeFallosDeEscritura.traducir(fallo, INDICE_DE_NOMBRE, NOMBRE_REPETIDO);
        }
        return mapeador.aDominio(fila);
    }
}
