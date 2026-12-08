package mx.rutaluvianos.identidad.adapter.out.persistencia.repositorio;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.identidad.adapter.out.persistencia.entidad.SesionFila;
import mx.rutaluvianos.identidad.application.port.salida.SesionesVivas;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Implementación del puerto {@link SesionesVivas} sobre PostgreSQL (docs/69 §9 bis, decisión 197).
 *
 * <p>Una sesión está viva si no tiene {@code revocada_en} y su {@code expira_en} todavía no pasó. El
 * borde de vencimiento es exclusivo —en el instante exacto ya no sirve—, igual que
 * {@code Sesion.estaVigente} y que las consultas de roles.</p>
 *
 * <p>Solo se devuelven identificadores: es lo que la lista negra necesita para recordar el
 * {@code sid}. El hash del refresco y la IP no salen del adaptador.</p>
 */
@Repository
public class RepositorioSesionesVivasJpa implements SesionesVivas {

    /**
     * {@code sid} de las sesiones vivas de la persona.
     *
     * <p>Se pide la entidad y se proyecta en Java, no un {@code SELECT s.id}: el puerto devuelve
     * {@link SesionId}, que es un objeto de valor, y el adaptador es el único que puede construirlo
     * a partir del {@code UUID} guardado.</p>
     */
    private static final String VIVAS_DE = """
            SELECT s FROM SesionFila s
            WHERE s.usuarioId = :usuarioId
              AND s.revocadaEn IS NULL
              AND s.expiraEn > :ahora
            ORDER BY s.creadoEn ASC
            """;

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional(readOnly = true)
    public List<SesionId> vivasDe(UsuarioId usuarioId, Instant ahora) {
        if (usuarioId == null || ahora == null) {
            return List.of();
        }
        return em.createQuery(VIVAS_DE, SesionFila.class)
                .setParameter("usuarioId", usuarioId.valor())
                .setParameter("ahora", micros(ahora))
                .getResultStream()
                .map(fila -> new SesionId(fila.getId()))
                .toList();
    }

    /** Misma precisión que el mapeador (decisión 153): la fecha que se compara es la que se escribió. */
    private static Instant micros(Instant instante) {
        return instante == null ? null : instante.truncatedTo(ChronoUnit.MICROS);
    }
}
