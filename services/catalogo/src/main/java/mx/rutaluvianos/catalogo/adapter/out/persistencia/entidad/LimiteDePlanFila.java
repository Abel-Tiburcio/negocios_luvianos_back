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
 * Fila de {@code catalogo.limite_de_plan_negocio} (migración V4): los límites del plan que cargó el administrador. Un valor nulo es
 * «sin límite».
 */
@Entity
@Table(name = "limite_de_plan_negocio", schema = "catalogo")
public class LimiteDePlanFila {

    @Id
    @Column(name = "negocio_id", nullable = false, updatable = false)
    private UUID negocioId;

    @Column(name = "max_productos")
    private Integer maxProductos;

    @Column(name = "max_unidades")
    private Integer maxUnidades;

    @Column(name = "max_fotos")
    private Integer maxFotos;

    @Column(name = "max_zonas")
    private Integer maxZonas;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "creado_en", nullable = false, updatable = false)
    private Instant creadoEn;

    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    /** Constructor vacío que exige JPA; sin lógica. */
    public LimiteDePlanFila() {
    }

    public UUID getNegocioId() {
        return negocioId;
    }

    public void setNegocioId(UUID negocioId) {
        this.negocioId = negocioId;
    }

    public Integer getMaxProductos() {
        return maxProductos;
    }

    public void setMaxProductos(Integer maxProductos) {
        this.maxProductos = maxProductos;
    }

    public Integer getMaxUnidades() {
        return maxUnidades;
    }

    public void setMaxUnidades(Integer maxUnidades) {
        this.maxUnidades = maxUnidades;
    }

    public Integer getMaxFotos() {
        return maxFotos;
    }

    public void setMaxFotos(Integer maxFotos) {
        this.maxFotos = maxFotos;
    }

    public Integer getMaxZonas() {
        return maxZonas;
    }

    public void setMaxZonas(Integer maxZonas) {
        this.maxZonas = maxZonas;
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
