package mx.rutaluvianos.identidad.application.dto;

import mx.rutaluvianos.identidad.application.soporte.Enmascarador;
import java.time.LocalDate;

/**
 * Lo que llega de la pantalla de registro (docs/54 seccion 3, CU-01).
 *
 * <p>Son textos sin validar a proposito: los objetos de valor del dominio son los que deciden
 * si el nombre, el correo, el telefono y la contrasena sirven.</p>
 *
 * <p>En un log no se imprime ni el nombre ni la contrasena, y el correo y el telefono van
 * enmascarados (docs/50 seccion 14).</p>
 */
public record SolicitudRegistro(String nombre,
                                String apellidos,
                                String correo,
                                String telefono,
                                String contrasena,
                                LocalDate fechaNacimiento,
                                boolean aceptaMarketing) {

    /** Sin nombre, sin contrasena y con los datos personales enmascarados (docs/50 §14). */
    @Override
    public String toString() {
        return "SolicitudRegistro[correo=%s, telefono=%s, contrasena=%s]"
                .formatted(Enmascarador.correo(correo), Enmascarador.telefono(telefono), "oculta");
    }
}
