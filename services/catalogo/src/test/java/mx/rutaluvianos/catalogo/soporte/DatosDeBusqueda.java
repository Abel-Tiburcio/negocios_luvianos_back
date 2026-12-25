package mx.rutaluvianos.catalogo.soporte;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Arma lo que la búsqueda pública necesita ver en la base de pruebas: negocios en cualquier estado, sucursales, categorías,
 * productos, artículos, fotos y atributos. Todo se inserta como superusuario con los disparadores apagados
 * ({@code session_replication_role = replica}): el camino normal de cada alta tiene sus propias pruebas; aquí interesa poder
 * poner una fila en el estado que el caso pide (por ejemplo, un producto {@code ACTIVO} sin stock).
 */
public final class DatosDeBusqueda {

    private final String base;

    public DatosDeBusqueda(String base) {
        this.base = base;
    }

    private static String texto(String valor) {
        return valor == null ? "NULL" : "'%s'".formatted(valor.replace("'", "''"));
    }

    public UUID negocio(String nombre, String estado) {
        UUID id = UUID.randomUUID();
        EscenarioDeApi.ejecutar(base, "SET session_replication_role = replica", """
                INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, estado, motivo_suspension, telefono, creado_en)
                VALUES ('%s', gen_random_uuid(), %s, '%s', %s, '2321234567', now())
                """.formatted(id, texto(nombre), estado, "SUSPENDIDO".equals(estado) ? "'Revision de pruebas'" : "NULL"));
        return id;
    }

    public UUID negocioActivo(String nombre) {
        return negocio(nombre, "ACTIVO");
    }

    public void ponerEstadoDeNegocio(UUID negocio, String estado) {
        EscenarioDeApi.ejecutar(base, "SET session_replication_role = replica", """
                UPDATE catalogo.negocio SET estado = '%s', motivo_suspension = %s WHERE id = '%s'
                """.formatted(estado, "SUSPENDIDO".equals(estado) ? "'Revision de pruebas'" : "NULL", negocio));
    }

    public UUID sucursal(UUID negocio, UUID zona, boolean activa) {
        UUID id = UUID.randomUUID();
        EscenarioDeApi.ejecutar(base, "SET session_replication_role = replica", """
                INSERT INTO catalogo.sucursal (id, negocio_id, direccion, lat, lng, zona_id, activa, creado_en, actualizado_en)
                VALUES ('%s', '%s', 'Calle Juarez 1', 18.95, -100.23, %s, %s, now(), now())
                """.formatted(id, negocio, zona == null ? "NULL" : "'%s'".formatted(zona), activa));
        return id;
    }

    /** Una categoría de nivel 1 (abierta) o, con {@code padre}, de nivel 2. */
    public UUID categoria(String nombre, UUID padre) {
        UUID id = UUID.randomUUID();
        EscenarioDeApi.ejecutar(base, "SET session_replication_role = replica", """
                INSERT INTO catalogo.categoria (id, padre_id, nombre, nombre_normalizado, estado_apertura, creado_en, actualizado_en)
                VALUES ('%s', %s, %s, lower(%s), 'ABIERTA', now(), now())
                """.formatted(id, padre == null ? "NULL" : "'%s'".formatted(padre), texto(nombre), texto(nombre + id)));
        return id;
    }

    /** Una categoría hoja cualquiera ya sembrada (para productos que no dependen de ella). */
    public UUID categoriaSembrada() {
        return UUID.fromString(EscenarioDeApi.textos(base,
                "SELECT id::text FROM catalogo.categoria WHERE nombre = 'Abarrotes'").getFirst());
    }

    public UUID producto(UUID negocio, String nombre, String descripcion, String estado, UUID categoria, Instant creado) {
        UUID id = UUID.randomUUID();
        EscenarioDeApi.ejecutar(base, "SET session_replication_role = replica", """
                INSERT INTO catalogo.producto (id, negocio_id, nombre, descripcion, estado, peso_kg, alto_cm, ancho_cm, largo_cm,
                    categoria_id, creado_en)
                VALUES ('%s', '%s', %s, %s, '%s', 1, 1, 1, 1, '%s', '%s')
                """.formatted(id, negocio, texto(nombre), texto(descripcion), estado, categoria, creado));
        return id;
    }

