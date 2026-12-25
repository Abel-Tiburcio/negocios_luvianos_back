package mx.rutaluvianos.catalogo.persistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;

/**
 * La migración V4 (docs/88 P26, P27 y las reglas que la base vigila sola): los productos de la V1 siguen y quedan en BORRADOR,
 * el dinero y el stock tienen sus CHECK, el SKU es único por negocio, los estados se vigilan con un disparador y los límites
 * del plan solo los escribe el administrador. Todo se prueba contra PostgreSQL real, no contra el código de la aplicación.
 */
class MigracionV4Test {

    private static final String BASE = PostgresDePrueba.baseMigrada();

    private static UUID negocio() {
        return EscenarioDeApi.crearNegocioActivo(BASE, "N %s".formatted(UUID.randomUUID().toString().substring(0, 6)));
    }

    private static UUID producto(UUID negocio) {
        UUID id = UUID.randomUUID();
        EscenarioDeApi.ejecutar(BASE, "INSERT INTO catalogo.producto (id, negocio_id, nombre, creado_en) VALUES ('%s', '%s', 'P', now())".formatted(id, negocio));
        return id;
    }

    private static String insertarArticulo(UUID negocio, UUID producto, String sku, String precio, String stock, String reservado) {
        return """
                INSERT INTO catalogo.articulo (id, negocio_id, producto_id, sku, sku_clave, nombre_articulo, precio_lista, stock, stock_reservado, unidad_venta, creado_en, actualizado_en)
                VALUES (gen_random_uuid(), '%s', '%s', '%s', '%s', 'A', %s, %s, %s, 'pieza', now(), now())
                """.formatted(negocio, producto, sku, sku.toLowerCase(java.util.Locale.ROOT), precio, stock, reservado);
    }

    private static void rechaza(String mensaje, String... sentencias) {
        assertThatThrownBy(() -> EscenarioDeApi.ejecutar(BASE, sentencias)).hasMessageContaining(mensaje);
    }

    @Test
    void p27_sobre_una_v3_con_productos_los_conserva_en_borrador_y_deja_la_base_lista() {
        String conDatos = PostgresDePrueba.crearBaseVacia();
        Flyway.configure().dataSource(PostgresDePrueba.url(conDatos), PostgresDePrueba.MIGRADOR, PostgresDePrueba.CONTRASENA)
                .schemas("catalogo").defaultSchema("catalogo").locations("classpath:db/migration").target("3").load().migrate();
        UUID negocio = UUID.randomUUID();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        EscenarioDeApi.ejecutar(conDatos, """
                INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, creado_en)
                VALUES ('%s', gen_random_uuid(), 'Con datos', now())
                """.formatted(negocio), """
                INSERT INTO catalogo.producto (id, negocio_id, nombre, descripcion, creado_en)
                VALUES ('%s', '%s', 'Refresco', 'Frío', now()), ('%s', '%s', 'Galletas', NULL, now())
                """.formatted(a, negocio, b, negocio));
        String antes = String.join("|", EscenarioDeApi.textos(conDatos,
                "SELECT id || ':' || negocio_id || ':' || nombre || ':' || coalesce(descripcion, '-') || ':' || estado FROM catalogo.producto ORDER BY id"));

        PostgresDePrueba.migrar(conDatos);

        assertThat(String.join("|", EscenarioDeApi.textos(conDatos,
                "SELECT id || ':' || negocio_id || ':' || nombre || ':' || coalesce(descripcion, '-') || ':' || estado FROM catalogo.producto ORDER BY id")))
                .as("los productos de la V3 siguen igual").isEqualTo(antes);
        assertThat(EscenarioDeApi.textos(conDatos, "SELECT DISTINCT estado || '/' || version FROM catalogo.producto")).containsExactly("BORRADOR/0");
        assertThat(EscenarioDeApi.contar(conDatos, "SELECT count(*) FROM catalogo.articulo")).isZero();
        assertThat(EscenarioDeApi.contar(conDatos, "SELECT count(*) FROM catalogo.limite_de_plan_negocio")).isZero();
        assertThat(EscenarioDeApi.textos(conDatos, "SELECT version FROM catalogo.flyway_schema_history WHERE success AND version IS NOT NULL ORDER BY installed_rank"))
                .containsExactly("1", "2", "3", "4", "5", "6", "7");
        // Migrar otra vez no hace nada.
        assertThat(Flyway.configure().dataSource(PostgresDePrueba.url(conDatos), PostgresDePrueba.MIGRADOR, PostgresDePrueba.CONTRASENA)
                .schemas("catalogo").defaultSchema("catalogo").locations("classpath:db/migration").load().migrate().migrationsExecuted).isZero();
    }

