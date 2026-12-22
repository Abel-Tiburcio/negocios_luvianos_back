package mx.rutaluvianos.identidad.adapter.out.persistencia.entidad;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;

/**
 * Fila de {@code identidad.usuario} (migracion {@code V1__identidad.sql}, docs/56 seccion 4).
 *
 * <p><strong>No es el dominio.</strong> Es una clase aparte, en el adaptador de salida, con
 * exactamente las 27 columnas de la tabla y sin ninguna regla de negocio (decision 97): quien
 * decide si un usuario puede existir es {@link mx.rutaluvianos.identidad.domain.modelo.Usuario}. Aqui
 * solo se guardan y se leen valores.</p>
 *
 * <p>Decisiones de mapeo (docs/56 seccion 4):</p>
 * <ul>
 *   <li>{@code estado} viaja como <strong>texto</strong> ({@link EnumType#STRING}): asi reordenar
 *       el enum no corrompe filas. La base tiene un CHECK con los cinco nombres.</li>
 *   <li>{@code nivel_confianza} viaja como <strong>numero</strong> ({@code smallint} 0-3), el
 *       {@code orden} del enum {@code NivelConfianza}.</li>
 *   <li>{@code monto_comprado_total} es {@code numeric(12,2)} y {@code calificacion_interna}
 *       {@code numeric(3,2)}.</li>
 *   <li>Todos los {@code Instant} son {@code timestamptz} en UTC.</li>
 *   <li>{@code correo} y {@code correo_pendiente} son {@code citext} (no distinguen mayusculas).</li>
 * </ul>
 */
@Entity
@Table(name = "usuario", schema = "identidad")
public class UsuarioFila {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    /**
     * {@code citext} en la migración V1. Sin {@code columnDefinition} Hibernate esperaría
     * {@code varchar(255)} y {@code ddl-auto: validate} rechazaría el arranque: la base compara
     * el correo sin distinguir mayúsculas y el mapeo debe decirlo.
     */
    @Column(name = "correo", nullable = false, columnDefinition = "citext")
    private String correo;

    @Column(name = "telefono", nullable = false)
    private String telefono;

    @Column(name = "nombre", nullable = false)
    private String nombre;

    /** Obligatorio desde el registro (decision 107); el dominio los guarda separados. */
    @Column(name = "apellidos", nullable = false)
    private String apellidos;

    /** Nulo cuando la cuenta solo entra con codigo (docs/39 seccion 2). */
    @Column(name = "contrasena_hash")
    private String contrasenaHash;

    @Column(name = "correo_verificado_en")
    private Instant correoVerificadoEn;

