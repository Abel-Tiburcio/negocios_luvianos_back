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
 * Fila de {@code catalogo.valor_atributo} (migración V4): el valor de un atributo en un producto O en un artículo (uno solo).
 */
@Entity
@Table(name = "valor_atributo", schema = "catalogo")
public class ValorAtributoFila {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "negocio_id", nullable = false, updatable = false)
    private UUID negocioId;

    @Column(name = "producto_id", updatable = false)
    private UUID productoId;

    @Column(name = "articulo_id", updatable = false)
    private UUID articuloId;

    @Column(name = "atributo_id", nullable = false, updatable = false)
    private UUID atributoId;

    @Column(name = "valor", nullable = false)
    private String valor;

    @Column(name = "creado_en", nullable = false, updatable = false)
    private Instant creadoEn;

    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    /** Constructor vacío que exige JPA; sin lógica. */
    public ValorAtributoFila() {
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

    public UUID getArticuloId() {
        return articuloId;
    }

    public void setArticuloId(UUID articuloId) {
        this.articuloId = articuloId;
    }

    public UUID getAtributoId() {
        return atributoId;
    }

    public void setAtributoId(UUID atributoId) {
        this.atributoId = atributoId;
    }

    public String getValor() {
        return valor;
    }

    public void setValor(String valor) {
        this.valor = valor;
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
