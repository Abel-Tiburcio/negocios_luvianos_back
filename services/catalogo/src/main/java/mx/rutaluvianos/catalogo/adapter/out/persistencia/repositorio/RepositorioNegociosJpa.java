package mx.rutaluvianos.catalogo.adapter.out.persistencia.repositorio;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.NegocioFila;
import mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.SucursalFila;
import mx.rutaluvianos.catalogo.adapter.out.persistencia.mapeo.MapeadorNegocio;
import mx.rutaluvianos.catalogo.adapter.out.persistencia.soporte.TraductorDeFallosDeEscritura;
import mx.rutaluvianos.catalogo.application.dto.FichaPublicaDeNegocio;
import mx.rutaluvianos.catalogo.application.dto.ResumenDeNegocio;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioNegocios;
import mx.rutaluvianos.catalogo.domain.error.NegocioNoEncontrado;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeNegocio;
import mx.rutaluvianos.catalogo.domain.modelo.Negocio;

/**
 * Negocios sobre PostgreSQL con JPA. Todo exige una transacción abierta ({@code MANDATORY}) y cada una ve lo que su
 * transacción deja ver a la base (RLS): el negocio activo, la persona dueña, el admin, o solo los {@code ACTIVO}. Sin
 * relaciones entre las filas: un negocio con su sucursal son 2 consultas, y una lista de N negocios también 2.
 */
@Repository
public class RepositorioNegociosJpa implements RepositorioNegocios {

    private static final String CONTAR = """
            SELECT COUNT(n) FROM NegocioFila n WHERE n.id = :negocioId
            """;

    private static final String SUCURSAL_DE = """
            SELECT s FROM SucursalFila s WHERE s.negocioId = :negocioId
            """;

    private static final String SUCURSALES_DE = """
            SELECT s FROM SucursalFila s WHERE s.negocioId IN :negocioIds
            """;

    private static final String DEL_DUENO = """
            SELECT n FROM NegocioFila n WHERE n.usuarioDuenoId = :usuarioId ORDER BY n.creadoEn DESC, n.id
            """;

    private static final String TODOS = """
            SELECT n FROM NegocioFila n ORDER BY n.creadoEn DESC, n.id
            """;

    private static final String POR_ESTADO = """
            SELECT n FROM NegocioFila n WHERE n.estado = :estado ORDER BY n.creadoEn DESC, n.id
            """;

    /** Solo las columnas públicas: el teléfono y el dueño ni siquiera se leen. */
    private static final String FICHA = """
            SELECT n.id, n.nombreComercial, n.descripcion, n.logoUrl, n.categoriaPrincipalId, n.municipioId
            FROM NegocioFila n WHERE n.id = :negocioId AND n.estado = :activo
            """;

    private final MapeadorNegocio mapeador = new MapeadorNegocio();

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean existe(UUID negocioId) {
        Long cuantos = em.createQuery(CONTAR, Long.class)
                .setParameter("negocioId", negocioId)
                .getSingleResult();
        return cuantos > 0;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Negocio> buscar(UUID negocioId) {
        NegocioFila fila = em.find(NegocioFila.class, negocioId);
        if (fila == null) {
            return Optional.empty();
        }
        return Optional.of(mapeador.aDominio(fila, sucursalDe(negocioId)));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Negocio> buscarBloqueando(UUID negocioId) {
        NegocioFila fila = em.find(NegocioFila.class, negocioId, LockModeType.PESSIMISTIC_WRITE);
        if (fila == null) {
            return Optional.empty();
        }
        return Optional.of(mapeador.aDominio(fila, sucursalDe(negocioId)));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void guardarNuevo(Negocio negocio) {
        try {
            em.persist(mapeador.aFilaNueva(negocio));
            em.flush();
            if (negocio.sucursal() != null) {
                em.persist(mapeador.aFilaNueva(negocio.sucursal(), negocio.id(), negocio.actualizadoEn()));
                em.flush();
            }
        } catch (PersistenceException fallo) {
            throw TraductorDeFallosDeEscritura.traducirVersion(fallo);
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Negocio guardarCambios(Negocio negocio) {
        NegocioFila fila = em.find(NegocioFila.class, negocio.id());
        if (fila == null) {
            throw new NegocioNoEncontrado();
        }
        try {
            mapeador.copiarCambiable(negocio, fila);
            SucursalFila sucursal = sucursalDe(negocio.id());
            if (negocio.sucursal() != null) {
                if (sucursal == null) {
                    sucursal = mapeador.aFilaNueva(negocio.sucursal(), negocio.id(), negocio.actualizadoEn());
                    em.persist(sucursal);
                } else {
                    mapeador.copiarCambiable(negocio.sucursal(), sucursal, negocio.actualizadoEn());
                }
            }
            em.flush();
            return mapeador.aDominio(fila, sucursal);
        } catch (PersistenceException fallo) {
            throw TraductorDeFallosDeEscritura.traducirVersion(fallo);
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<ResumenDeNegocio> listarDelDueno(UUID usuarioId, int maximo) {
        return em.createQuery(DEL_DUENO, NegocioFila.class)
                .setParameter("usuarioId", usuarioId)
                .setMaxResults(maximo)
                .getResultList().stream().map(mapeador::aResumen).toList();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Negocio> listarParaAdmin(EstadoDeNegocio estado, int maximo) {
        var consulta = estado == null
                ? em.createQuery(TODOS, NegocioFila.class)
                : em.createQuery(POR_ESTADO, NegocioFila.class).setParameter("estado", estado.name());
        List<NegocioFila> filas = consulta.setMaxResults(maximo).getResultList();
        if (filas.isEmpty()) {
            return List.of();
        }
        Map<UUID, SucursalFila> sucursales = new HashMap<>();
        em.createQuery(SUCURSALES_DE, SucursalFila.class)
                .setParameter("negocioIds", filas.stream().map(NegocioFila::getId).toList())
                .getResultList().forEach(s -> sucursales.put(s.getNegocioId(), s));
        return filas.stream().map(f -> mapeador.aDominio(f, sucursales.get(f.getId()))).toList();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<FichaPublicaDeNegocio> buscarFichaPublica(UUID negocioId) {
        return em.createQuery(FICHA, Object[].class)
                .setParameter("negocioId", negocioId)
                .setParameter("activo", EstadoDeNegocio.ACTIVO.name())
                .getResultList().stream().findFirst()
                .map(f -> new FichaPublicaDeNegocio((UUID) f[0], (String) f[1], (String) f[2], (String) f[3], (UUID) f[4],
                        null, (UUID) f[5]));
    }

    private SucursalFila sucursalDe(UUID negocioId) {
        return em.createQuery(SUCURSAL_DE, SucursalFila.class)
                .setParameter("negocioId", negocioId)
                .getResultList().stream().findFirst().orElse(null);
    }
}
