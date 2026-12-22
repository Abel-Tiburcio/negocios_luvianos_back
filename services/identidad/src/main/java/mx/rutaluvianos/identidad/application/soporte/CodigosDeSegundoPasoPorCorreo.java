package mx.rutaluvianos.identidad.application.soporte;

import java.time.Instant;

import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Crea y manda el código de 6 dígitos del segundo paso por correo (docs/83 S16 a S19).
 *
 * <p>Las tres operaciones van separadas porque no se pueden juntar en una transacción: crear
 * <strong>escribe en la base</strong> y debe correr dentro de la transacción de la operación auditada;
 * mandar <strong>no se puede deshacer</strong> y solo corre cuando lo creado ya está confirmado.</p>
 *
 * <p>El código queda <strong>atado a quien lo pidió</strong> (S18): se guarda con su {@code usuarioId} y
 * solo se compara contra el código vigente de esa misma persona.</p>
 */
public interface CodigosDeSegundoPasoPorCorreo {

    /** ¿Se mandó un código hace menos del mínimo configurado (60 s)? (S19) */
    boolean seMandoHaceMuchoPoco(UsuarioId usuarioId, Instant ahora);

    /**
     * Invalida los códigos anteriores y guarda uno nuevo, solo con su hash. Corre dentro de la
     * transacción de quien llama.
     *
     * @return el código en claro, que debe viajar solo hasta {@link #enviar}
     */
    /**
     * Exige que se pueda mandar otro código: pasaron los 60 s y no se llegó al tope por hora ni por día
     * (docs/54 §6.9.3, valores de configuración).
     *
     * @throws mx.rutaluvianos.identidad.domain.error.DemasiadosEnvios con cuánto esperar
     */
    void exigirQuePuedaEnviar(UsuarioId usuarioId, Instant ahora);

    /** {@code true} si sí se puede mandar uno ahora (misma regla que {@link #exigirQuePuedaEnviar}). */
    boolean puedeEnviar(UsuarioId usuarioId, Instant ahora);

    String crear(UsuarioId usuarioId, Instant ahora);

    /** Manda el código. Fuera de toda transacción. */
    void enviar(Correo destino, String codigoEnClaro);
}
