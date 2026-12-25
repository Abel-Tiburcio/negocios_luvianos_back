package mx.rutaluvianos.catalogo.soporte;

import java.util.UUID;

/**
 * Siembra volumen con {@code generate_series} para las pruebas de tiempo y de concurrencia de la búsqueda (revisión H1): N productos
 * de 40 negocios activos en 50 categorías, tres artículos por producto (el tercero sin stock), un valor de atributo por producto y
 * uno por artículo. Todo se inserta como superusuario con los disparadores apagados; la lectura de las pruebas es con el rol de la
 * aplicación y la RLS real.
 */
public final class SiembraDeVolumen {

    /** El atributo (visible en filtro) de la categoría {@code R1}; sus valores son {@code Color 0..6} y {@code Talla 0..4}. */
    public static final UUID ATRIBUTO = UUID.randomUUID();

    private SiembraDeVolumen() {
    }

    public static void sembrar(String base, int productos) {
        // La base de la prueba compila con JIT (con optimización y con inlining) cualquier consulta, como podría dejarla quien la
        // administre: la aplicación tiene que apagarlo por su cuenta en cada lectura (revisión H1). Si no lo hiciera, esas
        // compilaciones (de 4 a 5 s, no cancelables) hacen fallar las pruebas de tiempo.
        EscenarioDeApi.ejecutar(base, """
                DO $$ BEGIN
                  EXECUTE format('ALTER DATABASE %I SET jit_above_cost = 0', current_database());
                  EXECUTE format('ALTER DATABASE %I SET jit_optimize_above_cost = 0', current_database());
                  EXECUTE format('ALTER DATABASE %I SET jit_inline_above_cost = 0', current_database());
                END $$
                """);
        EscenarioDeApi.ejecutar(base, "SET session_replication_role = replica", """
                INSERT INTO catalogo.categoria (id, nombre, nombre_normalizado, padre_id, estado_apertura, creado_en, actualizado_en)
                SELECT gen_random_uuid(), 'R' || g, 'r' || g, NULL, 'ABIERTA', now(), now() FROM generate_series(1, 50) g
                """, """
                INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, estado, telefono, creado_en)
                SELECT gen_random_uuid(), gen_random_uuid(), 'Negocio ' || g, 'ACTIVO', '2321234567', now() FROM generate_series(1, 40) g
                """, """
                INSERT INTO catalogo.producto (id, negocio_id, nombre, descripcion, estado, peso_kg, alto_cm, ancho_cm, largo_cm, categoria_id, creado_en)
                SELECT gen_random_uuid(), (SELECT id FROM catalogo.negocio ORDER BY id OFFSET (g %% 40) LIMIT 1),
                       'Producto de abarrotes numero ' || g, 'Descripcion larga del producto numero ' || g || ' con varias palabras para comparar',
                       CASE WHEN g %% 10 = 0 THEN 'PAUSADO' ELSE 'ACTIVO' END, 1, 1, 1, 1,
                       (SELECT id FROM catalogo.categoria WHERE nombre = 'R' || (1 + g %% 50)), now() - (g || ' seconds')::interval
                FROM generate_series(1, %d) g
                """.formatted(productos), """
                INSERT INTO catalogo.articulo (id, negocio_id, producto_id, sku, sku_clave, nombre_articulo, precio_lista, costo, stock, stock_reservado,
                    unidad_venta, creado_en, actualizado_en)
                SELECT gen_random_uuid(), p.negocio_id, p.id, 'S' || row_number() OVER () || '-' || k, 's' || row_number() OVER () || '-' || k,
                       'Presentacion ' || k || ' de ' || p.nombre, 1 + (row_number() OVER ()) % 900, 1, CASE WHEN k = 3 THEN 0 ELSE 5 END, 0, 'pieza', now(), now()
                FROM catalogo.producto p CROSS JOIN generate_series(1, 3) k
                """, """
                INSERT INTO catalogo.atributo_categoria (id, categoria_id, nombre, nombre_normalizado, nivel, obligatorio, visible_en_filtro, creado_en, actualizado_en)
                VALUES ('%s', (SELECT id FROM catalogo.categoria WHERE nombre = 'R1'), 'Color', 'color', 'PRODUCTO', false, true, now(), now())
                """.formatted(ATRIBUTO), """
                INSERT INTO catalogo.valor_atributo (id, negocio_id, producto_id, atributo_id, valor, creado_en, actualizado_en)
                SELECT gen_random_uuid(), p.negocio_id, p.id, '%s', 'Color ' || (row_number() OVER ()) %% 7, now(), now() FROM catalogo.producto p
                """.formatted(ATRIBUTO), """
                INSERT INTO catalogo.valor_atributo (id, negocio_id, articulo_id, atributo_id, valor, creado_en, actualizado_en)
                SELECT gen_random_uuid(), a.negocio_id, a.id, '%s', 'Talla ' || (row_number() OVER ()) %% 5, now(), now() FROM catalogo.articulo a
                """.formatted(ATRIBUTO), "ANALYZE");
    }
}