    @Test
    void p27_un_producto_viejo_con_otro_estado_o_una_categoria_inexistente_se_normaliza_a_borrador() {
        String conDatos = PostgresDePrueba.crearBaseVacia();
        Flyway.configure().dataSource(PostgresDePrueba.url(conDatos), PostgresDePrueba.MIGRADOR, PostgresDePrueba.CONTRASENA)
                .schemas("catalogo").defaultSchema("catalogo").locations("classpath:db/migration").target("3").load().migrate();
        UUID negocio = UUID.randomUUID();
        EscenarioDeApi.ejecutar(conDatos, """
                INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, creado_en)
                VALUES ('%s', gen_random_uuid(), 'Raro', now())
                """.formatted(negocio), """
                INSERT INTO catalogo.producto (id, negocio_id, nombre, estado, peso_kg, alto_cm, ancho_cm, largo_cm, categoria_id, creado_en)
                VALUES (gen_random_uuid(), '%s', 'Publicado de antes', 'ACTIVO', 1, 1, 1, 1, gen_random_uuid(), now())
                """.formatted(negocio));
        PostgresDePrueba.migrar(conDatos);
        assertThat(EscenarioDeApi.textos(conDatos, "SELECT estado || '/' || coalesce(categoria_id::text, 'sin') FROM catalogo.producto"))
                .containsExactly("BORRADOR/sin");
    }

    @Test
    void el_dinero_y_el_stock_tienen_su_check_en_la_base() {
        UUID n = negocio();
        UUID p = producto(n);
        rechaza("chk_articulo_precio", insertarArticulo(n, p, "A1", "0", "1", "0"));
        rechaza("chk_articulo_precio", insertarArticulo(n, p, "A2", "-5", "1", "0"));
        rechaza("chk_articulo_stock", insertarArticulo(n, p, "A3", "5", "-1", "0"));
        rechaza("unidades reservadas", insertarArticulo(n, p, "A4", "5", "1", "-1"));
        rechaza("numeric field overflow", insertarArticulo(n, p, "A5", "99999999999", "1", "0"));
        rechaza("unidades reservadas", insertarArticulo(n, p, "A6", "5", "5", "2"));
        EscenarioDeApi.ejecutar(BASE, insertarArticulo(n, p, "OK", "0.01", "0", "0"));
        // El precio con 3 decimales se redondea a la escala de la columna: la aplicación nunca llega ahí, pero la base no guarda más.
        EscenarioDeApi.ejecutar(BASE, insertarArticulo(n, p, "OK2", "1.239", "3", "0"));
        assertThat(EscenarioDeApi.textos(BASE, "SELECT precio_lista::text FROM catalogo.articulo WHERE sku = 'OK2'")).containsExactly("1.24");
        // Costo negativo, moneda libre, stock reservado mayor al stock al actualizar.
        rechaza("chk_articulo_costo", "UPDATE catalogo.articulo SET costo = -1 WHERE sku = 'OK'");
        rechaza("chk_articulo_moneda", "UPDATE catalogo.articulo SET moneda = 'USD' WHERE sku = 'OK'");
        rechaza("chk_articulo_stock", "SELECT set_config('app.servicio', 'true', false); UPDATE catalogo.articulo SET stock_reservado = 9 WHERE sku = 'OK2'");
        rechaza("chk_articulo_stock", "UPDATE catalogo.articulo SET stock = -1 WHERE sku = 'OK2'");
        EscenarioDeApi.ejecutar(BASE, "UPDATE catalogo.articulo SET costo = 0 WHERE sku = 'OK'");
    }

    @Test
    void el_sku_es_unico_por_negocio_sin_distinguir_mayusculas_y_el_articulo_es_del_mismo_negocio_que_su_producto() {
        UUID a = negocio();
        UUID b = negocio();
        UUID pa = producto(a);
        UUID pb = producto(b);
        EscenarioDeApi.ejecutar(BASE, insertarArticulo(a, pa, "Sku-1", "5", "1", "0"), insertarArticulo(b, pb, "Sku-1", "5", "1", "0"));
        rechaza("uq_articulo_sku", insertarArticulo(a, pa, "SKU-1", "5", "1", "0"));
        // Un artículo no puede colgar de un producto de otro negocio.
        rechaza("fk_articulo_producto", insertarArticulo(a, pb, "OTRO", "5", "1", "0"));
        // Ni un valor de atributo de un artículo o producto ajeno.
        rechaza("chk_articulo_sku", insertarArticulo(a, pa, "", "5", "1", "0"));
        rechaza("chk_articulo_sku", insertarArticulo(a, pa, "x".repeat(65), "5", "1", "0"));
    }

