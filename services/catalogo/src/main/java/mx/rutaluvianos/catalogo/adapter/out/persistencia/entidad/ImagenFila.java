package mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** Fila de {@code catalogo.imagen_producto} (migración V5). Solo orden y principal cambian; lo demás se escribe una vez. */
@Entity
@Table(name = "imagen_producto", schema = "catalogo")
public class ImagenFila {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "negocio_id", nullable = false, updatable = false)
    private UUID negocioId;

    @Column(name = "producto_id", nullable = false, updatable = false)
    private UUID productoId;

    @Column(name = "orden", nullable = false)
    private int orden;

    @Column(name = "principal", nullable = false)
    private boolean principal;

    @Column(name = "ruta_200", nullable = false, updatable = false)
    private String ruta200;

    @Column(name = "ruta_600", nullable = false, updatable = false)
    private String ruta600;

    @Column(name = "ruta_1200", nullable = false, updatable = false)
    private String ruta1200;

    @Column(name = "bytes_200", nullable = false, updatable = false)
    private int bytes200;

    @Column(name = "bytes_600", nullable = false, updatable = false)
    private int bytes600;

    @Column(name = "bytes_1200", nullable = false, updatable = false)
    private int bytes1200;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "creado_en", nullable = false, updatable = false)
    private Instant creadoEn;

    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    /** Constructor vacío que exige JPA; sin lógica. */
    public ImagenFila() {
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

    public int getOrden() {
        return orden;
    }

    public void setOrden(int orden) {
        this.orden = orden;
    }

    public boolean isPrincipal() {
        return principal;
    }

    public void setPrincipal(boolean principal) {
        this.principal = principal;
    }

    public String getRuta200() {
        return ruta200;
    }

    public void setRuta200(String ruta200) {
        this.ruta200 = ruta200;
    }

    public String getRuta600() {
        return ruta600;
    }

    public void setRuta600(String ruta600) {
        this.ruta600 = ruta600;
    }

    public String getRuta1200() {
        return ruta1200;
    }

    public void setRuta1200(String ruta1200) {
        this.ruta1200 = ruta1200;
    }

    public int getBytes200() {
        return bytes200;
    }

    public void setBytes200(int bytes200) {
        this.bytes200 = bytes200;
    }

    public int getBytes600() {
        return bytes600;
    }

    public void setBytes600(int bytes600) {
        this.bytes600 = bytes600;
    }

    public int getBytes1200() {
        return bytes1200;
    }

    public void setBytes1200(int bytes1200) {
        this.bytes1200 = bytes1200;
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
