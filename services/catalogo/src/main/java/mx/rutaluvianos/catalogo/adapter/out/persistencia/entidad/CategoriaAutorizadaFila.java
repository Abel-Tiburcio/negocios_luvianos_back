package mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Fila de {@code catalogo.negocio_categoria_autorizada} (V3). Solo se inserta y se lee: no hay UPDATE ni DELETE. */
@Entity
@Table(name = "negocio_categoria_autorizada", schema = "catalogo")
public class CategoriaAutorizadaFila {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "negocio_id", nullable = false, updatable = false)
    private UUID negocioId;

    @Column(name = "categoria_id", nullable = false, updatable = false)
    private UUID categoriaId;

    @Column(name = "evidencia_ref", nullable = false, updatable = false)
    private String evidenciaRef;

    @Column(name = "autorizado_por", nullable = false, updatable = false)
    private UUID autorizadoPor;

    @Column(name = "autorizado_en", nullable = false, updatable = false)
    private Instant autorizadoEn;

    /** Constructor vacío que exige JPA; sin lógica. */
    public CategoriaAutorizadaFila() {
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

    public UUID getCategoriaId() {
        return categoriaId;
    }

    public void setCategoriaId(UUID categoriaId) {
        this.categoriaId = categoriaId;
    }

    public String getEvidenciaRef() {
        return evidenciaRef;
    }

    public void setEvidenciaRef(String evidenciaRef) {
        this.evidenciaRef = evidenciaRef;
    }

    public UUID getAutorizadoPor() {
        return autorizadoPor;
    }

    public void setAutorizadoPor(UUID autorizadoPor) {
        this.autorizadoPor = autorizadoPor;
    }

    public Instant getAutorizadoEn() {
        return autorizadoEn;
    }

    public void setAutorizadoEn(Instant autorizadoEn) {
        this.autorizadoEn = autorizadoEn;
    }
}
