package mx.rutaluvianos.catalogo.domain.modelo;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.error.NombreDeProductoInvalido;
import mx.rutaluvianos.catalogo.domain.estado.EstadoProducto;

/**
 * Un producto de un negocio (docs/84 §3). En este paso solo existe en {@code BORRADOR}: el peso, las
 * medidas, la categoría y los artículos (precio y stock) llegan con los pasos 2 y 4.
 *
 * <p>Inmutable: un {@code record} sin setters que valida en el constructor. Siempre nace atado a UN
 * negocio y ese negocio no se cambia.</p>
 */
public record Producto(UUID id, UUID negocioId, String nombre, String descripcion,
        EstadoProducto estado, Instant creadoEn) {

    /** Largo máximo del nombre. */
    public static final int LARGO_MAXIMO_NOMBRE = 200;

    /** Largo máximo de la descripción. */
    public static final int LARGO_MAXIMO_DESCRIPCION = 2000;

    public Producto {
        Objects.requireNonNull(id, "El producto necesita identificador");
        Objects.requireNonNull(negocioId, "El producto necesita negocio");
        Objects.requireNonNull(estado, "El producto necesita estado");
        Objects.requireNonNull(creadoEn, "El producto necesita fecha de creacion");
        nombre = nombreValido(nombre);
        descripcion = descripcionValida(descripcion);
    }

    /** Un producto nuevo: siempre en {@code BORRADOR} (no sale en la búsqueda hasta publicarse). */
    public static Producto borrador(UUID id, UUID negocioId, String nombre, String descripcion, Instant ahora) {
        return new Producto(id, negocioId, nombre, descripcion, EstadoProducto.BORRADOR, ahora);
    }

    private static String nombreValido(String nombre) {
        if (nombre == null || nombre.isBlank()) {
            throw new NombreDeProductoInvalido("El producto necesita un nombre");
        }
        // Se revisa el texto TAL COMO LLEGÓ: trim() también se come los caracteres de control de las puntas.
        if (tieneCaracteresProhibidos(nombre, false)) {
            throw new NombreDeProductoInvalido("El nombre del producto trae caracteres que no se permiten");
        }
        String limpio = nombre.trim();
        if (limpio.length() > LARGO_MAXIMO_NOMBRE) {
            throw new NombreDeProductoInvalido(
                    "El nombre del producto no puede pasar de %d caracteres".formatted(LARGO_MAXIMO_NOMBRE));
        }
        return limpio;
    }

    private static String descripcionValida(String descripcion) {
        if (descripcion == null || descripcion.isBlank()) {
            return null;
        }
        if (tieneCaracteresProhibidos(descripcion, true)) {
            throw new NombreDeProductoInvalido("La descripcion trae caracteres que no se permiten");
        }
        String limpia = descripcion.trim();
        if (limpia.length() > LARGO_MAXIMO_DESCRIPCION) {
            throw new NombreDeProductoInvalido(
                    "La descripcion no puede pasar de %d caracteres".formatted(LARGO_MAXIMO_DESCRIPCION));
        }
        return limpia;
    }

    /**
     * Texto que no se guarda: caracteres de control (incluido el NUL, que la base no admite y rompería la
     * escritura) y sustitutos UTF-16 sueltos (no son texto válido). En la descripción se permiten el salto de
     * línea, el retorno y el tabulador, porque es un texto de varias líneas.
     */
    private static boolean tieneCaracteresProhibidos(String texto, boolean permiteSaltos) {
        for (int i = 0; i < texto.length(); i++) {
            char c = texto.charAt(i);
            if (Character.isHighSurrogate(c) && i + 1 < texto.length() && Character.isLowSurrogate(texto.charAt(i + 1))) {
                i++;
                continue;
            }
            if (Character.isSurrogate(c)) {
                return true;
            }
            if (Character.isISOControl(c) && !(permiteSaltos && (c == '\n' || c == '\r' || c == '\t'))) {
                return true;
            }
        }
        return false;
    }
}
