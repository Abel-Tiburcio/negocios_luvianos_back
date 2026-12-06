package mx.rutaluvianos.identidad.adapter.out.persistencia;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import mx.rutaluvianos.identidad.domain.TipoCodigo;

/**
 * Fila de {@code identidad.codigo_acceso} (migracion {@code V1__identidad.sql}, docs/39
 * seccion 4.2).
 *
 * <p><strong>No es el dominio.</strong> Tiene las 8 columnas de la tabla y ninguna regla de
 * negocio (decision 97): quien decide si un codigo sirve, cuantos intentos le quedan y cuando se
 * marca usado es {@link mx.rutaluvianos.identidad.domain.CodigoAcceso}. Aqui solo se guarda el
 * <strong>hash</strong>, nunca el codigo en claro.</p>
 *
 * <p>{@code tipo} viaja como <strong>texto</strong> ({@link EnumType#STRING}): reordenar el enum
 * no corrompe filas y la base tiene un CHECK con los cinco nombres del catalogo.</p>
 */
@Entity
@Table(name = "codigo_acceso", schema = "identidad")
public class CodigoAccesoJpa {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "usuario_id", nullable = false)
    private UUID usuarioId;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false)
    private TipoCodigo tipo;

    /** Hash del codigo de 6 digitos; el codigo en claro no se guarda (docs/39 seccion 4.2). */
    @Column(name = "hash", nullable = false)
    private String hash;

    @Column(name = "expira_en", nullable = false)
    private Instant expiraEn;

    /** Nulo mientras el codigo no se haya usado; un codigo no se usa dos veces. */
    @Column(name = "usado_en")
    private Instant usadoEn;

    /** Fallos acumulados; {@code smallint} con CHECK {@code >= 0} en la base. */
    @Column(name = "intentos", nullable = false)
    private short intentos;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    /** Constructor vacio que exige JPA; sin logica. */
    public CodigoAccesoJpa() {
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

    public TipoCodigo getTipo() {
        return tipo;
    }

    public void setTipo(TipoCodigo tipo) {
        this.tipo = tipo;
    }

    public String getHash() {
        return hash;
    }

    public void setHash(String hash) {
        this.hash = hash;
    }

    public Instant getExpiraEn() {
        return expiraEn;
    }

    public void setExpiraEn(Instant expiraEn) {
        this.expiraEn = expiraEn;
    }

    public Instant getUsadoEn() {
        return usadoEn;
    }

    public void setUsadoEn(Instant usadoEn) {
        this.usadoEn = usadoEn;
    }

    public short getIntentos() {
        return intentos;
    }

    public void setIntentos(short intentos) {
        this.intentos = intentos;
    }

    public Instant getCreadoEn() {
        return creadoEn;
    }

    public void setCreadoEn(Instant creadoEn) {
        this.creadoEn = creadoEn;
    }
}
