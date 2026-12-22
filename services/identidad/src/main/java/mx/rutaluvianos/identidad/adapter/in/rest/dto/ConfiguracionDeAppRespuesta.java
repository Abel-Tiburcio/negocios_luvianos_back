package mx.rutaluvianos.identidad.adapter.in.rest.dto;

import java.util.List;

/**
 * Respuesta de {@code POST /v1/sesiones/segundo-paso/app} (docs/83 S5): el secreto y los códigos de
 * recuperación en claro <strong>una sola vez</strong>. No hay ninguna ruta que los vuelva a mostrar.
 * {@link #toString()} no imprime nada de eso.
 */
public record ConfiguracionDeAppRespuesta(String secreto, String enlace,
                                          List<String> codigosDeRecuperacion) {

    @Override
    public String toString() {
        return "ConfiguracionDeAppRespuesta[secreto y códigos ocultos]";
    }
}
