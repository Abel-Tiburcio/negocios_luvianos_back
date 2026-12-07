package mx.rutaluvianos.identidad.adapter.out.persistencia.repositorio;

import mx.rutaluvianos.identidad.adapter.out.persistencia.mapeo.MapeadorIntentoLogin;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import mx.rutaluvianos.identidad.application.port.salida.RepositorioIntentosLogin;

/**
 * Implementacion del puerto {@link RepositorioIntentosLogin} sobre PostgreSQL (docs/56
 * seccion 5c, tabla {@code intento_login} de docs/55 seccion 8).
 *
 * <p>Se consulta con SQL nativo porque hay que pelear con dos tipos propios de PostgreSQL:
 * {@code citext} (el correo no distingue mayusculas) y {@code inet} (la IP). Con JPQL habria que
 * comparar {@code varchar = citext}, que PostgreSQL resolveria como {@code text = text} y volveria
 * a distinguir mayusculas; el {@code CAST} explicito obliga a usar el operador de {@code citext},
 * igual que en {@link RepositorioUsuariosJpa}.</p>
 *
 * <p>La cuenta es <strong>por correo + IP</strong>. Si la IP viene nula o vacia se cuenta solo por
 * correo, como documenta el puerto: un origen desconocido no debe multiplicar ni esconder los
 * fallos. Ademas solo cuentan los fallos posteriores al ultimo exito de ese correo, para que una
 * entrada buena no arrastre los fallos viejos (docs/55 seccion 5, paso 6).</p>
 */
@Repository
public class RepositorioIntentosLoginJpa implements RepositorioIntentosLogin {

    private static final String CONTAR_FALLIDOS_SIN_IP = """
            SELECT count(*)
            FROM identidad.intento_login i
            WHERE i.correo = CAST(? AS citext)
              AND i.exito = false
              AND i.creado_en >= CAST(? AS timestamptz)
              AND i.creado_en >= COALESCE(
                    (SELECT max(j.creado_en)
                     FROM identidad.intento_login j
                     WHERE j.correo = CAST(? AS citext)
                       AND j.exito = true
                       AND j.creado_en >= CAST(? AS timestamptz)),
                    CAST(? AS timestamptz))
            """;

    private static final String CONTAR_FALLIDOS_CON_IP = """
            SELECT count(*)
            FROM identidad.intento_login i
            WHERE i.correo = CAST(? AS citext)
              AND i.exito = false
              AND i.creado_en >= CAST(? AS timestamptz)
              AND i.creado_en >= COALESCE(
                    (SELECT max(j.creado_en)
                     FROM identidad.intento_login j
                     WHERE j.correo = CAST(? AS citext)
                       AND j.exito = true
                       AND j.creado_en >= CAST(? AS timestamptz)),
                    CAST(? AS timestamptz))
              AND i.ip = CAST(? AS inet)
            """;

    private final MapeadorIntentoLogin mapeador = new MapeadorIntentoLogin();

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional
    public void registrar(String correo, String ip, boolean exito, Instant ahora) {
        em.persist(mapeador.aFila(correo, ip, exito, ahora));
        em.flush();
    }

    @Override
    @Transactional(readOnly = true)
    public int contarFallidos(String correo, String ip, Instant desde) {
        boolean sinIp = ip == null || ip.isBlank();
        String sql = sinIp ? CONTAR_FALLIDOS_SIN_IP : CONTAR_FALLIDOS_CON_IP;
        var consulta = em.createNativeQuery(sql)
                .setParameter(1, correo)
                .setParameter(2, instante(desde))
                .setParameter(3, correo)
                .setParameter(4, instante(desde))
                .setParameter(5, instante(desde));
        if (!sinIp) {
            consulta.setParameter(6, ip.trim());
        }
        Number fallidos = (Number) consulta.getSingleResult();
        return fallidos.intValue();
    }

    /** {@code OffsetDateTime} viaja como {@code timestamptz}; un {@code Instant} suelto no. */
    private static OffsetDateTime instante(Instant valor) {
        return OffsetDateTime.ofInstant(valor, ZoneOffset.UTC);
    }
}
