package mx.rutaluvianos.catalogo.application.port.salida;

import java.util.function.Supplier;

/**
 * Puerto de salida para las llamadas internas entre servicios y la tarea de caducidad: le dice a la base, SOLO para esa
 * transacción, que quien actúa es un servicio de la plataforma (las políticas {@code *_servicio} lo exigen). Sin esto la
 * aplicación no ve las reservas ni mueve lo reservado. Solo lo usan los casos de uso de reservas, después de que la seguridad
 * validó el token de servicio.
 */
public interface TransaccionDeServicio {

    /** @throws RuntimeException si {@code trabajo} falla: se revierte y la excepción se propaga tal cual */
    <T> T ejecutarComoServicio(Supplier<T> trabajo);
}
