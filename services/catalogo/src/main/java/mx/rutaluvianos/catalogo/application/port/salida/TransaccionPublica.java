package mx.rutaluvianos.catalogo.application.port.salida;

import java.util.function.Supplier;

/**
 * Puerto de salida para leer lo que es público (la ficha de un producto) sin un negocio activo: le dice a la base, SOLO para esa
 * transacción, que es una lectura pública. Las políticas {@code lectura_publica} solo dejan ver productos {@code ACTIVO} de
 * negocios {@code ACTIVO}, sus artículos y sus fotos. En una transacción de negocio esa marca no existe: el aislamiento por
 * negocio no se mezcla con lo público.
 */
public interface TransaccionPublica {

    /** @throws RuntimeException si {@code trabajo} falla: se revierte y la excepción se propaga tal cual */
    <T> T ejecutarComoPublico(Supplier<T> trabajo);
}