    /** Un producto {@code ACTIVO} de la categoría sembrada, con un artículo de precio y stock dados. */
    public UUID productoConArticulo(UUID negocio, String nombre, String precio, int stock) {
        UUID producto = producto(negocio, nombre, null, "ACTIVO", categoriaSembrada(), Instant.now());
        articulo(negocio, producto, "Pieza", precio, stock, 0);
        return producto;
    }

    public UUID articulo(UUID negocio, UUID producto, String nombre, String precio, int stock, int reservado) {
        UUID id = UUID.randomUUID();
        String sku = "S-%s".formatted(id.toString().substring(0, 12));
        EscenarioDeApi.ejecutar(base, "SET session_replication_role = replica", """
                INSERT INTO catalogo.articulo (id, negocio_id, producto_id, sku, sku_clave, nombre_articulo, precio_lista, costo,
                    stock, stock_reservado, unidad_venta, creado_en, actualizado_en)
                VALUES ('%s', '%s', '%s', '%s', '%s', %s, %s, 7.77, %d, %d, 'pieza', now(), now())
                """.formatted(id, negocio, producto, sku, sku.toLowerCase(), texto(nombre), new BigDecimal(precio), stock, reservado));
        return id;
    }

    public UUID foto(UUID negocio, UUID producto, int orden, boolean principal) {
        UUID id = UUID.randomUUID();
        EscenarioDeApi.ejecutar(base, "SET session_replication_role = replica", """
                INSERT INTO catalogo.imagen_producto (id, negocio_id, producto_id, orden, principal, ruta_200, ruta_600, ruta_1200,
                    bytes_200, bytes_600, bytes_1200, creado_en, actualizado_en)
                VALUES ('%1$s', '%2$s', '%3$s', %4$d, %5$s, '%2$s/%1$s_200.webp', '%2$s/%1$s_600.webp', '%2$s/%1$s_1200.webp',
                    1, 1, 1, now(), now())
                """.formatted(id, negocio, producto, orden, principal));
        return id;
    }

    public UUID atributo(UUID categoria, String nombre, String nivel, boolean visibleEnFiltro) {
        UUID id = UUID.randomUUID();
        EscenarioDeApi.ejecutar(base, "SET session_replication_role = replica", """
                INSERT INTO catalogo.atributo_categoria (id, categoria_id, nombre, nombre_normalizado, nivel, obligatorio,
                    visible_en_filtro, creado_en, actualizado_en)
                VALUES ('%s', '%s', %s, %s, '%s', false, %s, now(), now())
                """.formatted(id, categoria, texto(nombre), texto("%s-%s".formatted(nombre.toLowerCase(), id)), nivel, visibleEnFiltro));
        return id;
    }

    /** El valor de un atributo de un producto ({@code articulo} nulo) o de un artículo ({@code producto} nulo). */
    public void valor(UUID negocio, UUID producto, UUID articulo, UUID atributo, String valor) {
        EscenarioDeApi.ejecutar(base, "SET session_replication_role = replica", """
                INSERT INTO catalogo.valor_atributo (id, negocio_id, producto_id, articulo_id, atributo_id, valor, creado_en, actualizado_en)
                VALUES (gen_random_uuid(), '%s', %s, %s, '%s', %s, now(), now())
                """.formatted(negocio, producto == null ? "NULL" : "'%s'".formatted(producto),
                articulo == null ? "NULL" : "'%s'".formatted(articulo), atributo, texto(valor)));
    }

    /** Cambia el estado de un producto saltándose los disparadores (el camino normal tiene sus propias pruebas). */
    public void ponerEstadoDeProducto(UUID producto, String estado) {
        EscenarioDeApi.ejecutar(base, "SET session_replication_role = replica",
                "UPDATE catalogo.producto SET estado = '%s' WHERE id = '%s'".formatted(estado, producto));
    }

    public void ponerStock(UUID articulo, int stock) {
        EscenarioDeApi.ejecutar(base, "SET session_replication_role = replica",
                "UPDATE catalogo.articulo SET stock = %d WHERE id = '%s'".formatted(stock, articulo));
    }
}
