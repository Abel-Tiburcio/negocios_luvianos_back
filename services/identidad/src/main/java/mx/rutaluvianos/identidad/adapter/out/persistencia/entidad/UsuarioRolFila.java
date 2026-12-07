package mx.rutaluvianos.identidad.adapter.out.persistencia.entidad;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import mx.rutaluvianos.identidad.domain.estado.EstadoRol;

/**
 * Fila de {@code identidad.usuario_rol} (migración {@code V4__roles.sql}, docs/69 §4).
 *
 * <p><strong>No es el dominio.</strong> Es una clase aparte, en el adaptador de salida, con exactamente
 * las once piezas de la tabla y sin ninguna regla (decisión 97): quien decide si un rol se puede dar es
 * {@link mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol}. Aquí solo se guardan y se leen
 * valores.</p>
 *
 * <p>Decisiones de mapeo:</p>
 * <ul>
 *   <li>{@code rol} viaja como <strong>texto</strong> y en su forma de negocio ({@code dueno}), no como
 *       el nombre del enum: es la forma que exige el {@code CHECK} de la migración y la que está escrita
 *       en docs/43 §1. La traducción la hace {@code MapeadorUsuarioRol}.</li>
 *   <li>{@code estado} es un enum (decisión del proyecto: {@link EnumType#STRING}) para que reordenar
 *       el enum no corrompa filas. La base tiene el {@code CHECK} con los tres nombres.</li>
 *   <li>Todos los {@link Instant} son {@code timestamptz}: se truncan a microsegundos al leer y al
 *       escribir, que es la precisión real del tipo (decisión 153).</li>
 *   <li>{@code negocio_id} no tiene llave foránea: el negocio vive en otro servicio (docs/69 §1).</li>
 * </ul>
 */
@Entity
@Table(name = "usuario_rol", schema = "identidad")
public class UsuarioRolFila {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "usuario_id", nullable = false)
    private UUID usuarioId;

    /** {@code null} = ámbito que no es de negocio (plataforma o global). */
    @Column(name = "negocio_id")
    private UUID negocioId;

    /** Código del catálogo en minúsculas: {@code admin}, {@code dueno}, {@code transportista}. */
    @Column(name = "rol", nullable = false)
    private String rol;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false)
    private EstadoRol estado;

    @Column(name = "desde", nullable = false)
    private Instant desde;

    /** {@code null} = indefinido. */
    @Column(name = "hasta")
    private Instant hasta;

    @Column(name = "asignado_por")
    private UUID asignadoPor;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    /**
     * Bloqueo optimista (decisión 158), igual que en las demás tablas del servicio.
     *
     * <p>Aquí <strong>sí</strong> la conoce el agregado, a diferencia de {@code Usuario}: la entrega 7a
     * la declaró parte de la asignación porque dos administradores pueden revocar y reasignar el mismo
     * rol a la vez. El mapeador la copia en los dos sentidos; Hibernate la incrementa al escribir y
     * condiciona el {@code UPDATE} a la versión leída.</p>
     */
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    /** Constructor vacío que exige JPA; sin lógica. */
    public UsuarioRolFila() {
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public void setUsuarioId(UUID usuarioId) {
        this.usuarioId = usuarioId;
    }

    public UUID getNegocioId() {
        return negocioId;
    }

    public void setNegocioId(UUID negocioId) {
        this.negocioId = negocioId;
    }

    public String getRol() {
        return rol;
    }

    public void setRol(String rol) {
        this.rol = rol;
    }

    public EstadoRol getEstado() {
        return estado;
    }

    public void setEstado(EstadoRol estado) {
        this.estado = estado;
    }

    public Instant getDesde() {
        return desde;
    }

    public void setDesde(Instant desde) {
        this.desde = desde;
    }

    public Instant getHasta() {
        return hasta;
    }

    public void setHasta(Instant hasta) {
        this.hasta = hasta;
    }

    public UUID getAsignadoPor() {
        return asignadoPor;
    }

    public void setAsignadoPor(UUID asignadoPor) {
        this.asignadoPor = asignadoPor;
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

    public long getVersion() {
        return version;
    }

    public void setVersion(long version) {
        this.version = version;
    }
}
