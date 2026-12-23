package mx.rutaluvianos.catalogo.domain.modelo;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.error.NombreDeCatalogoInvalido;
import mx.rutaluvianos.catalogo.domain.error.NombreDeProductoInvalido;
import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;
import mx.rutaluvianos.catalogo.domain.error.TransicionDeProductoInvalida;
import mx.rutaluvianos.catalogo.domain.estado.EstadoProducto;
import mx.rutaluvianos.catalogo.domain.valor.TextoDeCatalogo;

/**
 * Un producto de un negocio (docs/84 §3 y §4.2; docs/05 §4): lo que el cliente busca. <strong>El precio y el stock NO viven
 * aquí</strong>: viven en sus {@link Articulo}s. Siempre nace en {@code BORRADOR}, atado a UN negocio que no cambia.
 *
 * <p>Inmutable. Las reglas de la máquina de estados viven aquí y las vigila además el disparador de la base:
 * {@code BORRADOR → ACTIVO} (publicar), {@code ACTIVO/AGOTADO → PAUSADO} (pausar), {@code PAUSADO → ACTIVO/AGOTADO}
 * (reactivar). {@code AGOTADO} lo calcula {@link #conDisponibilidad}: el negocio nunca lo marca. Un producto no se borra.</p>
 *
 * @param version la que se leyó; la sube el almacenamiento al guardar un cambio
 */
