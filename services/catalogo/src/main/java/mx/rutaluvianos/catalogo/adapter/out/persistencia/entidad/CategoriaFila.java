package mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Fila de {@code catalogo.categoria} (migración V2). Global: sin {@code negocio_id}. Sin relaciones: el padre es solo
 * un {@code padre_id}, así no hay carga perezosa ni N+1. {@code version} es el control optimista: Hibernate la
 * comprueba y la sube en cada UPDATE.
 */
@Entity
@Table(name = "categoria", schema = "catalogo")
public class CategoriaFila {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "padre_id")
    private UUID padreId;

    @Column(name = "nombre", nullable = false)
    private String nombre;

    @Column(name = "nombre_normalizado", nullable = false)
    private String nombreNormalizado;

    @Column(name = "estado_apertura", nullable = false)
    private String estadoApertura;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "creado_en", nullable = false, updatable = false)
    private Instant creadoEn;

    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    /** Constructor vacío que exige JPA; sin lógica. */
    public CategoriaFila() {
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getPadreId() {
        return padreId;
    }

    public void setPadreId(UUID padreId) {
        this.padreId = padreId;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public String getNombreNormalizado() {
        return nombreNormalizado;
    }

    public void setNombreNormalizado(String nombreNormalizado) {
        this.nombreNormalizado = nombreNormalizado;
    }

    public String getEstadoApertura() {
        return estadoApertura;
    }

    public void setEstadoApertura(String estadoApertura) {
        this.estadoApertura = estadoApertura;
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
