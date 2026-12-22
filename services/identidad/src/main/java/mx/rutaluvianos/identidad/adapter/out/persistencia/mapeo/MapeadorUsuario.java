package mx.rutaluvianos.identidad.adapter.out.persistencia.mapeo;

import mx.rutaluvianos.identidad.adapter.out.persistencia.entidad.UsuarioFila;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.instantanea.EstadoDelUsuario;
import mx.rutaluvianos.identidad.domain.valor.Dinero;
import mx.rutaluvianos.identidad.domain.estado.NivelConfianza;
import mx.rutaluvianos.identidad.domain.valor.NombrePersona;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Traduce entre la fila {@link UsuarioFila} y el agregado de dominio {@link Usuario}
 * (docs/56 seccion 4).
 *
 * <p><strong>Regla del mapeador:</strong> {@link #aDominio(UsuarioFila)} usa
 * {@link Usuario#reconstruir(EstadoDelUsuario)} y <strong>nunca</strong>
 * {@code registrar(...)} ni setters del dominio: registrar emitiria eventos y perderia la fecha
 * de baja, el bloqueo y la calificacion. {@link #aFila(Usuario)} lee con los accesores del
 * dominio y no decide nada.</p>
 *
 * <p><strong>Decision 153:</strong> todo {@link Instant} se trunca a microsegundos, al leer y al
 * escribir. {@code timestamptz} guarda microsegundos: si se dejaran los nanosegundos, la base los
 * redondearia por su cuenta y la ida y vuelta no seria predecible. Truncar aqui hace que el valor
 * guardado sea exactamente el que se lee.</p>
 *
 * <p>No es un bean de Spring: es una clase sin estado. El repositorio la usa tal cual.</p>
 *
 * <p><strong>Version (decisión 158):</strong> la columna {@code version} es de JPA y
 * <strong>no se mapea</strong>. {@link #aDominio(UsuarioFila)} la ignora —el agregado no sabe que
 * existe— y {@link #aFila(Usuario)} no la escribe: la pone el repositorio con
 * {@code VersionesOptimistas} antes del {@code merge}. Copiarla al dominio rompería la regla de
 * que el núcleo es Java puro y no conoce detalles de persistencia.</p>
 */
public class MapeadorUsuario {

    /** Marcador reservado que {@link Telefono#anonimizado()} guarda en las bajas (docs/39 seccion 3 bis). */
    private static final String TELEFONO_ANONIMO = Telefono.anonimizado().valor();

    /**
     * Forma heredada del marcador: antes el dominio guardaba solo los diez ceros (docs/39 seccion
     * 3 bis, decision 152). Hay filas viejas asi y leerlas no puede reventar.
     */
    private static final String TELEFONO_ANONIMO_HEREDADO = "0000000000";

    /** Fila de la base -> objeto de dominio, con todas sus invariantes. */
    public Usuario aDominio(UsuarioFila fila) {
        return Usuario.reconstruir(new EstadoDelUsuario(
                new UsuarioId(fila.getId()),
                new NombrePersona(fila.getNombre(), fila.getApellidos()),
                new Correo(fila.getCorreo()),
                telefonoDe(fila.getTelefono()),
                fila.getContrasenaHash(),
                micros(fila.getCorreoVerificadoEn()),
                micros(fila.getTelefonoVerificadoEn()),
                fila.getEstado(),
                nivelDe(fila.getNivelConfianza()),
                fila.getPedidosEntregados(),
                new Dinero(fila.getMontoCompradoTotal()),
                fila.getCalificacionInterna(),
                fila.getFechaNacimiento(),
                fila.isAceptaMarketing(),
                micros(fila.getCreadoEn()),
                micros(fila.getActualizadoEn()),
                micros(fila.getContrasenaActualizadaEn()),
                fila.getCorreoPendiente() == null ? null : new Correo(fila.getCorreoPendiente()),
                micros(fila.getCorreoPendienteVerificacionEn()),
                micros(fila.getBloqueadoEn()),
                fila.getBloqueoMotivo(),
                micros(fila.getSuspensionEn()),
                fila.getSuspensionMotivo(),
                micros(fila.getBajaEn()),
                fila.getBajaMotivo(),
                fila.isContrasenaTemporal(),
                micros(fila.getContrasenaTemporalVenceEn())));
    }

    /** Objeto de dominio -> fila nueva; no toca el agregado. */
    public UsuarioFila aFila(Usuario usuario) {
        UsuarioFila fila = new UsuarioFila();
        fila.setId(usuario.id().valor());
        fila.setCorreo(usuario.correo().valor());
        fila.setTelefono(usuario.telefono().valor());
        // NombrePersona los guarda separados: colapsarlos perderia el apellido (docs/56 seccion 3.1).
        fila.setNombre(usuario.nombre().nombre());
        fila.setApellidos(usuario.nombre().apellidos());
        fila.setContrasenaHash(usuario.contrasenaHash());
        fila.setCorreoVerificadoEn(micros(usuario.correoVerificadoEn().orElse(null)));
        fila.setTelefonoVerificadoEn(micros(usuario.telefonoVerificadoEn().orElse(null)));
        fila.setEstado(usuario.estado());
        // El enum viaja por su numero 0-3 (smallint), no por posicion de values().
        fila.setNivelConfianza((short) usuario.nivelConfianza().orden());
        fila.setPedidosEntregados(usuario.pedidosEntregados());
        fila.setMontoCompradoTotal(usuario.montoCompradoTotal().monto());
        fila.setCalificacionInterna(usuario.calificacionInterna().orElse(null));
        fila.setFechaNacimiento(usuario.fechaNacimiento().orElse(null));
        fila.setAceptaMarketing(usuario.aceptaMarketing());
        fila.setCreadoEn(micros(usuario.creadoEn()));
        fila.setActualizadoEn(micros(usuario.actualizadoEn()));
        fila.setContrasenaActualizadaEn(micros(usuario.contrasenaActualizadaEn().orElse(null)));
        fila.setCorreoPendiente(usuario.correoPendiente().map(Correo::valor).orElse(null));
        fila.setCorreoPendienteVerificacionEn(
                micros(usuario.correoPendienteVerificacionEn().orElse(null)));
        fila.setBloqueadoEn(micros(usuario.bloqueadoEn().orElse(null)));
        fila.setBloqueoMotivo(usuario.bloqueoMotivo().orElse(null));
        fila.setSuspensionEn(micros(usuario.suspensionEn().orElse(null)));
        fila.setSuspensionMotivo(usuario.suspensionMotivo().orElse(null));
        fila.setBajaEn(micros(usuario.bajaEn().orElse(null)));
        fila.setBajaMotivo(usuario.bajaMotivo().orElse(null));
        fila.setContrasenaTemporal(usuario.tieneContrasenaTemporal());
        fila.setContrasenaTemporalVenceEn(micros(usuario.contrasenaTemporalVenceEn().orElse(null)));
        return fila;
    }

    /**
     * Una baja anonimiza el telefono con el marcador reservado; el constructor normal de
     * {@link Telefono} lo rechaza a proposito, asi que la unica forma de reconstruirlo es
     * reconocerlo aqui.
     *
     * <p>Decision 152: se aceptan las <strong>dos</strong> formas del marcador, la actual
     * ({@link Telefono#anonimizado()}) y la heredada de diez ceros. Una fila vieja con la segunda
     * se lee sin lanzar {@code TelefonoInvalido}; cualquier otro valor es un telefono normal.</p>
     */
    private static Telefono telefonoDe(String valor) {
        if (TELEFONO_ANONIMO.equals(valor) || TELEFONO_ANONIMO_HEREDADO.equals(valor)) {
            return Telefono.anonimizado();
        }
        return Telefono.de(valor);
    }

    /**
     * Decision 153: trunca a microsegundos, que es la precision real de {@code timestamptz}.
     * Un valor nulo sigue siendo nulo (columnas opcionales).
     */
    private static Instant micros(Instant instante) {
        return instante == null ? null : instante.truncatedTo(ChronoUnit.MICROS);
    }

    /** Numero guardado en {@code nivel_confianza} -> enum. Lanza si la fila trae un valor imposible. */
    private static NivelConfianza nivelDe(short orden) {
        for (NivelConfianza nivel : NivelConfianza.values()) {
            if (nivel.orden() == orden) {
                return nivel;
            }
        }
        throw new IllegalArgumentException("Nivel de confianza desconocido en la fila: " + orden);
    }
}
