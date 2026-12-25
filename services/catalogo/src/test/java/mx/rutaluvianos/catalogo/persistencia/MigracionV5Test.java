package mx.rutaluvianos.catalogo.persistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;

/**
 * F23 y F24: la migración V5 (fotos) sobre una base con productos de antes, y lo que la BASE hace cumplir por sí sola: el orden
 * único por producto, una sola principal, el orden 1..n sin huecos al confirmar, el tope de 5, las rutas con forma fija y el
 * aislamiento por negocio con el rol de la aplicación (sin pasar por ningún código de la aplicación).
 */
class MigracionV5Test {

    private static final String BASE = PostgresDePrueba.baseMigrada();

    private static UUID negocio() {
        return EscenarioDeApi.crearNegocioActivo(BASE, "N %s".formatted(UUID.randomUUID().toString().substring(0, 6)));
    }

    private static UUID producto(UUID negocio) {
        UUID id = UUID.randomUUID();
        EscenarioDeApi.ejecutar(BASE, "INSERT INTO catalogo.producto (id, negocio_id, nombre, creado_en) VALUES ('%s', '%s', 'P', now())"
                .formatted(id, negocio));
        return id;
    }

    private static String foto(UUID negocio, UUID producto, UUID id, int orden, boolean principal) {
        return """
                INSERT INTO catalogo.imagen_producto (id, negocio_id, producto_id, orden, principal, ruta_200, ruta_600, ruta_1200,
                    bytes_200, bytes_600, bytes_1200, creado_en, actualizado_en)
                VALUES ('%1$s', '%2$s', '%3$s', %4$d, %5$s, '%2$s/%1$s_200.webp', '%2$s/%1$s_600.webp', '%2$s/%1$s_1200.webp',
                    10, 20, 30, now(), now())
                """.formatted(id, negocio, producto, orden, principal);
    }

