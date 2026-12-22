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

import mx.rutaluvianos.identidad.domain.estado.EstadoDelSegundoPaso;
import mx.rutaluvianos.identidad.domain.estado.MetodoDeSegundoPaso;

/**
 * Fila de {@code identidad.segundo_paso} (migración {@code V7}). Sin reglas de negocio: las decide
 * {@code SegundoPaso}. El secreto viaja <strong>ya cifrado</strong>; esta clase nunca lo ve en claro.
 */
@Entity
@Table(name = "segundo_paso", schema = "identidad")
public class SegundoPasoFila {

    @Id
    @Column(name = "usuario_id", nullable = false)
    private UUID usuarioId;

    @Enumerated(EnumType.STRING)
    @Column(name = "metodo", nullable = false)
    private MetodoDeSegundoPaso metodo;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false)
    private EstadoDelSegundoPaso estado;

    @Column(name = "secreto_cifrado")
    private String secretoCifrado;

    @Column(name = "ultimo_paso", nullable = false)
    private long ultimoPaso;

    @Column(name = "intentos_fallidos", nullable = false)
    private short intentosFallidos;

    @Column(name = "bloqueado_hasta")
    private Instant bloqueadoHasta;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    @Column(name = "activado_en")
    private Instant activadoEn;

    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    public SegundoPasoFila() {
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public void setUsuarioId(UUID usuarioId) {
        this.usuarioId = usuarioId;
    }

    public MetodoDeSegundoPaso getMetodo() {
        return metodo;
    }

    public void setMetodo(MetodoDeSegundoPaso metodo) {
        this.metodo = metodo;
    }

    public EstadoDelSegundoPaso getEstado() {
        return estado;
    }

    public void setEstado(EstadoDelSegundoPaso estado) {
        this.estado = estado;
    }

    public String getSecretoCifrado() {
        return secretoCifrado;
    }

    public void setSecretoCifrado(String secretoCifrado) {
        this.secretoCifrado = secretoCifrado;
    }

    public long getUltimoPaso() {
        return ultimoPaso;
    }

    public void setUltimoPaso(long ultimoPaso) {
        this.ultimoPaso = ultimoPaso;
    }

    public short getIntentosFallidos() {
        return intentosFallidos;
    }

    public void setIntentosFallidos(short intentosFallidos) {
        this.intentosFallidos = intentosFallidos;
    }

    public Instant getBloqueadoHasta() {
        return bloqueadoHasta;
    }

    public void setBloqueadoHasta(Instant bloqueadoHasta) {
        this.bloqueadoHasta = bloqueadoHasta;
    }

    public Instant getCreadoEn() {
        return creadoEn;
    }

    public void setCreadoEn(Instant creadoEn) {
        this.creadoEn = creadoEn;
    }

    public Instant getActivadoEn() {
        return activadoEn;
    }

    public void setActivadoEn(Instant activadoEn) {
        this.activadoEn = activadoEn;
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
