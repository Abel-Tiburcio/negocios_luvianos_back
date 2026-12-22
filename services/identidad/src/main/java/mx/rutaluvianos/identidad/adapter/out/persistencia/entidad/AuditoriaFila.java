package mx.rutaluvianos.identidad.adapter.out.persistencia.entidad;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Fila de {@code identidad.auditoria} (migracion {@code V5__auditoria.sql}, decisiones 253 y 254).
 *
 * <p><strong>Solo se inserta.</strong> {@link Immutable} le dice a Hibernate que nunca genere un
 * {@code UPDATE} para esta entidad; la base ademas lo prohibe con un trigger. No tiene agregado de
 * dominio: el hecho lo describe {@code EventoDeAuditoria}.</p>
 *
 * <p>{@code ip} es {@code inet} y los dos {@code datos_*} son {@code jsonb}: se declaran con su
 * tipo real para que Hibernate los envie bien y {@code ddl-auto: validate} los acepte.</p>
 */
@Entity
@Immutable
@Table(name = "auditoria", schema = "identidad")
public class AuditoriaFila {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "usuario_id")
    private UUID usuarioId;

    @Column(name = "accion", nullable = false)
    private String accion;

    @Column(name = "entidad", nullable = false)
    private String entidad;

    @Column(name = "entidad_id")
    private UUID entidadId;

    @Column(name = "negocio_id")
    private UUID negocioId;

    @Column(name = "permiso_tipo")
    private String permisoTipo;

    @Column(name = "permiso_ref")
    private String permisoRef;

    @Column(name = "resultado", nullable = false)
    private String resultado;

    @Column(name = "origen", nullable = false)
    private String origen;

    @JdbcTypeCode(SqlTypes.INET)
    @Column(name = "ip", columnDefinition = "inet")
    private String ip;

    @Column(name = "user_agent")
    private String userAgent;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "datos_antes", columnDefinition = "jsonb")
    private Map<String, Object> datosAntes;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "datos_despues", columnDefinition = "jsonb")
    private Map<String, Object> datosDespues;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    /** Constructor vacio que exige JPA; sin logica. */
    public AuditoriaFila() {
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

    public String getAccion() {
        return accion;
    }

    public void setAccion(String accion) {
        this.accion = accion;
    }

    public String getEntidad() {
        return entidad;
    }

    public void setEntidad(String entidad) {
        this.entidad = entidad;
    }

    public UUID getEntidadId() {
        return entidadId;
    }

    public void setEntidadId(UUID entidadId) {
        this.entidadId = entidadId;
    }

    public UUID getNegocioId() {
        return negocioId;
    }

    public void setNegocioId(UUID negocioId) {
        this.negocioId = negocioId;
    }

    public String getPermisoTipo() {
        return permisoTipo;
    }

    public void setPermisoTipo(String permisoTipo) {
        this.permisoTipo = permisoTipo;
    }

    public String getPermisoRef() {
        return permisoRef;
    }

    public void setPermisoRef(String permisoRef) {
        this.permisoRef = permisoRef;
    }

    public String getResultado() {
        return resultado;
    }

    public void setResultado(String resultado) {
        this.resultado = resultado;
    }

    public String getOrigen() {
        return origen;
    }

    public void setOrigen(String origen) {
        this.origen = origen;
    }

    public String getIp() {
        return ip;
    }

    public void setIp(String ip) {
        this.ip = ip;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public void setUserAgent(String userAgent) {
        this.userAgent = userAgent;
    }

    public Map<String, Object> getDatosAntes() {
        return datosAntes;
    }

    public void setDatosAntes(Map<String, Object> datosAntes) {
        this.datosAntes = datosAntes;
    }

    public Map<String, Object> getDatosDespues() {
        return datosDespues;
    }

    public void setDatosDespues(Map<String, Object> datosDespues) {
        this.datosDespues = datosDespues;
    }

    public Instant getCreadoEn() {
        return creadoEn;
    }

    public void setCreadoEn(Instant creadoEn) {
        this.creadoEn = creadoEn;
    }
}