    /** Ejecuta todo en UNA transacción (las comprobaciones diferidas corren al confirmar). */
    private static void enTransaccion(String... sentencias) {
        try (Connection c = PostgresDePrueba.superusuario(BASE)) {
            c.setAutoCommit(false);
            try (Statement s = c.createStatement()) {
                for (String sentencia : sentencias) {
                    s.execute(sentencia);
                }
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void rechaza(String mensaje, String... sentencias) {
        assertThatThrownBy(() -> enTransaccion(sentencias)).hasMessageContaining(mensaje);
    }

    @Test
    void f23_sobre_una_v4_con_productos_los_conserva_y_crea_la_tabla_con_rls_forzada() {
        String conDatos = PostgresDePrueba.crearBaseVacia();
        Flyway.configure().dataSource(PostgresDePrueba.url(conDatos), PostgresDePrueba.MIGRADOR, PostgresDePrueba.CONTRASENA)
                .schemas("catalogo").defaultSchema("catalogo").locations("classpath:db/migration").target("4").load().migrate();
        UUID negocio = UUID.randomUUID();
        EscenarioDeApi.ejecutar(conDatos, """
                INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, creado_en)
                VALUES ('%s', gen_random_uuid(), 'Con datos', now())
                """.formatted(negocio), """
                INSERT INTO catalogo.producto (id, negocio_id, nombre, descripcion, creado_en)
                VALUES (gen_random_uuid(), '%s', 'Refresco', 'Frío', now()), (gen_random_uuid(), '%s', 'Galletas', NULL, now())
                """.formatted(negocio, negocio));
        String antes = String.join("|", EscenarioDeApi.textos(conDatos,
                "SELECT id || ':' || nombre || ':' || estado || ':' || version FROM catalogo.producto ORDER BY id"));

        PostgresDePrueba.migrar(conDatos);

        assertThat(String.join("|", EscenarioDeApi.textos(conDatos,
                "SELECT id || ':' || nombre || ':' || estado || ':' || version FROM catalogo.producto ORDER BY id")))
                .as("los productos de la V4 no cambian").isEqualTo(antes);
        assertThat(EscenarioDeApi.contar(conDatos, "SELECT count(*) FROM catalogo.imagen_producto")).isZero();
        assertThat(EscenarioDeApi.textos(conDatos, """
                SELECT relrowsecurity::text || '/' || relforcerowsecurity::text FROM pg_class WHERE oid = 'catalogo.imagen_producto'::regclass
                """)).containsExactly("true/true");
        assertThat(EscenarioDeApi.textos(conDatos, "SELECT polname FROM pg_policy WHERE polrelid = 'catalogo.imagen_producto'::regclass ORDER BY 1"))
                .containsExactly("aislamiento_por_negocio", "lectura_publica");
        assertThat(EscenarioDeApi.textos(conDatos, "SELECT version FROM catalogo.flyway_schema_history WHERE success AND version IS NOT NULL ORDER BY installed_rank"))
                .containsExactly("1", "2", "3", "4", "5", "6", "7");
        assertThat(Flyway.configure().dataSource(PostgresDePrueba.url(conDatos), PostgresDePrueba.MIGRADOR, PostgresDePrueba.CONTRASENA)
                .schemas("catalogo").defaultSchema("catalogo").locations("classpath:db/migration").load().migrate().migrationsExecuted).isZero();
    }

    @Test
    void f24_la_base_hace_cumplir_orden_unico_una_sola_principal_y_orden_sin_huecos() {
        UUID n = negocio();
        UUID p = producto(n);
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        enTransaccion(foto(n, p, a, 1, true), foto(n, p, b, 2, false));
        // Dos fotos con el mismo orden.
        rechaza("uq_imagen_producto_orden", foto(n, p, UUID.randomUUID(), 2, false));
        // Dos principales (índice único parcial, inmediato).
        rechaza("uq_imagen_principal", foto(n, p, UUID.randomUUID(), 3, true));
        // Hueco en el orden: se detecta al confirmar.
        rechaza("numeradas de 1 a n", foto(n, p, UUID.randomUUID(), 4, false));
        // Sin principal al confirmar.
        rechaza("exactamente una principal", "UPDATE catalogo.imagen_producto SET principal = false WHERE id = '%s'".formatted(a));
        rechaza("exactamente una principal", "DELETE FROM catalogo.imagen_producto WHERE id = '%s'".formatted(a));
        // Orden fuera de 1..5 y un sexto elemento.
        UUID c = UUID.randomUUID();
        UUID d = UUID.randomUUID();
        UUID e = UUID.randomUUID();
        enTransaccion(foto(n, p, c, 3, false), foto(n, p, d, 4, false), foto(n, p, e, 5, false));
        rechaza("chk_imagen_orden", foto(n, p, UUID.randomUUID(), 6, false));
        rechaza("chk_imagen_orden", "UPDATE catalogo.imagen_producto SET orden = 0 WHERE id = '%s'".formatted(e));
        // Reordenar en una transacción pasa por duplicados intermedios: el orden único es diferible.
        enTransaccion("SET CONSTRAINTS catalogo.uq_imagen_producto_orden DEFERRED",
                "UPDATE catalogo.imagen_producto SET orden = 6 - orden WHERE producto_id = '%s'".formatted(p));
        assertThat(EscenarioDeApi.textos(BASE, "SELECT id::text FROM catalogo.imagen_producto WHERE producto_id = '%s' ORDER BY orden".formatted(p)))
                .containsExactly(e.toString(), d.toString(), c.toString(), b.toString(), a.toString());
        // Borrar todas deja al producto sin fotos y sin exigir principal.
        enTransaccion("DELETE FROM catalogo.imagen_producto WHERE producto_id = '%s'".formatted(p));
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.imagen_producto WHERE producto_id = '%s'".formatted(p))).isZero();
    }

    @Test
    void f24_las_rutas_tienen_forma_fija_y_los_archivos_de_una_foto_no_cambian() {
        UUID n = negocio();
        UUID p = producto(n);
        UUID otro = producto(negocio());
        UUID a = UUID.randomUUID();
        enTransaccion(foto(n, p, a, 1, true));
        rechaza("chk_imagen_rutas", foto(n, p, UUID.randomUUID(), 2, false).replace("_200.webp", "/../../etc/passwd"));
        rechaza("chk_imagen_rutas", foto(n, p, UUID.randomUUID(), 2, false).replace(n.toString() + "/", "otro/"));
        rechaza("chk_imagen_bytes", foto(n, p, UUID.randomUUID(), 2, false).replace("10, 20, 30", "0, 20, 30"));
        rechaza("no cambia", "UPDATE catalogo.imagen_producto SET ruta_200 = ruta_600 WHERE id = '%s'".formatted(a));
        rechaza("no cambia", "UPDATE catalogo.imagen_producto SET bytes_200 = 99 WHERE id = '%s'".formatted(a));
        rechaza("no cambia", "UPDATE catalogo.imagen_producto SET producto_id = '%s' WHERE id = '%s'".formatted(otro, a));
        // Un producto de otro negocio no puede tener la foto de este: la llave compuesta lo impide.
        rechaza("fk_imagen_producto", foto(n, otro, UUID.randomUUID(), 1, true));
    }

    private static List<String> ids(Connection c, String sql) throws SQLException {
        List<String> filas = new ArrayList<>();
        try (Statement s = c.createStatement(); ResultSet r = s.executeQuery(sql)) {
            while (r.next()) {
                filas.add(r.getString(1));
            }
        }
        return filas;
    }

    private static void fijar(Connection c, String variable, String valor) throws SQLException {
        try (PreparedStatement s = c.prepareStatement("SELECT set_config(?, ?, true)")) {
            s.setString(1, variable);
            s.setString(2, valor);
            s.execute();
        }
    }

    @Test
    void f24_con_el_rol_de_la_aplicacion_un_negocio_no_ve_cuenta_cambia_ni_borra_las_fotos_de_otro() throws SQLException {
        UUID a = negocio();
        UUID b = negocio();
        UUID pa = producto(a);
        UUID pb = producto(b);
        UUID fa = UUID.randomUUID();
        UUID fb = UUID.randomUUID();
        enTransaccion(foto(a, pa, fa, 1, true), foto(b, pb, fb, 1, true));
        try (Connection c = PostgresDePrueba.aplicacion(BASE)) {
            c.setAutoCommit(false);
            // Sin negocio activo: nada.
            assertThat(ids(c, "SELECT count(*) FROM catalogo.imagen_producto")).containsExactly("0");
            fijar(c, "app.negocio_id", b.toString());
            // Como B: solo las suyas, y contar da lo suyo.
            assertThat(ids(c, "SELECT id FROM catalogo.imagen_producto")).containsExactly(fb.toString());
            assertThat(ids(c, "SELECT count(*) FROM catalogo.imagen_producto")).containsExactly("1");
            assertThat(ids(c, "SELECT id FROM catalogo.imagen_producto WHERE producto_id = '%s'".formatted(pa))).isEmpty();
            try (Statement s = c.createStatement()) {
                assertThat(s.executeUpdate("UPDATE catalogo.imagen_producto SET orden = 2 WHERE id = '%s'".formatted(fa))).isZero();
                assertThat(s.executeUpdate("DELETE FROM catalogo.imagen_producto WHERE id = '%s'".formatted(fa))).isZero();
                // No se puede ESCRIBIR una foto en el negocio ajeno.
                assertThatThrownBy(() -> s.execute(foto(a, pa, UUID.randomUUID(), 2, false))).hasMessageContaining("row-level security");
                // Ni tocar lo que no es columna actualizable.
            }
            c.rollback();
            c.setAutoCommit(false);
            fijar(c, "app.negocio_id", a.toString());
            try (Statement s = c.createStatement()) {
                assertThatThrownBy(() -> s.execute("UPDATE catalogo.imagen_producto SET ruta_200 = 'x' WHERE id = '%s'".formatted(fa)))
                        .hasMessageContaining("permission denied");
            }
            c.rollback();
        }
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.imagen_producto WHERE id IN ('%s', '%s')".formatted(fa, fb))).isEqualTo(2);
    }

    @Test
    void la_lectura_publica_solo_existe_con_la_marca_y_solo_de_lo_publicado() throws SQLException {
        UUID activo = negocio();
        UUID p = producto(activo);
        UUID f = UUID.randomUUID();
        enTransaccion(foto(activo, p, f, 1, true));
        try (Connection c = PostgresDePrueba.aplicacion(BASE)) {
            c.setAutoCommit(false);
            assertThat(ids(c, "SELECT id FROM catalogo.imagen_producto")).isEmpty();
            fijar(c, "app.publico", "true");
            // El producto sigue en BORRADOR: ni él ni sus fotos son públicos.
            assertThat(ids(c, "SELECT id FROM catalogo.producto")).isEmpty();
            assertThat(ids(c, "SELECT id FROM catalogo.imagen_producto")).isEmpty();
            c.rollback();
        }
        EscenarioDeApi.ejecutar(BASE, "SET session_replication_role = replica",
                """
                UPDATE catalogo.producto SET estado = 'ACTIVO', peso_kg = 1, alto_cm = 1, ancho_cm = 1, largo_cm = 1,
                    categoria_id = (SELECT id FROM catalogo.categoria WHERE nombre = 'Abarrotes') WHERE id = '%s'
                """.formatted(p));
        try (Connection c = PostgresDePrueba.aplicacion(BASE)) {
            c.setAutoCommit(false);
            assertThat(ids(c, "SELECT id FROM catalogo.imagen_producto")).as("sin la marca no hay lectura pública").isEmpty();
            fijar(c, "app.publico", "true");
            assertThat(ids(c, "SELECT id FROM catalogo.imagen_producto")).containsExactly(f.toString());
            assertThat(ids(c, "SELECT id FROM catalogo.producto")).containsExactly(p.toString());
            // La marca solo da lectura.
            try (Statement s = c.createStatement()) {
                assertThat(s.executeUpdate("DELETE FROM catalogo.imagen_producto WHERE id = '%s'".formatted(f))).isZero();
            }
            c.rollback();
        }
    }
}
