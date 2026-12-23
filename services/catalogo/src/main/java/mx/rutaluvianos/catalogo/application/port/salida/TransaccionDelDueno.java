package mx.rutaluvianos.catalogo.application.port.salida;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Puerto de salida para leer «mis negocios» sin un negocio activo: le dice a la base, SOLO para esa transacción, quién es
 * la persona dueña (la política {@code lectura_del_dueno} deja ver únicamente los negocios cuyo dueño es esa persona).
 * El identificador sale del {@code sub} del token ya validado, nunca de la petición.
 */
public interface TransaccionDelDueno {

    /** @throws RuntimeException si {@code trabajo} falla: se revierte y la excepción se propaga tal cual */
    <T> T ejecutarComoDueno(UUID usuarioId, Supplier<T> trabajo);
}
