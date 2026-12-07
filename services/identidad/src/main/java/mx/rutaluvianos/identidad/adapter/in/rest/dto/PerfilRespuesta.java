package mx.rutaluvianos.identidad.adapter.in.rest.dto;

import java.time.Instant;
import java.time.LocalDate;

import mx.rutaluvianos.identidad.application.soporte.Enmascarador;

/**
 * Respuesta de {@code GET /v1/usuarios/yo} con 200 (docs/59 seccion 3.7).
 *
 * <p>Lleva el correo y el telefono <strong>completos</strong> porque es la propia cuenta. Nunca
 * lleva {@code contrasenaHash}, {@code bloqueoMotivo}, {@code calificacionInterna} ni datos de
 * otras cuentas.</p>
 *
 * <p>Aun siendo datos propios, si el DTO acaba en un log se enmascaran correo y telefono y se
 * oculta el nombre (docs/50 seccion 14).</p>
 */
public record PerfilRespuesta(String id,
                              String nombre,
                              String apellidos,
                              String correo,
                              String telefono,
                              String estado,
                              int nivelConfianza,
                              boolean correoVerificado,
                              boolean telefonoVerificado,
                              LocalDate fechaNacimiento,
                              boolean aceptaMarketing,
                              Instant creadoEn,
                              boolean puedeComprar,
                              boolean puedeVender) {

    /** Nombre oculto y datos personales enmascarados en el log (docs/50 §14). */
    @Override
    public String toString() {
        return """
                PerfilRespuesta[id=%s, nombre=oculto, correo=%s, telefono=%s, estado=%s, \
                nivelConfianza=%s, correoVerificado=%s, telefonoVerificado=%s, \
                fechaNacimiento=%s, aceptaMarketing=%s, creadoEn=%s, puedeComprar=%s, \
                puedeVender=%s]\
                """.formatted(id, Enmascarador.correo(correo), Enmascarador.telefono(telefono),
                estado, nivelConfianza, correoVerificado, telefonoVerificado, fechaNacimiento,
                aceptaMarketing, creadoEn, puedeComprar, puedeVender);
    }
}
