package mx.rutaluvianos.identidad.application.dto;

import mx.rutaluvianos.identidad.application.soporte.Enmascarador;
import java.time.Instant;
import java.time.LocalDate;

import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.estado.NivelConfianza;
import mx.rutaluvianos.identidad.domain.valor.NombrePersona;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Perfil propio que devuelve {@code ConsultarPerfil} (docs/59 seccion 3.7).
 *
 * <p>Lleva el correo y el telefono <strong>completos</strong> porque es la cuenta de quien
 * pregunta; aun asi, si este objeto acaba en un log, se enmascaran (docs/50 seccion 14). Nunca
 * lleva la contrasena, su hash, el motivo de bloqueo ni la calificacion interna.</p>
 *
 * <p>{@code correoVerificado} y {@code telefonoVerificado} se derivan de las fechas del agregado,
 * no se guardan aparte. {@code puedeComprar} y {@code puedeVender} los calcula el dominio: el
 * controlador no decide permisos (docs/59 seccion 3.6 bis).</p>
 */
public record Perfil(UsuarioId id,
                     NombrePersona nombre,
                     Correo correo,
                     Telefono telefono,
                     EstadoUsuario estado,
                     NivelConfianza nivelConfianza,
                     boolean correoVerificado,
                     boolean telefonoVerificado,
                     LocalDate fechaNacimiento,
                     boolean aceptaMarketing,
                     Instant creadoEn,
                     boolean puedeComprar,
                     boolean puedeVender) {

    /** Datos personales enmascarados y nombre oculto: el log no es un expediente (docs/50 §14). */
    @Override
    public String toString() {
        return """
                Perfil[id=%s, nombre=oculto, correo=%s, telefono=%s, estado=%s, nivel=%s, \
                correoVerificado=%s, telefonoVerificado=%s, fechaNacimiento=%s, \
                aceptaMarketing=%s, creadoEn=%s, puedeComprar=%s, puedeVender=%s]\
                """.formatted(id, Enmascarador.correo(correo == null ? null : correo.valor()),
                Enmascarador.telefono(telefono == null ? null : telefono.valor()),
                estado, nivelConfianza, correoVerificado, telefonoVerificado, fechaNacimiento,
                aceptaMarketing, creadoEn, puedeComprar, puedeVender);
    }
}
