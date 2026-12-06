package mx.rutaluvianos.identidad.application.dto;

/**
 * Lo que llega cuando la persona quiere entrar (docs/55 seccion 5, CU-04).
 *
 * <p>{@code contrasena} viaja en claro solo en memoria: se compara con el hash guardado y se
 * descarta. {@code dispositivo} es para reconocer la sesion ("Chrome en Android") y {@code ip} es
 * solo para seguridad (docs/39 seccion 4.1).</p>
 */
public record SolicitudInicio(String correo,
                              String contrasena,
                              boolean recordarme,
                              String dispositivo,
                              String ip) {

    /** La contrasena en claro nunca se imprime: los logs no llevan secretos (H-01, docs/55 §7). */
    @Override
    public String toString() {
        return "SolicitudInicio[correo=" + correo + ", recordarme=" + recordarme
                + ", dispositivo=" + dispositivo + ", ip=" + ip
                + ", contrasena=oculta]";
    }
}
