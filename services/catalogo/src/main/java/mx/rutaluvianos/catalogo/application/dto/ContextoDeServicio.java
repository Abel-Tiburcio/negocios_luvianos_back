package mx.rutaluvianos.catalogo.application.dto;

import java.util.Objects;

/**
 * Quién llama a una ruta interna: el servicio (el {@code sub} del token de servicio, ya validado) y desde dónde. {@code ip} y
 * {@code userAgent} pueden ser {@code null}; el evento de auditoría valida su forma.
 */
public record ContextoDeServicio(String servicio, String ip, String userAgent) {

    public ContextoDeServicio {
        Objects.requireNonNull(servicio, "El servicio que llama es obligatorio");
        if (servicio.isBlank()) {
            throw new IllegalArgumentException("El servicio que llama es obligatorio");
        }
    }
}
