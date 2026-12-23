package mx.rutaluvianos.catalogo.soporte;

import java.time.Instant;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.modelo.Producto;

/** Productos del dominio listos para usar en las pruebas: un borrador incompleto, como el que guarda un negocio recién empezado. */
public final class ProductosDePrueba {

    private ProductosDePrueba() {
    }

    public static Producto borrador(UUID id, UUID negocioId, String nombre, Instant ahora) {
        return Producto.borrador(id, negocioId, null, nombre, null, null, null, null, null, false, false, ahora);
    }
}
