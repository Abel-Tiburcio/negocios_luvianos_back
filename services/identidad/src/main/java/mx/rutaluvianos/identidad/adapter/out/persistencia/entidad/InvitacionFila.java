package mx.rutaluvianos.identidad.adapter.out.persistencia.entidad;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import mx.rutaluvianos.identidad.domain.estado.EstadoInvitacion;

/**
 * Fila de {@code identidad.invitacion} (migración {@code V8}). Solo datos, ninguna regla (decisión 97).
 *
 * <p>{@code token_hash} es la <strong>huella</strong> SHA-256 del enlace; el valor del enlace no existe
 * en la base. {@code rol} viaja como el código del catálogo ({@code empleado}), igual que
 * {@code usuario_rol}; {@code estado} es un enum {@code STRING}. Sin {@code @Version}: los dos cambios de
 * estado son escrituras condicionadas, no «leer y guardar».</p>
 */
@Entity
@Table(name = "invitacion", schema = "identidad")
public class InvitacionFila {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "correo", nullable = false)
    private String correo;

    @Column(name = "rol", nullable = false)
    private String rol;

    /** {@code null} = rol de plataforma. */
    @Column(name = "negocio_id")
    private UUID negocioId;

    @Column(name = "invitado_por", nullable = false)
    private UUID invitadoPor;

    @Column(name = "token_hash", nullable = false)
    private String tokenHash;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    @Column(name = "vence_en", nullable = false)
    private Instant venceEn;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false)
    private EstadoInvitacion estado;

    @Column(name = "aceptada_en")
    private Instant aceptadaEn;

    @Column(name = "usuario_id")
    private UUID usuarioId;

    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    public InvitacionFila() {
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getCorreo() {
        return correo;
    }

    public void setCorreo(String correo) {
        this.correo = correo;
    }

    public String getRol() {
        return rol;
    }

    public void setRol(String rol) {
        this.rol = rol;
    }

    public UUID getNegocioId() {
        return negocioId;
    }

    public void setNegocioId(UUID negocioId) {
        this.negocioId = negocioId;
    }

    public UUID getInvitadoPor() {
        return invitadoPor;
    }

    public void setInvitadoPor(UUID invitadoPor) {
        this.invitadoPor = invitadoPor;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public void setTokenHash(String tokenHash) {
        this.tokenHash = tokenHash;
    }

    public Instant getCreadoEn() {
        return creadoEn;
    }

    public void setCreadoEn(Instant creadoEn) {
        this.creadoEn = creadoEn;
    }

    public Instant getVenceEn() {
        return venceEn;
    }

    public void setVenceEn(Instant venceEn) {
        this.venceEn = venceEn;
    }

    public EstadoInvitacion getEstado() {
        return estado;
    }

    public void setEstado(EstadoInvitacion estado) {
        this.estado = estado;
    }

    public Instant getAceptadaEn() {
        return aceptadaEn;
    }

    public void setAceptadaEn(Instant aceptadaEn) {
        this.aceptadaEn = aceptadaEn;
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public void setUsuarioId(UUID usuarioId) {
        this.usuarioId = usuarioId;
    }

    public Instant getActualizadoEn() {
        return actualizadoEn;
    }

    public void setActualizadoEn(Instant actualizadoEn) {
        this.actualizadoEn = actualizadoEn;
    }
}
