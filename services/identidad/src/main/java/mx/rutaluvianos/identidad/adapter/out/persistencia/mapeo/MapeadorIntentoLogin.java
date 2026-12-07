package mx.rutaluvianos.identidad.adapter.out.persistencia.mapeo;

import mx.rutaluvianos.identidad.adapter.out.persistencia.entidad.IntentoLoginFila;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Arma la fila {@link IntentoLoginFila} a partir de lo que reporta el caso de uso
 * (docs/55 secciones 5 y 8).
 *
 * <p>No hay traduccion inversa porque {@code intento_login} no tiene agregado de dominio: el
 * puerto solo registra hechos y los cuenta. Por eso este mapeador es de una sola direccion.</p>
 *
 * <p>Una IP nula o vacia se guarda como {@code NULL}: la columna es {@code inet} y no admite
 * cadena vacia. Para {@code contarFallidos} eso significa "sin origen conocido", que es
 * justamente lo que documenta el puerto.</p>
 */
public class MapeadorIntentoLogin {

    /** Datos de un intento -> fila nueva. */
    public IntentoLoginFila aFila(String correo, String ip, boolean exito, Instant ahora) {
        IntentoLoginFila fila = new IntentoLoginFila();
        fila.setId(UUID.randomUUID());
        fila.setCorreo(correo);
        fila.setIp(textoOpcional(ip));
        fila.setExito(exito);
        // Decision 153: la misma precision que las otras tablas timestamptz.
        fila.setCreadoEn(ahora == null ? null : ahora.truncatedTo(ChronoUnit.MICROS));
        return fila;
    }

    /** {@code inet} no admite cadena vacia: una IP ausente se guarda como NULL. */
    private static String textoOpcional(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }
}
