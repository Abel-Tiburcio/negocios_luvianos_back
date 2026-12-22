package mx.rutaluvianos.identidad.domain.valor;

/**
 * Con que permiso se hizo la operacion: {@code permiso_usado{tipo,ref}} de docs/39 seccion 4.10.
 *
 * <p>{@code tipo} dice de que clase de permiso se trata y {@code ref} cual en concreto. Los dos son
 * obligatorios: un permiso a medias no se puede interpretar despues.</p>
 */
public record PermisoUsado(String tipo, String ref) {

    public PermisoUsado {
        tipo = limpiar(tipo, "El tipo del permiso es obligatorio");
        ref = limpiar(ref, "La referencia del permiso es obligatoria");
    }

    private static String limpiar(String texto, String mensaje) {
        if (texto == null || texto.isBlank()) {
            throw new IllegalArgumentException(mensaje);
        }
        return texto.trim();
    }
}
