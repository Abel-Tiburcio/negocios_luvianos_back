package mx.rutaluvianos.identidad.application.port.salida;

import java.time.Instant;

import mx.rutaluvianos.identidad.domain.valor.SesionId;

/**
 * Puerto de salida para la <strong>lista negra de accesos cerrados</strong> (decision 194,
 * docs/71 §1.5).
 *
 * <p>Un JWT se valida con la firma, sin preguntar a nadie: por eso, cuando alguien cierra sesion,
 * el acceso seguiria sirviendo hasta que vence. Este puerto guarda el {@code sid} revocado junto con
 * el instante hasta el que hay que recordarlo (el vencimiento del acceso) para que la validacion del
 * JWT responda 401 <strong>en el acto</strong>.</p>
 *
 * <p>El puerto es Java puro y no expone tecnologia: lo implementa
 * {@code adapter/out/sesionesrevocadas} con un mapa en memoria. <strong>Con mas de una instancia</strong>
 * cada proceso tendria su propio mapa, asi que la implementacion tendra que pasar a Redis (deuda
 * anotada en docs/71 §5).</p>
 */
public interface SesionesRevocadas {

    /**
     * Recuerda que esa sesion ya no vale hasta el instante indicado.
     *
     * @param sesion sesion revocada (el {@code sid} del JWT)
     * @param hasta   instante hasta el que hay que rechazarla; despues ya no hace falta recordarla
     */
    void revocar(SesionId sesion, Instant hasta);

    /**
     * ¿Esta revocado ese {@code sid} en este momento?
     *
     * @return {@code true} mientras no pase el instante de caducidad anotado en {@link #revocar}
     */
    boolean estaRevocada(SesionId sesion);
}
