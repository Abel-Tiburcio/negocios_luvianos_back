package mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Fila de {@code catalogo.negocio} (migraciones V1 y V3). Sin relaciones: la sucursal se lee aparte por {@code negocio_id}
 * (así no hay carga perezosa ni N+1). {@code version} es el control optimista: Hibernate la comprueba y la sube en cada
 * UPDATE (dos admins a la vez: el segundo recibe 409). El estado NO se calcula aquí: lo decide el dominio y la base lo
 * vigila con su disparador.
 */
@Entity
@Table(name = "negocio", schema = "catalogo")
public class NegocioFila {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "usuario_dueno_id", nullable = false, updatable = false)
    private UUID usuarioDuenoId;

    @Column(name = "nombre_comercial", nullable = false)
    private String nombreComercial;

    @Column(name = "descripcion")
    private String descripcion;

    @Column(name = "logo_url")
    private String logoUrl;

    @Column(name = "telefono")
    private String telefono;

    @Column(name = "categoria_principal_id")
    private UUID categoriaPrincipalId;

    @Column(name = "municipio_id")
    private UUID municipioId;

    @Column(name = "estado", nullable = false)
    private String estado;

    @Column(name = "motivo_rechazo")
    private String motivoRechazo;

    @Column(name = "motivo_suspension")
    private String motivoSuspension;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "creado_en", nullable = false, updatable = false)
    private Instant creadoEn;

    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    /** Constructor vacío que exige JPA; sin lógica. */
    public NegocioFila() {
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getUsuarioDuenoId() {
        return usuarioDuenoId;
    }

    public void setUsuarioDuenoId(UUID usuarioDuenoId) {
        this.usuarioDuenoId = usuarioDuenoId;
    }

    public String getNombreComercial() {
        return nombreComercial;
    }

    public void setNombreComercial(String nombreComercial) {
        this.nombreComercial = nombreComercial;
    }

    public String getDescripcion() {
        return descripcion;
    }

    public void setDescripcion(String descripcion) {
        this.descripcion = descripcion;
    }

    public String getLogoUrl() {
        return logoUrl;
    }

    public void setLogoUrl(String logoUrl) {
        this.logoUrl = logoUrl;
    }

    public String getTelefono() {
        return telefono;
    }

    public void setTelefono(String telefono) {
        this.telefono = telefono;
    }

    public UUID getCategoriaPrincipalId() {
        return categoriaPrincipalId;
    }

    public void setCategoriaPrincipalId(UUID categoriaPrincipalId) {
        this.categoriaPrincipalId = categoriaPrincipalId;
    }

    public UUID getMunicipioId() {
        return municipioId;
    }

    public void setMunicipioId(UUID municipioId) {
        this.municipioId = municipioId;
    }

    public String getEstado() {
        return estado;
    }

    public void setEstado(String estado) {
        this.estado = estado;
    }

    public String getMotivoRechazo() {
        return motivoRechazo;
    }

    public void setMotivoRechazo(String motivoRechazo) {
        this.motivoRechazo = motivoRechazo;
    }

    public String getMotivoSuspension() {
        return motivoSuspension;
    }

    public void setMotivoSuspension(String motivoSuspension) {
        this.motivoSuspension = motivoSuspension;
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
