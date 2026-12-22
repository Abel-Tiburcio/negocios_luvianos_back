package mx.rutaluvianos.catalogo.application.port.salida;

import java.util.function.Supplier;

/**
 * Puerto de salida para escribir las tablas GLOBALES de `catalogo` (categorías y atributos), que solo escribe el
 * administrador de la plataforma. Igual que {@link Transaccion#ejecutarEnNegocio} fija el negocio activo, esta
 * operación le dice a la base, <strong>solo para esa transacción</strong>, que quien escribe es el administrador
 * (la política de escritura de esas tablas lo exige). Sin esto la aplicación no puede escribirlas, aunque tenga el
 * privilegio. Solo lo usan los casos de uso de {@code /v1/admin/**}, después de comprobar el segundo paso.
 */
public interface TransaccionDeAdministracion {

    /**
     * Ejecuta {@code trabajo} de forma atómica como administrador.
     *
     * @throws RuntimeException si {@code trabajo} falla: se revierte y la excepción se propaga tal cual
     */
    <T> T ejecutarComoAdmin(Supplier<T> trabajo);
}
