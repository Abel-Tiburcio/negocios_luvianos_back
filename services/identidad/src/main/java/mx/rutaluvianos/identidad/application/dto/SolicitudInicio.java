package mx.rutaluvianos.identidad.application.dto;

import mx.rutaluvianos.identidad.application.soporte.Enmascarador;

/**
 * Lo que llega cuando la persona quiere entrar (docs/55 seccion 5, CU-04).
 *
 * <p>{@code contrasena} viaja en claro solo en memoria: se compara con el hash guardado y se
 * descarta. {@code dispositivo} es para reconocer la sesion ("Chrome en Android") y {@code ip} es
 * solo para seguridad (docs/39 seccion 4.1).</p>
 *
 * <p>En un log no se imprime ni la contrasena ni el dato personal completo: el correo y la IP van
 * enmascarados (docs/50 seccion 14).</p>
 */
public record SolicitudInicio(String correo,
                              String contrasena,
                              boolean recordarme,
                              String dispositivo,
                              String ip) {

    /** La contrasena en claro nunca se imprime; correo e IP van enmascarados (H-01, docs/50 §14). */
    @Override
    public String toString() {
        return "SolicitudInicio[correo=%s, recordarme=%s, dispositivo=%s, ip=%s, contrasena=%s]"
                .formatted(Enmascarador.correo(correo), recordarme, dispositivo,
                        Enmascarador.ip(ip), "oculta");
    }
}
