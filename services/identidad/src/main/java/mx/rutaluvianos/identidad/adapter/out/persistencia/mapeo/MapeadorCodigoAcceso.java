package mx.rutaluvianos.identidad.adapter.out.persistencia.mapeo;

import mx.rutaluvianos.identidad.adapter.out.persistencia.entidad.CodigoAccesoFila;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import mx.rutaluvianos.identidad.domain.modelo.CodigoAcceso;
import mx.rutaluvianos.identidad.domain.valor.CodigoId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Traduce entre la fila {@link CodigoAccesoFila} y el agregado {@link CodigoAcceso}
 * (docs/56 seccion 4, tabla {@code codigo_acceso} de docs/39 seccion 4.2).
 *
 * <p>Al leer usa {@link CodigoAcceso#reconstruir}, nunca {@code generar(...)}: generar recalcularia
 * el vencimiento con el reloj del momento y perderia la fecha real de la fila. El hash se copia
 * tal cual; el codigo en claro no existe en esta capa.</p>
 *
 * <p>Todo {@link Instant} se trunca a microsegundos en los dos sentidos (decision 153).</p>
 *
 * <p>No hizo falta un {@code DatosPersistidosCodigo}: {@code reconstruir} recibe 8 parametros con
 * tipos distintos, sin dos {@code String} consecutivos que se puedan intercambiar por error.</p>
 *
 * <p><strong>Version (decision 158):</strong> la columna {@code version} es de JPA y no se mapea;
 * ni {@link #aDominio(CodigoAccesoFila)} ni {@link #aFila(CodigoAcceso)} la tocan.</p>
 */
public class MapeadorCodigoAcceso {

    /** Fila de la base -> objeto de dominio, con sus invariantes. */
    public CodigoAcceso aDominio(CodigoAccesoFila fila) {
        return CodigoAcceso.reconstruir(
                new CodigoId(fila.getId()),
                new UsuarioId(fila.getUsuarioId()),
                fila.getTipo(),
                fila.getHash(),
                micros(fila.getExpiraEn()),
                micros(fila.getUsadoEn()),
                fila.getIntentos(),
                micros(fila.getCreadoEn()));
    }

    /** Objeto de dominio -> fila nueva; no toca el agregado. */
    public CodigoAccesoFila aFila(CodigoAcceso codigo) {
        CodigoAccesoFila fila = new CodigoAccesoFila();
        fila.setId(codigo.id().valor());
        fila.setUsuarioId(codigo.usuarioId().valor());
        fila.setTipo(codigo.tipo());
        fila.setHash(codigo.hash());
        fila.setExpiraEn(micros(codigo.expiraEn()));
        fila.setUsadoEn(micros(codigo.usadoEn().orElse(null)));
        fila.setIntentos((short) codigo.intentos());
        fila.setCreadoEn(micros(codigo.creadoEn()));
        return fila;
    }

    /** Decision 153: microsegundos, la precision real de {@code timestamptz}. */
    private static Instant micros(Instant instante) {
        return instante == null ? null : instante.truncatedTo(ChronoUnit.MICROS);
    }
}