    @Test
    void la_base_vigila_los_estados_y_que_agotado_siga_al_stock() {
        UUID n = negocio();
        UUID p = producto(n);
        // Publicar sin un artículo con stock no pasa, aunque la ficha esté completa.
        EscenarioDeApi.ejecutar(BASE, "UPDATE catalogo.producto SET peso_kg = 1, alto_cm = 1, ancho_cm = 1, largo_cm = 1, categoria_id = (SELECT id FROM catalogo.categoria WHERE nombre = 'Abarrotes') WHERE id = '%s'".formatted(p));
        rechaza("necesita algun articulo con stock", "UPDATE catalogo.producto SET estado = 'ACTIVO' WHERE id = '%s'".formatted(p));
        EscenarioDeApi.ejecutar(BASE, insertarArticulo(n, p, "S1", "5", "2", "0"));
        rechaza("Transicion", "UPDATE catalogo.producto SET estado = 'PAUSADO' WHERE id = '%s'".formatted(p));
        rechaza("Transicion", "UPDATE catalogo.producto SET estado = 'AGOTADO' WHERE id = '%s'".formatted(p));
        EscenarioDeApi.ejecutar(BASE, "UPDATE catalogo.producto SET estado = 'ACTIVO' WHERE id = '%s'".formatted(p));
        rechaza("con stock no esta AGOTADO", "UPDATE catalogo.producto SET estado = 'AGOTADO' WHERE id = '%s'".formatted(p));
        rechaza("Transicion", "UPDATE catalogo.producto SET estado = 'BORRADOR' WHERE id = '%s'".formatted(p));
        EscenarioDeApi.ejecutar(BASE, "UPDATE catalogo.articulo SET stock = 0 WHERE producto_id = '%s'".formatted(p),
                "UPDATE catalogo.producto SET estado = 'AGOTADO' WHERE id = '%s'".formatted(p));
        rechaza("necesita algun articulo con stock", "UPDATE catalogo.producto SET estado = 'ACTIVO' WHERE id = '%s'".formatted(p));
        EscenarioDeApi.ejecutar(BASE, "UPDATE catalogo.producto SET estado = 'PAUSADO' WHERE id = '%s'".formatted(p));
        rechaza("Transicion", "UPDATE catalogo.producto SET estado = 'BORRADOR' WHERE id = '%s'".formatted(p));
        // Identidad inmutable.
        rechaza("no cambia de identificador", "UPDATE catalogo.producto SET negocio_id = '%s' WHERE id = '%s'".formatted(negocio(), p));
        rechaza("no cambia de identificador", "UPDATE catalogo.articulo SET negocio_id = '%s' WHERE producto_id = '%s'".formatted(negocio(), p));
        // Un producto nuevo solo nace en BORRADOR.
        rechaza("nace en BORRADOR", "INSERT INTO catalogo.producto (id, negocio_id, nombre, estado, creado_en) VALUES (gen_random_uuid(), '%s', 'X', 'PAUSADO', now())".formatted(n));
    }

