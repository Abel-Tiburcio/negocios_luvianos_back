package mx.rutaluvianos.catalogo.domain.modelo;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.error.StockPorDebajoDeLoReservado;
import mx.rutaluvianos.catalogo.domain.valor.Cantidad;
import mx.rutaluvianos.catalogo.domain.valor.Dinero;
import mx.rutaluvianos.catalogo.domain.valor.SkuDeArticulo;
import mx.rutaluvianos.catalogo.domain.valor.TextoDeCatalogo;

/**
 * Lo que se vende: una presentación concreta de un producto (docs/05 §4 ter, docs/84 §3). <strong>Aquí viven el precio y el
 * stock.</strong> Inmutable: cada cambio devuelve otro artículo.
 *
 * <p>Reglas: precio mayor a 0 y con 2 decimales como mucho; costo nulo, 0 o más (y <strong>privado</strong>: ningún
 * {@code toString} lo imprime, para que no llegue a un registro); stock entero de 0 o más; lo reservado nunca pasa del stock y
 * este paso no lo toca ({@code stockReservado} nace en 0 y solo lo moverán las reservas del paso 7); SKU de hasta 64
 * caracteres. La moneda es siempre {@code MXN}.</p>
 *
 * @param version la que se leyó; la sube el almacenamiento al guardar un cambio
 */
public record Articulo(UUID id, UUID negocioId, UUID productoId, String sku, String nombre, Dinero precio, Dinero costo,
        String moneda, int stock, int stockReservado, String unidadVenta, long version, Instant creadoEn,
        Instant actualizadoEn) {

    public static final String MONEDA = "MXN";
    public static final int LARGO_MAXIMO_SKU = 64;
    public static final int LARGO_MAXIMO_NOMBRE = 200;
    public static final int LARGO_MAXIMO_UNIDAD = 30;

    public Articulo {
        Objects.requireNonNull(id, "El articulo necesita identificador");
        Objects.requireNonNull(negocioId, "El articulo necesita negocio");
        Objects.requireNonNull(productoId, "El articulo necesita producto");
        Objects.requireNonNull(sku, "El articulo necesita SKU");
        Objects.requireNonNull(nombre, "El articulo necesita nombre");
        Objects.requireNonNull(precio, "El articulo necesita precio");
        Objects.requireNonNull(moneda, "El articulo necesita moneda");
        Objects.requireNonNull(unidadVenta, "El articulo necesita unidad de venta");
        Objects.requireNonNull(creadoEn, "El articulo necesita fecha de creacion");
        Objects.requireNonNull(actualizadoEn, "El articulo necesita fecha de cambio");
        if (stock < 0 || stockReservado < 0 || stockReservado > stock) {
            throw new IllegalArgumentException("El stock no puede ser negativo ni menor que lo reservado");
        }
    }

    /** Un artículo nuevo: sin unidades reservadas. Valida todo lo que llega crudo (400 si algo no sirve). */
    public static Articulo nuevo(UUID id, UUID negocioId, UUID productoId, String sku, String nombre, BigDecimal precio,
            BigDecimal costo, BigDecimal stock, String unidadVenta, Instant ahora) {
        return new Articulo(id, negocioId, productoId,
                SkuDeArticulo.de(sku, LARGO_MAXIMO_SKU),
                TextoDeCatalogo.corto(nombre, LARGO_MAXIMO_NOMBRE, "El nombre del artículo"),
                Dinero.precio(precio), Dinero.costoONulo(costo), MONEDA,
                Cantidad.entera(stock, "el stock"), 0,
                TextoDeCatalogo.corto(unidadVenta, LARGO_MAXIMO_UNIDAD, "La unidad de venta"), 0L, ahora, ahora);
    }

    /**
     * Cambia lo que se manda ({@code null} = sin cambio): SKU, nombre, precio, costo y unidad de venta. El stock NO cambia aquí:
     * tiene su propia operación, con motivo y versión.
     */
    public Articulo editar(String nuevoSku, String nuevoNombre, BigDecimal nuevoPrecio, BigDecimal nuevoCosto,
            String nuevaUnidad, Instant ahora) {
        return new Articulo(id, negocioId, productoId,
                nuevoSku == null ? sku : SkuDeArticulo.de(nuevoSku, LARGO_MAXIMO_SKU),
                nuevoNombre == null ? nombre : TextoDeCatalogo.corto(nuevoNombre, LARGO_MAXIMO_NOMBRE, "El nombre del artículo"),
                nuevoPrecio == null ? precio : Dinero.precio(nuevoPrecio),
                nuevoCosto == null ? costo : Dinero.costoONulo(nuevoCosto), moneda, stock, stockReservado,
                nuevaUnidad == null ? unidadVenta : TextoDeCatalogo.corto(nuevaUnidad, LARGO_MAXIMO_UNIDAD, "La unidad de venta"),
                version, creadoEn, ahora);
    }

    /**
     * El mismo artículo con otro stock. Nunca negativo (400 al validar la cantidad) y nunca por debajo de lo reservado (409).
     */
    public Articulo conStock(BigDecimal nuevoStock, Instant ahora) {
        int nuevo = Cantidad.entera(nuevoStock, "el stock");
        if (nuevo < stockReservado) {
            throw new StockPorDebajoDeLoReservado();
        }
        return new Articulo(id, negocioId, productoId, sku, nombre, precio, costo, moneda, nuevo, stockReservado,
                unidadVenta, version, creadoEn, ahora);
    }

    /** La clave con la que se compara el SKU (NFKC y minúsculas): dos artículos del negocio no la comparten. */
    public String claveDeSku() {
        return SkuDeArticulo.clave(sku);
    }

    /** El costo es privado: ningún texto de este objeto lo lleva (ni a un registro ni a un mensaje de error). */
    @Override
    public String toString() {
        return "Articulo[id=%s, productoId=%s, sku=%s, stock=%d]".formatted(id, productoId, sku, stock);
    }
}
