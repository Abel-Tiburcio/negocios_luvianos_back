package mx.rutaluvianos.catalogo.application.port.salida;

import java.util.UUID;

/** Puerto de salida de los negocios: en este paso solo hace falta saber si existe el activo. */
public interface RepositorioNegocios {

    /** {@code true} si el negocio existe y es el negocio activo de la transacción. */
    boolean existe(UUID negocioId);
}
