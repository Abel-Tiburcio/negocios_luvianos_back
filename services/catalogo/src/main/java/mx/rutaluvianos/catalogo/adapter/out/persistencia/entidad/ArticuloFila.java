package mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Fila de {@code catalogo.articulo} (migración V4). El costo se guarda pero ningún DTO de respuesta lo lleva. {@code stock_reservado}
 * es de solo lectura aquí: nunca se inserta ni se actualiza desde este paso.
 */
@Entity
@Table(name = "articulo", schema = "catalogo")
public class ArticuloFila {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "negocio_id", nullable = false, updatable = false)
    private UUID negocioId;

    @Column(name = "producto_id", nullable = false, updatable = false)
    private UUID productoId;

    @Column(name = "sku", nullable = false)
    private String sku;

    @Column(name = "sku_clave", nullable = false)
    private String skuClave;

    @Column(name = "nombre_articulo", nullable = false)
    private String nombreArticulo;

    @Column(name = "precio_lista", nullable = false, precision = 12, scale = 2)
    private BigDecimal precioLista;

    @Column(name = "costo", precision = 12, scale = 2)
    private BigDecimal costo;

    @Column(name = "moneda", nullable = false)
    private String moneda;

    @Column(name = "stock", nullable = false)
    private int stock;

    /** Lo reservado lo mueve el paso de pedidos (docs/84): este adaptador nunca lo escribe. */
    @Column(name = "stock_reservado", nullable = false, insertable = false, updatable = false)
    private int stockReservado;

    @Column(name = "unidad_venta", nullable = false)
    private String unidadVenta;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "creado_en", nullable = false, updatable = false)
    private Instant creadoEn;

    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    /** Constructor vacío que exige JPA; sin lógica. */
    public ArticuloFila() {
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getNegocioId() {
        return negocioId;
    }

    public void setNegocioId(UUID negocioId) {
        this.negocioId = negocioId;
    }

    public UUID getProductoId() {
        return productoId;
    }

    public void setProductoId(UUID productoId) {
        this.productoId = productoId;
    }

    public String getSkuClave() {
        return skuClave;
    }

    public void setSkuClave(String skuClave) {
        this.skuClave = skuClave;
    }

    public String getSku() {
        return sku;
    }

    public void setSku(String sku) {
        this.sku = sku;
    }

    public String getNombreArticulo() {
        return nombreArticulo;
    }

    public void setNombreArticulo(String nombreArticulo) {
        this.nombreArticulo = nombreArticulo;
    }

    public BigDecimal getPrecioLista() {
        return precioLista;
    }

    public void setPrecioLista(BigDecimal precioLista) {
        this.precioLista = precioLista;
    }

    public BigDecimal getCosto() {
        return costo;
    }

    public void setCosto(BigDecimal costo) {
        this.costo = costo;
    }

    public String getMoneda() {
        return moneda;
    }

    public void setMoneda(String moneda) {
        this.moneda = moneda;
    }

    public int getStock() {
        return stock;
    }

    public void setStock(int stock) {
        this.stock = stock;
    }

    public int getStockReservado() {
        return stockReservado;
    }

    public void setStockReservado(int stockReservado) {
        this.stockReservado = stockReservado;
    }

    public String getUnidadVenta() {
        return unidadVenta;
    }

    public void setUnidadVenta(String unidadVenta) {
        this.unidadVenta = unidadVenta;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }

    public Instant getCreadoEn() {
        return creadoEn;
    }

    public void setCreadoEn(Instant creadoEn) {
        this.creadoEn = creadoEn;
    }

    public Instant getActualizadoEn() {
        return actualizadoEn;
    }

    public void setActualizadoEn(Instant actualizadoEn) {
        this.actualizadoEn = actualizadoEn;
    }
}
