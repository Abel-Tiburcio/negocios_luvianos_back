package mx.rutaluvianos.catalogo.adapter.out.persistencia.repositorio;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.AtributoCategoriaFila;
import mx.rutaluvianos.catalogo.adapter.out.persistencia.mapeo.MapeadorAtributoDeCategoria;
import mx.rutaluvianos.catalogo.adapter.out.persistencia.soporte.TraductorDeFallosDeEscritura;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioAtributosDeCategoria;
import mx.rutaluvianos.catalogo.domain.error.AtributoNoEncontrado;
import mx.rutaluvianos.catalogo.domain.modelo.AtributoDeCategoria;

/** Atributos de categoría sobre PostgreSQL con JPA; mismas reglas de transacción que {@link RepositorioCategoriasJpa}. */
@Repository
public class RepositorioAtributosDeCategoriaJpa implements RepositorioAtributosDeCategoria {

    static final String INDICE_DE_NOMBRE = "uq_atributo_categoria_nombre";
    static final String NOMBRE_REPETIDO = "Ya hay un atributo con ese nombre en esa categoría";

    private static final String TODOS = """
            SELECT a FROM AtributoCategoriaFila a ORDER BY a.nombreNormalizado, a.id
            """;

    private static final String DE_CATEGORIAS = """
            SELECT a FROM AtributoCategoriaFila a WHERE a.categoriaId IN :categorias ORDER BY a.nombreNormalizado, a.id
            """;

    private final MapeadorAtributoDeCategoria mapeador = new MapeadorAtributoDeCategoria();

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<AtributoDeCategoria> buscar(UUID id) {
        return Optional.ofNullable(em.find(AtributoCategoriaFila.class, id)).map(mapeador::aDominio);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<AtributoDeCategoria> listarTodos() {
        return em.createQuery(TODOS, AtributoCategoriaFila.class).getResultList().stream()
                .map(mapeador::aDominio).toList();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<AtributoDeCategoria> listarDe(Collection<UUID> categoriaIds) {
        if (categoriaIds.isEmpty()) {
            return List.of();
        }
        return em.createQuery(DE_CATEGORIAS, AtributoCategoriaFila.class).setParameter("categorias", categoriaIds)
                .getResultList().stream().map(mapeador::aDominio).toList();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void guardar(AtributoDeCategoria atributo) {
        try {
            em.persist(mapeador.aFilaNueva(atributo));
            em.flush();
        } catch (PersistenceException fallo) {
            throw TraductorDeFallosDeEscritura.traducir(fallo, INDICE_DE_NOMBRE, NOMBRE_REPETIDO);
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public AtributoDeCategoria actualizar(AtributoDeCategoria atributo) {
        AtributoCategoriaFila fila = em.find(AtributoCategoriaFila.class, atributo.id());
        if (fila == null) {
            throw new AtributoNoEncontrado();
        }
        try {
            mapeador.copiarCambiable(atributo, fila);
            em.flush();
        } catch (PersistenceException fallo) {
            throw TraductorDeFallosDeEscritura.traducir(fallo, INDICE_DE_NOMBRE, NOMBRE_REPETIDO);
        }
        return mapeador.aDominio(fila);
    }
}