    @Test
    void la_aplicacion_no_puede_borrar_ni_ver_ni_escribir_fuera_de_su_negocio_ni_escribir_limites_sin_ser_admin() throws SQLException {
        UUID a = negocio();
        UUID b = negocio();
        UUID pa = producto(a);
        UUID pb = producto(b);
        EscenarioDeApi.ejecutar(BASE, insertarArticulo(a, pa, "DA", "5", "1", "0"), insertarArticulo(b, pb, "DB", "5", "1", "0"));
        try (Connection c = PostgresDePrueba.aplicacion(BASE); Statement s = c.createStatement()) {
            c.setAutoCommit(false);
            fijar(c, "app.negocio_id", a.toString());
            var r = s.executeQuery("SELECT string_agg(sku, ',') FROM catalogo.articulo");
            r.next();
            assertThat(r.getString(1)).isEqualTo("DA");
            r = s.executeQuery("SELECT count(*) FROM catalogo.limite_de_plan_negocio");
            r.next();
            assertThat(r.getInt(1)).as("solo ve el plan de su negocio").isEqualTo(1);
            for (String sql : List.of("DELETE FROM catalogo.articulo", "TRUNCATE catalogo.articulo", "DELETE FROM catalogo.valor_atributo",
                    "DELETE FROM catalogo.limite_de_plan_negocio", "DELETE FROM catalogo.producto")) {
                assertThatThrownBy(() -> s.execute(sql)).as(sql).isInstanceOf(SQLException.class)
                        .satisfies(e -> assertThat(((SQLException) e).getSQLState()).isEqualTo("42501"));
                c.rollback();
                fijar(c, "app.negocio_id", a.toString());
            }
            // Actualizar los artículos de otro negocio no toca nada (la RLS los esconde).
            assertThat(s.executeUpdate("UPDATE catalogo.articulo SET stock = 99 WHERE sku = 'DB'")).isZero();
            assertThatThrownBy(() -> s.execute(insertarArticulo(b, pb, "COLADO", "5", "1", "0"))).isInstanceOf(SQLException.class);
            c.rollback();
            // Los límites: el dueño (sin admin) no los cambia ni los inserta.
            fijar(c, "app.negocio_id", a.toString());
            assertThat(s.executeUpdate("UPDATE catalogo.limite_de_plan_negocio SET max_productos = 99999 WHERE negocio_id = '%s'".formatted(a))).isZero();
            EscenarioDeApi.ejecutar(BASE, "DELETE FROM catalogo.limite_de_plan_negocio WHERE negocio_id = '%s'".formatted(a));
            assertThatThrownBy(() -> s.execute("INSERT INTO catalogo.limite_de_plan_negocio (negocio_id, creado_en, actualizado_en) VALUES ('%s', now(), now())".formatted(a)))
                    .isInstanceOf(SQLException.class).hasMessageContaining("row-level security");
            c.rollback();
            // Con admin sobre ESE negocio sí; sobre otro no.
            fijar(c, "app.negocio_id", a.toString());
            fijar(c, "app.admin", "true");
            assertThat(s.executeUpdate("INSERT INTO catalogo.limite_de_plan_negocio (negocio_id, creado_en, actualizado_en) VALUES ('%s', now(), now())".formatted(a))).isEqualTo(1);
            assertThatThrownBy(() -> s.execute("INSERT INTO catalogo.limite_de_plan_negocio (negocio_id, creado_en, actualizado_en) VALUES ('%s', now(), now())".formatted(b)))
                    .isInstanceOf(SQLException.class);
            c.rollback();
        }
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.articulo WHERE stock = 99")).isZero();
    }

    @Test
    void h3_nan_no_es_un_precio_ni_un_costo_aunque_postgresql_diga_que_nan_es_mayor_que_cero() {
        UUID n = negocio();
        UUID p = producto(n);
        rechaza("chk_articulo_precio", insertarArticulo(n, p, "NAN-1", "'NaN'::numeric", "1", "0"));
        EscenarioDeApi.ejecutar(BASE, insertarArticulo(n, p, "NAN-OK", "5", "1", "0"));
        rechaza("chk_articulo_precio", "UPDATE catalogo.articulo SET precio_lista = 'NaN' WHERE sku = 'NAN-OK'");
        rechaza("chk_articulo_costo", "UPDATE catalogo.articulo SET costo = 'NaN' WHERE sku = 'NAN-OK'");
        rechaza("numeric field overflow", "UPDATE catalogo.articulo SET precio_lista = 'Infinity' WHERE sku = 'NAN-OK'");
        assertThat(EscenarioDeApi.textos(BASE, "SELECT precio_lista::text FROM catalogo.articulo WHERE sku = 'NAN-OK'")).containsExactly("5.00");
    }

    @Test
    void h4_la_aplicacion_no_puede_actualizar_stock_reservado_ni_por_sql_pero_si_el_resto() throws SQLException {
        UUID n = negocio();
        UUID p = producto(n);
        EscenarioDeApi.ejecutar(BASE, insertarArticulo(n, p, "RES-1", "5", "4", "0"));
        // Quien reserva es el servicio de reservas (V7: con la marca app.servicio); aquí el superusuario la fija.
        EscenarioDeApi.ejecutar(BASE, "SELECT set_config('app.servicio', 'true', false); UPDATE catalogo.articulo SET stock_reservado = 2 WHERE sku = 'RES-1'");
        try (Connection c = PostgresDePrueba.aplicacion(BASE); Statement s = c.createStatement()) {
            c.setAutoCommit(false);
            fijar(c, "app.negocio_id", n.toString());
            for (String sql : List.of("UPDATE catalogo.articulo SET stock_reservado = 0 WHERE sku = 'RES-1'",
                    "UPDATE catalogo.articulo SET stock_reservado = stock_reservado + 1 WHERE sku = 'RES-1'",
                    "UPDATE catalogo.articulo SET stock = 3, stock_reservado = 0 WHERE sku = 'RES-1'")) {
                assertThatThrownBy(() -> s.executeUpdate(sql)).as(sql).isInstanceOf(SQLException.class)
                        .satisfies(e -> assertThat(((SQLException) e).getSQLState()).isEqualTo("23514"))
                        .hasMessageContaining("Lo reservado solo lo mueve el servicio de reservas");
                c.rollback();
                fijar(c, "app.negocio_id", n.toString());
            }
            // Cambiar el stock, el precio o el nombre sí se puede.
            assertThat(s.executeUpdate("UPDATE catalogo.articulo SET stock = 3, precio_lista = 6, nombre_articulo = 'Otro' WHERE sku = 'RES-1'")).isEqualTo(1);
            // Y reservar más de lo que hay lo sigue impidiendo el CHECK para quien sí puede escribir esa columna.
            c.rollback();
        }
        rechaza("chk_articulo_stock", "SELECT set_config('app.servicio', 'true', false); UPDATE catalogo.articulo SET stock_reservado = 9 WHERE sku = 'RES-1'");
        assertThat(EscenarioDeApi.textos(BASE, "SELECT stock || '/' || stock_reservado FROM catalogo.articulo WHERE sku = 'RES-1'")).containsExactly("4/2");
    }

