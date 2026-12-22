package mx.rutaluvianos.identidad.application.dto;

import java.util.Objects;

/**
 * Quien corrio el comando y desde donde (docs/83 A9): el usuario del sistema operativo y el host.
 * No es una persona de la plataforma (todavia no hay ninguna): es el rastro de quien tuvo acceso al
 * servidor.
 *
 * @param usuarioDelSistema usuario del sistema operativo que lo corrio
 * @param host              nombre de la maquina
 * @param viaSudoDe         usuario real detras de {@code sudo}, o {@code null} si no hubo
 */
public record OrigenDelComando(String usuarioDelSistema, String host, String viaSudoDe) {

    private static final int LARGO_MAXIMO = 100;

    public OrigenDelComando {
        usuarioDelSistema = limpiar(usuarioDelSistema);
        host = limpiar(host);
        viaSudoDe = viaSudoDe == null || viaSudoDe.isBlank() ? null : limpiar(viaSudoDe);
    }

    /** Sin caracteres de control (no se cuelan saltos de linea a la auditoria) y con largo acotado. */
    private static String limpiar(String texto) {
        Objects.requireNonNull(texto, "El origen del comando no puede venir sin usuario ni host");
        String sinControl = texto.replaceAll("\\p{Cntrl}", "").trim();
        if (sinControl.isEmpty()) {
            return "desconocido";
        }
        return sinControl.length() <= LARGO_MAXIMO ? sinControl : sinControl.substring(0, LARGO_MAXIMO);
    }
}
