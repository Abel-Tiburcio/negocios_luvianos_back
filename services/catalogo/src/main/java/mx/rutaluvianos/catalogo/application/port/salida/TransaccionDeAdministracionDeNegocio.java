package mx.rutaluvianos.catalogo.application.port.salida;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Puerto de salida para que el admin decida sobre UN negocio: fija, solo para esa transacción, que quien actúa es el
 * administrador (puede leer) y cuál es el negocio activo (puede escribir ESE negocio y nada más). Ninguna política
 * le da al admin escritura masiva sobre los negocios.
 */
public interface TransaccionDeAdministracionDeNegocio {

    /** @throws RuntimeException si {@code trabajo} falla: se revierte y la excepción se propaga tal cual */
    <T> T ejecutarComoAdminEnNegocio(UUID negocioId, Supplier<T> trabajo);
}