    @Test
    void h5_si_un_articulo_se_queda_sin_stock_por_sql_el_producto_publicado_pasa_a_agotado_y_vuelve_con_stock() {
        UUID n = negocio();
        UUID p = producto(n);
        EscenarioDeApi.ejecutar(BASE, "UPDATE catalogo.producto SET peso_kg = 1, alto_cm = 1, ancho_cm = 1, largo_cm = 1, categoria_id = (SELECT id FROM catalogo.categoria WHERE nombre = 'Abarrotes') WHERE id = '%s'".formatted(p),
                insertarArticulo(n, p, "DISP-1", "5", "2", "0"), insertarArticulo(n, p, "DISP-2", "5", "1", "0"),
                "UPDATE catalogo.producto SET estado = 'ACTIVO' WHERE id = '%s'".formatted(p));
        String estado = "SELECT estado FROM catalogo.producto WHERE id = '%s'".formatted(p);
        // Con otro artículo que sí tiene stock, sigue ACTIVO.
        EscenarioDeApi.ejecutar(BASE, "UPDATE catalogo.articulo SET stock = 0 WHERE sku = 'DISP-1'");
        assertThat(EscenarioDeApi.textos(BASE, estado)).containsExactly("ACTIVO");
        // Sin ninguno: AGOTADO, sin que nadie pase por el dominio.
        EscenarioDeApi.ejecutar(BASE, "UPDATE catalogo.articulo SET stock = 0 WHERE sku = 'DISP-2'");
        assertThat(EscenarioDeApi.textos(BASE, estado)).containsExactly("AGOTADO");
        // Vuelve el stock: ACTIVO. Un artículo nuevo con stock también lo devuelve.
        EscenarioDeApi.ejecutar(BASE, "UPDATE catalogo.articulo SET stock = 4 WHERE sku = 'DISP-1'");
        assertThat(EscenarioDeApi.textos(BASE, estado)).containsExactly("ACTIVO");
        EscenarioDeApi.ejecutar(BASE, "UPDATE catalogo.articulo SET stock = 0 WHERE sku = 'DISP-1'");
        assertThat(EscenarioDeApi.textos(BASE, estado)).containsExactly("AGOTADO");
        EscenarioDeApi.ejecutar(BASE, insertarArticulo(n, p, "DISP-3", "5", "7", "0"));
        assertThat(EscenarioDeApi.textos(BASE, estado)).containsExactly("ACTIVO");
        // Un pausado no se toca (lo decide quien lo pausó) y un borrador tampoco.
        EscenarioDeApi.ejecutar(BASE, "UPDATE catalogo.producto SET estado = 'PAUSADO' WHERE id = '%s'".formatted(p),
                "UPDATE catalogo.articulo SET stock = 0 WHERE producto_id = '%s'".formatted(p));
        assertThat(EscenarioDeApi.textos(BASE, estado)).containsExactly("PAUSADO");
        UUID borrador = producto(n);
        EscenarioDeApi.ejecutar(BASE, insertarArticulo(n, borrador, "DISP-4", "5", "0", "0"));
        assertThat(EscenarioDeApi.textos(BASE, "SELECT estado FROM catalogo.producto WHERE id = '%s'".formatted(borrador))).containsExactly("BORRADOR");
    }

    private static void fijar(Connection c, String nombre, String valor) throws SQLException {
        try (var s = c.prepareStatement("SELECT set_config(?, ?, true)")) {
            s.setString(1, nombre);
            s.setString(2, valor);
            s.execute();
        }
    }
}