public record Producto(UUID id, UUID negocioId, UUID categoriaId, String nombre, String descripcion, BigDecimal pesoKg,
        BigDecimal altoCm, BigDecimal anchoCm, BigDecimal largoCm, boolean esFragil, boolean requiereRefrigeracion,
        EstadoProducto estado, long version, Instant creadoEn, Instant actualizadoEn) {

    /** Largo máximo del nombre. */
    public static final int LARGO_MAXIMO_NOMBRE = 200;

    /** Largo máximo de la descripción. */
    public static final int LARGO_MAXIMO_DESCRIPCION = 2000;

    public Producto {
        Objects.requireNonNull(id, "El producto necesita identificador");
        Objects.requireNonNull(negocioId, "El producto necesita negocio");
        Objects.requireNonNull(nombre, "El producto necesita nombre");
        Objects.requireNonNull(estado, "El producto necesita estado");
        Objects.requireNonNull(creadoEn, "El producto necesita fecha de creacion");
        Objects.requireNonNull(actualizadoEn, "El producto necesita fecha de cambio");
    }

    /**
     * Un producto nuevo: siempre en {@code BORRADOR} (no sale en la búsqueda hasta publicarse) y puede estar incompleto:
     * peso, medidas y categoría se piden para publicar, no para guardar el borrador (docs/88 decisión 6).
     */
    public static Producto borrador(UUID id, UUID negocioId, UUID categoriaId, String nombre, String descripcion,
            BigDecimal pesoKg, BigDecimal altoCm, BigDecimal anchoCm, BigDecimal largoCm, boolean esFragil,
            boolean requiereRefrigeracion, Instant ahora) {
        return new Producto(id, negocioId, categoriaId, nombreValido(nombre), descripcionValida(descripcion),
                peso(pesoKg), medida(altoCm, "El alto"), medida(anchoCm, "El ancho"), medida(largoCm, "El largo"),
                esFragil, requiereRefrigeracion, EstadoProducto.BORRADOR, 0L, ahora, ahora);
    }

    /**
     * Cambia lo que se manda ({@code null} = sin cambio; una descripción en blanco la quita). No toca el estado ni el negocio.
     * Un producto ya publicado sigue completo: lo que no se puede quitar tampoco se puede dejar vacío.
     */
    public Producto editar(String nuevoNombre, String nuevaDescripcion, UUID nuevaCategoria, BigDecimal nuevoPeso,
            BigDecimal nuevoAlto, BigDecimal nuevoAncho, BigDecimal nuevoLargo, Boolean nuevoEsFragil,
            Boolean nuevoRequiereRefrigeracion, Instant ahora) {
        return new Producto(id, negocioId, nuevaCategoria == null ? categoriaId : nuevaCategoria,
                nuevoNombre == null ? nombre : nombreValido(nuevoNombre),
                nuevaDescripcion == null ? descripcion : descripcionValida(nuevaDescripcion),
                nuevoPeso == null ? pesoKg : peso(nuevoPeso),
                nuevoAlto == null ? altoCm : medida(nuevoAlto, "El alto"),
                nuevoAncho == null ? anchoCm : medida(nuevoAncho, "El ancho"),
                nuevoLargo == null ? largoCm : medida(nuevoLargo, "El largo"),
                nuevoEsFragil == null ? esFragil : nuevoEsFragil,
                nuevoRequiereRefrigeracion == null ? requiereRefrigeracion : nuevoRequiereRefrigeracion,
                estado, version, creadoEn, ahora);
    }

    /** Lo que le falta a la ficha para poder publicarse: peso, medidas y categoría (docs/84 R3). Vacío si está completa. */
    public List<String> faltantesDeLaFicha() {
        List<String> faltan = new ArrayList<>();
        if (pesoKg == null) {
            faltan.add("el peso");
        }
        if (altoCm == null || anchoCm == null || largoCm == null) {
            faltan.add("las medidas (alto, ancho y largo)");
        }
        if (categoriaId == null) {
            faltan.add("la categoría");
        }
        return faltan;
    }

    /** {@code BORRADOR → ACTIVO}. Las reglas de qué debe tener (ficha, atributos, artículo con stock) las comprueba la política. */
    public Producto publicar(Instant ahora) {
        if (estado != EstadoProducto.BORRADOR) {
            throw new TransicionDeProductoInvalida();
        }
        return aEstado(EstadoProducto.ACTIVO, ahora);
    }

    /** {@code ACTIVO} o {@code AGOTADO} → {@code PAUSADO}: el negocio lo oculta y conserva todo (nunca se borra). */
    public Producto pausar(Instant ahora) {
        // Las transiciones del estado son las únicas que deciden quién puede pausar (BORRADOR y PAUSADO no).
        return aEstado(EstadoProducto.PAUSADO, ahora);
    }

    /** {@code PAUSADO → ACTIVO}, o {@code AGOTADO} si ya no queda stock (lo decide el sistema, no el negocio). */
    public Producto reactivar(boolean hayStock, Instant ahora) {
        if (estado != EstadoProducto.PAUSADO) {
            throw new TransicionDeProductoInvalida();
        }
        return aEstado(hayStock ? EstadoProducto.ACTIVO : EstadoProducto.AGOTADO, ahora);
    }

    /**
     * El estado que le toca por el stock: un producto publicado ({@code ACTIVO} o {@code AGOTADO}) es {@code AGOTADO} si no queda
     * unidad en ningún artículo y {@code ACTIVO} si queda alguna. Un borrador o un pausado no cambia. Devuelve este mismo
     * producto si no hay nada que cambiar.
     */
    public Producto conDisponibilidad(boolean hayStock, Instant ahora) {
        if (!estado.esPublicado()) {
            return this;
        }
        EstadoProducto debeEstar = hayStock ? EstadoProducto.ACTIVO : EstadoProducto.AGOTADO;
        return debeEstar == estado ? this : aEstado(debeEstar, ahora);
    }

    private Producto aEstado(EstadoProducto nuevo, Instant ahora) {
        if (!estado.puedePasarA(nuevo)) {
            throw new TransicionDeProductoInvalida();
        }
        return new Producto(id, negocioId, categoriaId, nombre, descripcion, pesoKg, altoCm, anchoCm, largoCm, esFragil,
                requiereRefrigeracion, nuevo, version, creadoEn, ahora);
    }

    private static String nombreValido(String nombre) {
        try {
            return TextoDeCatalogo.corto(nombre, LARGO_MAXIMO_NOMBRE, "El nombre del producto");
        } catch (NombreDeCatalogoInvalido e) {
            throw new NombreDeProductoInvalido(e.getMessage());
        }
    }

    private static String descripcionValida(String descripcion) {
        try {
            return TextoDeCatalogo.descripcion(descripcion, LARGO_MAXIMO_DESCRIPCION, "La descripción");
        } catch (NombreDeCatalogoInvalido e) {
            throw new NombreDeProductoInvalido(e.getMessage());
        }
    }

    /** Peso en kg: mayor a 0, hasta 3 decimales y 5 enteros ({@code DECIMAL(8,3)}). */
    private static BigDecimal peso(BigDecimal crudo) {
        return medidaConEscala(crudo, 3, 5, "El peso");
    }

    /** Alto, ancho o largo en cm: mayor a 0, hasta 2 decimales y 6 enteros ({@code DECIMAL(8,2)}). */
    private static BigDecimal medida(BigDecimal crudo, String cual) {
        return medidaConEscala(crudo, 2, 6, cual);
    }

    private static BigDecimal medidaConEscala(BigDecimal crudo, int escalaMaxima, int enterosMaximos, String cual) {
        if (crudo == null) {
            return null;
        }
        if (crudo.scale() > escalaMaxima || (long) crudo.precision() - crudo.scale() > enterosMaximos) {
            throw new SolicitudDeCatalogoInvalida(
                    "%s debe tener hasta %d decimales y no pasar de %d dígitos enteros".formatted(cual, escalaMaxima, enterosMaximos));
        }
        if (crudo.signum() <= 0) {
            throw new SolicitudDeCatalogoInvalida("%s debe ser mayor a 0".formatted(cual));
        }
        return crudo.setScale(escalaMaxima);
    }
}
