package mx.rutaluvianos.identidad.adapter.out.persistencia.entidad;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Fila de {@code identidad.intento_login} (migracion {@code V1__identidad.sql}, docs/55
 * seccion 8 y docs/39 seccion 4.1 bis).
 *
 * <p><strong>No es el dominio</strong> y no tiene agregado companero: un intento de entrada es un
 * hecho que se anota, no una cosa que se modifique. Por eso esta entidad no se mapea a ningun
 * objeto de {@code domain/}; el puerto {@code RepositorioIntentosLogin} solo registra y cuenta.</p>
 *
 * <p>{@code correo} es {@code citext} (se compara sin distinguir mayusculas) y {@code ip} es
 * {@code inet} opcional. La tabla <strong>no tiene llave foranea</strong>: se anotan intentos de
 * correos que pueden no existir, y un ataque no debe poder crear usuarios por accidente. No es
 * auditoria: una limpieza diaria borra lo de mas de 24 h.</p>
 */
@Entity
@Table(name = "intento_login", schema = "identidad")
public class IntentoLoginFila {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    /** {@code citext} en la migración V1: validar exige declarar el tipo real. */
    @Column(name = "correo", nullable = false, columnDefinition = "citext")
    private String correo;

    /** {@code inet} opcional: si la peticion no trae origen, se cuenta solo por correo. */
    @JdbcTypeCode(SqlTypes.INET)
    @Column(name = "ip", columnDefinition = "inet")
    private String ip;

    @Column(name = "exito", nullable = false)
    private boolean exito;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    /** Constructor vacio que exige JPA; sin logica. */
    public IntentoLoginFila() {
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

    public String getIp() {
        return ip;
    }

    public void setIp(String ip) {
        this.ip = ip;
    }

    public boolean isExito() {
        return exito;
    }

    public void setExito(boolean exito) {
        this.exito = exito;
    }

    public Instant getCreadoEn() {
        return creadoEn;
    }

    public void setCreadoEn(Instant creadoEn) {
        this.creadoEn = creadoEn;
    }
}
