package mx.rutaluvianos.catalogo.application.port.salida;

import java.util.UUID;

/**
 * Serializa a quienes reservan para el MISMO pedido: dos llamadas simultáneas del mismo pedido (con el mismo cuerpo o con otro)
 * no se cruzan, la segunda espera a la primera y ve su resultado. Se toma al empezar y se suelta solo al terminar la transacción.
 */
public interface CandadoDePedido {

    void tomar(UUID pedidoId);
}
