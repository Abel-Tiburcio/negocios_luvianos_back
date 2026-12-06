package mx.rutaluvianos.identidad.application.dto;

import java.time.LocalDate;

/**
 * Lo que llega de la pantalla de registro (docs/54 seccion 3, CU-01).
 *
 * <p>Son textos sin validar a proposito: los objetos de valor del dominio son los que deciden
 * si el nombre, el correo, el telefono y la contrasena sirven.</p>
 */
public record SolicitudRegistro(String nombre,
                                String apellidos,
                                String correo,
                                String telefono,
                                String contrasena,
                                LocalDate fechaNacimiento,
                                boolean aceptaMarketing) {

    /** La contrasena en claro nunca se imprime: los logs no llevan secretos. */
    @Override
    public String toString() {
        return "SolicitudRegistro[correo=" + correo + ", telefono=" + telefono
                + ", contrasena=oculta]";
    }
}
