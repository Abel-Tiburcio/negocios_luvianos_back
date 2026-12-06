package mx.rutaluvianos.identidad.adapter.out.persistencia;

import mx.rutaluvianos.identidad.domain.Correo;
import mx.rutaluvianos.identidad.domain.DatosPersistidosUsuario;
import mx.rutaluvianos.identidad.domain.Dinero;
import mx.rutaluvianos.identidad.domain.NivelConfianza;
import mx.rutaluvianos.identidad.domain.NombrePersona;
import mx.rutaluvianos.identidad.domain.Telefono;
import mx.rutaluvianos.identidad.domain.Usuario;
import mx.rutaluvianos.identidad.domain.UsuarioId;

/**
 * Traduce entre la fila {@link UsuarioJpa} y el agregado de dominio {@link Usuario}
 * (docs/56 seccion 4).
 *
 * <p><strong>Regla del mapeador:</strong> {@link #aDominio(UsuarioJpa)} usa
 * {@link Usuario#reconstruir(DatosPersistidosUsuario)} y <strong>nunca</strong>
 * {@code registrar(...)} ni setters del dominio: registrar emitiria eventos y perderia la fecha
 * de baja, el bloqueo y la calificacion. {@link #aFila(Usuario)} lee con los accesores del
 * dominio y no decide nada.</p>
 *
 * <p>No es un bean de Spring: es una clase sin estado. El repositorio la usa tal cual.</p>
 */
public class MapeadorUsuario {

    /** Marcador reservado que {@link Telefono#anonimizado()} guarda en las bajas (docs/39 seccion 3 bis). */
    private static final String TELEFONO_ANONIMO = Telefono.anonimizado().valor();

    /** Fila de la base -> objeto de dominio, con todas sus invariantes. */
    public Usuario aDominio(UsuarioJpa fila) {
        return Usuario.reconstruir(new DatosPersistidosUsuario(
                new UsuarioId(fila.getId()),
                new NombrePersona(fila.getNombre(), fila.getApellidos()),
                new Correo(fila.getCorreo()),
                telefonoDe(fila.getTelefono()),
                fila.getContrasenaHash(),
                fila.getCorreoVerificadoEn(),
                fila.getTelefonoVerificadoEn(),
                fila.getEstado(),
                nivelDe(fila.getNivelConfianza()),
                fila.getPedidosEntregados(),
                new Dinero(fila.getMontoCompradoTotal()),
                fila.getCalificacionInterna(),
                fila.getFechaNacimiento(),
                fila.isAceptaMarketing(),
                fila.getCreadoEn(),
                fila.getActualizadoEn(),
                fila.getContrasenaActualizadaEn(),
                fila.getCorreoPendiente() == null ? null : new Correo(fila.getCorreoPendiente()),
                fila.getCorreoPendienteVerificacionEn(),
                fila.getBloqueadoEn(),
                fila.getBloqueoMotivo(),
                fila.getSuspensionEn(),
                fila.getSuspensionMotivo(),
                fila.getBajaEn(),
                fila.getBajaMotivo()));
    }

    /** Objeto de dominio -> fila nueva; no toca el agregado. */
    public UsuarioJpa aFila(Usuario usuario) {
        UsuarioJpa fila = new UsuarioJpa();
        fila.setId(usuario.id().valor());
        fila.setCorreo(usuario.correo().valor());
        fila.setTelefono(usuario.telefono().valor());
        // NombrePersona los guarda separados: colapsarlos perderia el apellido (docs/56 seccion 3.1).
        fila.setNombre(usuario.nombre().nombre());
        fila.setApellidos(usuario.nombre().apellidos());
        fila.setContrasenaHash(usuario.contrasenaHash());
        fila.setCorreoVerificadoEn(usuario.correoVerificadoEn().orElse(null));
        fila.setTelefonoVerificadoEn(usuario.telefonoVerificadoEn().orElse(null));
        fila.setEstado(usuario.estado());
        // El enum viaja por su numero 0-3 (smallint), no por posicion de values().
        fila.setNivelConfianza((short) usuario.nivelConfianza().orden());
        fila.setPedidosEntregados(usuario.pedidosEntregados());
        fila.setMontoCompradoTotal(usuario.montoCompradoTotal().monto());
        fila.setCalificacionInterna(usuario.calificacionInterna().orElse(null));
        fila.setFechaNacimiento(usuario.fechaNacimiento().orElse(null));
        fila.setAceptaMarketing(usuario.aceptaMarketing());
        fila.setCreadoEn(usuario.creadoEn());
        fila.setActualizadoEn(usuario.actualizadoEn());
        fila.setContrasenaActualizadaEn(usuario.contrasenaActualizadaEn().orElse(null));
        fila.setCorreoPendiente(usuario.correoPendiente().map(Correo::valor).orElse(null));
        fila.setCorreoPendienteVerificacionEn(usuario.correoPendienteVerificacionEn().orElse(null));
        fila.setBloqueadoEn(usuario.bloqueadoEn().orElse(null));
        fila.setBloqueoMotivo(usuario.bloqueoMotivo().orElse(null));
        fila.setSuspensionEn(usuario.suspensionEn().orElse(null));
        fila.setSuspensionMotivo(usuario.suspensionMotivo().orElse(null));
        fila.setBajaEn(usuario.bajaEn().orElse(null));
        fila.setBajaMotivo(usuario.bajaMotivo().orElse(null));
        return fila;
    }

    /**
     * Una baja anonimiza el telefono con el marcador reservado; el constructor normal de
     * {@link Telefono} lo rechaza a proposito, asi que la unica forma de reconstruirlo es
     * reconocerlo aqui.
     */
    private static Telefono telefonoDe(String valor) {
        return TELEFONO_ANONIMO.equals(valor) ? Telefono.anonimizado() : new Telefono(valor);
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