    @Column(name = "telefono_verificado_en")
    private Instant telefonoVerificadoEn;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false)
    private EstadoUsuario estado;

    @Column(name = "nivel_confianza", nullable = false)
    private short nivelConfianza;

    @Column(name = "pedidos_entregados", nullable = false)
    private int pedidosEntregados;

    @Column(name = "monto_comprado_total", nullable = false, precision = 12, scale = 2)
    private BigDecimal montoCompradoTotal;

    @Column(name = "calificacion_interna", precision = 3, scale = 2)
    private BigDecimal calificacionInterna;

    @Column(name = "fecha_nacimiento")
    private LocalDate fechaNacimiento;

    @Column(name = "acepta_marketing", nullable = false)
    private boolean aceptaMarketing;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    @Column(name = "contrasena_actualizada_en")
    private Instant contrasenaActualizadaEn;

    /** {@code citext}: el correo nuevo sin confirmar. */
    @Column(name = "correo_pendiente", columnDefinition = "citext")
    private String correoPendiente;

    @Column(name = "correo_pendiente_verificacion_en")
    private Instant correoPendienteVerificacionEn;

    @Column(name = "bloqueado_en")
    private Instant bloqueadoEn;

    @Column(name = "bloqueo_motivo")
    private String bloqueoMotivo;

    /** Solo una cuenta SUSPENDIDA los tiene (decision 138). */
    @Column(name = "suspension_en")
    private Instant suspensionEn;

    @Column(name = "suspension_motivo")
    private String suspensionMotivo;

    @Column(name = "baja_en")
    private Instant bajaEn;

    @Column(name = "baja_motivo")
    private String bajaMotivo;

    /** V9: la contraseña la dejó el sistema y solo sirve para cambiarse (decisión 270). */
    @Column(name = "contrasena_temporal", nullable = false)
    private boolean contrasenaTemporal;

    /** V9: hasta cuándo sirve la temporal; {@code null} si la contraseña no es temporal. */
    @Column(name = "contrasena_temporal_vence_en")
    private Instant contrasenaTemporalVenceEn;

    /**
     * Versión para el bloqueo optimista (decisión 158, docs/56 §10.1).
     *
     * <p><strong>La maneja JPA, no el dominio.</strong> El agregado {@link
     * mx.rutaluvianos.identidad.domain.modelo.Usuario} no sabe que existe: el mapeador no la copia en
     * ningún sentido. Hibernate la incrementa en cada {@code UPDATE} y la usa para condicionar la
     * escritura; si la fila cambió desde la lectura, el guardado falla en vez de pisar lo ajeno.
     * Vale {@code 0} mientras la fila no se ha guardado nunca.</p>
     */
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    /** Constructor vacio que exige JPA; sin logica. */
    public UsuarioFila() {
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

    public String getTelefono() {
        return telefono;
    }

    public void setTelefono(String telefono) {
        this.telefono = telefono;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public String getApellidos() {
        return apellidos;
    }

    public void setApellidos(String apellidos) {
        this.apellidos = apellidos;
    }

    public String getContrasenaHash() {
        return contrasenaHash;
    }

    public void setContrasenaHash(String contrasenaHash) {
        this.contrasenaHash = contrasenaHash;
    }

    public Instant getCorreoVerificadoEn() {
        return correoVerificadoEn;
    }

    public void setCorreoVerificadoEn(Instant correoVerificadoEn) {
        this.correoVerificadoEn = correoVerificadoEn;
    }

    public Instant getTelefonoVerificadoEn() {
        return telefonoVerificadoEn;
    }

    public void setTelefonoVerificadoEn(Instant telefonoVerificadoEn) {
        this.telefonoVerificadoEn = telefonoVerificadoEn;
    }

    public EstadoUsuario getEstado() {
        return estado;
    }

    public void setEstado(EstadoUsuario estado) {
        this.estado = estado;
    }

    public short getNivelConfianza() {
        return nivelConfianza;
    }

    public void setNivelConfianza(short nivelConfianza) {
        this.nivelConfianza = nivelConfianza;
    }

    public int getPedidosEntregados() {
        return pedidosEntregados;
    }

    public void setPedidosEntregados(int pedidosEntregados) {
        this.pedidosEntregados = pedidosEntregados;
    }

    public BigDecimal getMontoCompradoTotal() {
        return montoCompradoTotal;
    }

    public void setMontoCompradoTotal(BigDecimal montoCompradoTotal) {
        this.montoCompradoTotal = montoCompradoTotal;
    }

    public BigDecimal getCalificacionInterna() {
        return calificacionInterna;
    }

    public void setCalificacionInterna(BigDecimal calificacionInterna) {
        this.calificacionInterna = calificacionInterna;
    }

    public LocalDate getFechaNacimiento() {
        return fechaNacimiento;
    }

    public void setFechaNacimiento(LocalDate fechaNacimiento) {
        this.fechaNacimiento = fechaNacimiento;
    }

    public boolean isAceptaMarketing() {
        return aceptaMarketing;
    }

    public void setAceptaMarketing(boolean aceptaMarketing) {
        this.aceptaMarketing = aceptaMarketing;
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

    public Instant getContrasenaActualizadaEn() {
        return contrasenaActualizadaEn;
    }

    public void setContrasenaActualizadaEn(Instant contrasenaActualizadaEn) {
        this.contrasenaActualizadaEn = contrasenaActualizadaEn;
    }

    public String getCorreoPendiente() {
        return correoPendiente;
    }

    public void setCorreoPendiente(String correoPendiente) {
        this.correoPendiente = correoPendiente;
    }

    public Instant getCorreoPendienteVerificacionEn() {
        return correoPendienteVerificacionEn;
    }

    public void setCorreoPendienteVerificacionEn(Instant correoPendienteVerificacionEn) {
        this.correoPendienteVerificacionEn = correoPendienteVerificacionEn;
    }

    public Instant getBloqueadoEn() {
        return bloqueadoEn;
    }

    public void setBloqueadoEn(Instant bloqueadoEn) {
        this.bloqueadoEn = bloqueadoEn;
    }

    public String getBloqueoMotivo() {
        return bloqueoMotivo;
    }

    public void setBloqueoMotivo(String bloqueoMotivo) {
        this.bloqueoMotivo = bloqueoMotivo;
    }

    public Instant getSuspensionEn() {
        return suspensionEn;
    }

    public void setSuspensionEn(Instant suspensionEn) {
        this.suspensionEn = suspensionEn;
    }

    public String getSuspensionMotivo() {
        return suspensionMotivo;
    }

    public void setSuspensionMotivo(String suspensionMotivo) {
        this.suspensionMotivo = suspensionMotivo;
    }

    public Instant getBajaEn() {
        return bajaEn;
    }

    public void setBajaEn(Instant bajaEn) {
        this.bajaEn = bajaEn;
    }

    public boolean isContrasenaTemporal() {
        return contrasenaTemporal;
    }

    public void setContrasenaTemporal(boolean contrasenaTemporal) {
        this.contrasenaTemporal = contrasenaTemporal;
    }

    public Instant getContrasenaTemporalVenceEn() {
        return contrasenaTemporalVenceEn;
    }

    public void setContrasenaTemporalVenceEn(Instant contrasenaTemporalVenceEn) {
        this.contrasenaTemporalVenceEn = contrasenaTemporalVenceEn;
    }

    public String getBajaMotivo() {
        return bajaMotivo;
    }

    public void setBajaMotivo(String bajaMotivo) {
        this.bajaMotivo = bajaMotivo;
    }

    public long getVersion() {
        return version;
    }

    public void setVersion(long version) {
        this.version = version;
    }
}
