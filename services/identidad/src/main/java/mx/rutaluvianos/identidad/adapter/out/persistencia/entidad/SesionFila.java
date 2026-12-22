package mx.rutaluvianos.identidad.adapter.out.persistencia.entidad;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Fila de {@code identidad.sesion} (migracion {@code V1__identidad.sql}, docs/39 seccion 4.1).
 *
 * <p><strong>No es el dominio.</strong> Es una clase aparte, en el adaptador de salida, con
 * exactamente las columnas de la tabla y sin ninguna regla de negocio (decision 97). Quien
 * decide si una sesion puede existir y cuando vence es
 * {@link mx.rutaluvianos.identidad.domain.modelo.Sesion}. El token <strong>no</strong> se guarda: solo su
 * hash.</p>
 *
 * <p>El {@code usuario_id} se mapea como {@link UUID} suelto, no como relacion: la llave foranea
 * la vigila PostgreSQL ({@code ON DELETE CASCADE}) y cargar el usuario entero solo para guardar
 * una sesion seria trabajo inutil.</p>
 *
 * <p>{@code ip} es {@code inet} en la base. Se mapea como {@link String} con
 * {@link SqlTypes#INET} para que Hibernate la envie como tipo {@code inet} (no como
 * {@code varchar}, que PostgreSQL no aceptaria) y la lea con la representacion textual.</p>
 */
@Entity
@Table(name = "sesion", schema = "identidad")
public class SesionFila {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "usuario_id", nullable = false)
    private UUID usuarioId;

    /** Hash SHA-256 del token; el token en claro nunca llega aqui (docs/55 seccion 7). */
    @Column(name = "token_hash", nullable = false)
    private String tokenHash;

    /**
     * Familia de rotacion (migracion {@code V3}, docs/71 §2.4): todos los refrescos que nacieron del
     * mismo login. La fila original usa su propio id como familia; las rotaciones la heredan.
     */
    @Column(name = "familia", nullable = false)
    private UUID familia;

    /**
     * A que refresco sustituyo este ({@code NULL} mientras no se haya usado). No nulo = ya se uso;
     * si vuelve a llegar, es reuso y se revoca la familia (docs/71 §2.3).
     */
    @Column(name = "reemplazada_por")
    private UUID reemplazadaPor;

    @Column(name = "dispositivo")
    private String dispositivo;

    /** {@code inet} opcional: un inicio de sesion sin origen conocido deja la columna nula. */
    @JdbcTypeCode(SqlTypes.INET)
    @Column(name = "ip", columnDefinition = "inet")
    private String ip;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    @Column(name = "expira_en", nullable = false)
    private Instant expiraEn;

    @Column(name = "revocada_en")
    private Instant revocadaEn;

    /**
     * Versión para el bloqueo optimista (decisión 158, docs/56 §10.1). La maneja JPA: el agregado
     * {@link mx.rutaluvianos.identidad.domain.modelo.Sesion} no la conoce y el mapeador no la copia. Una
     * escritura sobre una copia leída antes del cierre falla en vez de borrar {@code revocada_en}.
     */
    /** Con qué se pasó el segundo paso al abrir la sesión (V7); nulo si no se pasó. */
    @Column(name = "segundo_paso_via")
    private String segundoPasoVia;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    /** Constructor vacio que exige JPA; sin logica. */
    public SesionFila() {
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

    public String getTokenHash() {
        return tokenHash;
    }

    public void setTokenHash(String tokenHash) {
        this.tokenHash = tokenHash;
    }

    public UUID getFamilia() {
        return familia;
    }

    public void setFamilia(UUID familia) {
        this.familia = familia;
    }

    public UUID getReemplazadaPor() {
        return reemplazadaPor;
    }

    public void setReemplazadaPor(UUID reemplazadaPor) {
        this.reemplazadaPor = reemplazadaPor;
    }

    public String getDispositivo() {
        return dispositivo;
    }

    public void setDispositivo(String dispositivo) {
        this.dispositivo = dispositivo;
    }

    public String getIp() {
        return ip;
    }

    public void setIp(String ip) {
        this.ip = ip;
    }

    public Instant getCreadoEn() {
        return creadoEn;
    }

    public void setCreadoEn(Instant creadoEn) {
        this.creadoEn = creadoEn;
    }

    public Instant getExpiraEn() {
        return expiraEn;
    }

    public void setExpiraEn(Instant expiraEn) {
        this.expiraEn = expiraEn;
    }

    public Instant getRevocadaEn() {
        return revocadaEn;
    }

    public void setRevocadaEn(Instant revocadaEn) {
        this.revocadaEn = revocadaEn;
    }

    public String getSegundoPasoVia() {
        return segundoPasoVia;
    }

    public void setSegundoPasoVia(String segundoPasoVia) {
        this.segundoPasoVia = segundoPasoVia;
    }

    public long getVersion() {
        return version;
    }

    public void setVersion(long version) {
        this.version = version;
    }
}
