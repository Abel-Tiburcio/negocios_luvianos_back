package mx.rutaluvianos.identidad.adapter.out.persistencia.mapeo;

import mx.rutaluvianos.identidad.adapter.out.persistencia.entidad.SesionFila;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import mx.rutaluvianos.identidad.domain.estado.ViaDelSegundoPaso;
import mx.rutaluvianos.identidad.domain.modelo.Sesion;
import mx.rutaluvianos.identidad.domain.valor.FamiliaDeSesiones;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Traduce entre la fila {@link SesionFila} y el agregado {@link Sesion}
 * (docs/56 seccion 4, tabla {@code sesion} de docs/39 seccion 4.1).
 *
 * <p>Al leer usa {@link Sesion#reconstruir}, nunca {@code abrir(...)}: abrir recalcularia el
 * vencimiento con el reloj del momento y perderia la fecha real de la fila. Al escribir solo copia
 * valores; no decide nada.</p>
 *
 * <p>Todo {@link Instant} se trunca a microsegundos en los dos sentidos (decision 153), para que
 * la ida y vuelta sea exactamente igual y no dependa del redondeo de {@code timestamptz}.</p>
 *
 * <p>No hizo falta un {@code DatosPersistidosSesion}: aunque son diez parametros, los tipos son
 * distintos (ids, familia, hash, dispositivo, IP y tres fechas), sin dos {@code String} seguidos que
 * se puedan confundir. El patron de la decision 142 se reserva para los casos de 20+ parametros.</p>
 *
 * <p><strong>Version (decision 158):</strong> la columna {@code version} es de JPA y no se mapea;
 * ni {@link #aDominio(SesionFila)} ni {@link #aFila(Sesion)} la tocan.</p>
 */
public class MapeadorSesion {

    /** Fila de la base -> objeto de dominio, con sus invariantes. */
    public Sesion aDominio(SesionFila fila) {
        return Sesion.reconstruir(
                new SesionId(fila.getId()),
                new UsuarioId(fila.getUsuarioId()),
                fila.getTokenHash(),
                fila.getDispositivo(),
                fila.getIp(),
                new FamiliaDeSesiones(fila.getFamilia()),
                micros(fila.getCreadoEn()),
                micros(fila.getExpiraEn()),
                micros(fila.getRevocadaEn()),
                fila.getReemplazadaPor() == null
                        ? null
                        : new SesionId(fila.getReemplazadaPor()),
                fila.getSegundoPasoVia() == null
                        ? null
                        : ViaDelSegundoPaso.valueOf(fila.getSegundoPasoVia()));
    }

    /** Objeto de dominio -> fila nueva; no toca el agregado. */
    public SesionFila aFila(Sesion sesion) {
        SesionFila fila = new SesionFila();
        fila.setId(sesion.id().valor());
        fila.setUsuarioId(sesion.usuarioId().valor());
        fila.setTokenHash(sesion.tokenHash());
        fila.setFamilia(sesion.familia().valor());
        fila.setReemplazadaPor(sesion.reemplazadaPor()
                .map(SesionId::valor)
                .orElse(null));
        fila.setDispositivo(sesion.dispositivo());
        // El dominio normaliza una IP ausente a ""; la columna es inet y no acepta "": se guarda NULL.
        fila.setIp(textoOpcional(sesion.ip()));
        fila.setCreadoEn(micros(sesion.creadoEn()));
        fila.setExpiraEn(micros(sesion.expiraEn()));
        fila.setRevocadaEn(micros(sesion.revocadaEn().orElse(null)));
        fila.setSegundoPasoVia(sesion.segundoPaso().map(Enum::name).orElse(null));
        return fila;
    }

    /** Decision 153: microsegundos, la precision real de {@code timestamptz}. */
    private static Instant micros(Instant instante) {
        return instante == null ? null : instante.truncatedTo(ChronoUnit.MICROS);
    }

    /** {@code inet} no admite cadena vacia: una IP ausente se guarda como NULL. */
    private static String textoOpcional(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }
}
