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

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;

/**
 * El aislamiento por negocio a nivel de la base (docs/84 C24, AGENTS.md regla 4): con el rol de la aplicación, y SIN
 * ningún {@code WHERE negocio_id}, solo se ven las filas del negocio activo de la transacción; sin negocio activo no
 * se ve nada; no se puede escribir en otro negocio; y el valor no se queda pegado a la conexión del pool.
 */
class AislamientoRlsTest {

    private static final UUID NEGOCIO_A = UUID.randomUUID();
    private static final UUID NEGOCIO_B = UUID.randomUUID();
    private static final UUID A1 = UUID.randomUUID();
    private static final UUID A2 = UUID.randomUUID();
    private static final UUID B1 = UUID.randomUUID();

    private static String base;

    @BeforeAll
    static void prepararDosNegociosReales() throws SQLException {
        base = PostgresDePrueba.baseMigrada();
        try (Connection c = PostgresDePrueba.superusuario(base); Statement s = c.createStatement()) {
            s.execute("""
                    INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, creado_en) VALUES
                    ('%s', gen_random_uuid(), 'Abarrotes A', now()), ('%s', gen_random_uuid(), 'Abarrotes B', now())
                    """.formatted(NEGOCIO_A, NEGOCIO_B));
            s.execute("""
                    INSERT INTO catalogo.producto (id, negocio_id, nombre, creado_en) VALUES
                    ('%s', '%s', 'Refresco A1', now()), ('%s', '%s', 'Galletas A2', now()), ('%s', '%s', 'Tortillas B1', now())
                    """.formatted(A1, NEGOCIO_A, A2, NEGOCIO_A, B1, NEGOCIO_B));
        }
    }

    /** Fija el negocio activo SOLO para la transacción en curso (como hace la aplicación). */
    private static void fijarNegocio(Connection c, Object valor) throws SQLException {
        try (PreparedStatement s = c.prepareStatement("SELECT set_config('app.negocio_id', ?, true)")) {
            s.setString(1, valor == null ? null : valor.toString());
            s.execute();
        }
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

    @Test
    void sin_variable_de_sesion_la_consulta_devuelve_cero_filas() throws SQLException {
        try (Connection c = PostgresDePrueba.aplicacion(base)) {
            assertThat(ids(c, "SELECT id FROM catalogo.producto")).isEmpty();
            assertThat(ids(c, "SELECT id FROM catalogo.negocio")).isEmpty();
        }
    }

    @Test
    void con_variable_vacia_tampoco_se_ve_nada() throws SQLException {
        try (Connection c = PostgresDePrueba.aplicacion(base)) {
            c.setAutoCommit(false);
            fijarNegocio(c, "");
            assertThat(ids(c, "SELECT id FROM catalogo.producto")).isEmpty();
            c.rollback();
        }
    }

    @Test
    void sin_where_solo_devuelve_las_filas_del_negocio_activo() throws SQLException {
        try (Connection c = PostgresDePrueba.aplicacion(base)) {
            c.setAutoCommit(false);
            fijarNegocio(c, NEGOCIO_A);
            assertThat(ids(c, "SELECT id FROM catalogo.producto")).containsExactlyInAnyOrder(A1.toString(), A2.toString());
            assertThat(ids(c, "SELECT id FROM catalogo.negocio")).containsExactly(NEGOCIO_A.toString());
            c.commit();
            fijarNegocio(c, NEGOCIO_B);
            assertThat(ids(c, "SELECT id FROM catalogo.producto")).containsExactly(B1.toString());
            assertThat(ids(c, "SELECT id FROM catalogo.negocio")).containsExactly(NEGOCIO_B.toString());
            c.commit();
        }
    }

    @Test
    void pedir_a_proposito_las_filas_de_otro_negocio_devuelve_cero() throws SQLException {
        try (Connection c = PostgresDePrueba.aplicacion(base)) {
            c.setAutoCommit(false);
            fijarNegocio(c, NEGOCIO_A);
            assertThat(ids(c, "SELECT id FROM catalogo.producto WHERE negocio_id = '%s'".formatted(NEGOCIO_B))).isEmpty();
            assertThat(ids(c, "SELECT id FROM catalogo.producto WHERE id = '%s'".formatted(B1))).isEmpty();
            assertThat(ids(c, "SELECT id FROM catalogo.producto WHERE negocio_id = '%s' OR true".formatted(NEGOCIO_B)))
                    .containsExactlyInAnyOrder(A1.toString(), A2.toString());
            c.rollback();
        }
    }

    @Test
    void no_se_puede_escribir_un_producto_en_otro_negocio() throws SQLException {
        try (Connection c = PostgresDePrueba.aplicacion(base)) {
            c.setAutoCommit(false);
            fijarNegocio(c, NEGOCIO_A);
            try (Statement s = c.createStatement()) {
                assertThatThrownBy(() -> s.execute("""
                        INSERT INTO catalogo.producto (id, negocio_id, nombre, creado_en)
                        VALUES (gen_random_uuid(), '%s', 'Colado', now())
                        """.formatted(NEGOCIO_B)))
                        .isInstanceOf(SQLException.class)
                        .satisfies(e -> assertThat(((SQLException) e).getSQLState()).isEqualTo("42501"));
            }
            c.rollback();
        }
        try (Connection c = PostgresDePrueba.aplicacion(base)) {
            c.setAutoCommit(false);
            // Sin negocio activo tampoco se puede escribir en ninguno.
            try (Statement s = c.createStatement()) {
                assertThatThrownBy(() -> s.execute("""
                        INSERT INTO catalogo.producto (id, negocio_id, nombre, creado_en)
                        VALUES (gen_random_uuid(), '%s', 'Sin contexto', now())
                        """.formatted(NEGOCIO_A))).isInstanceOf(SQLException.class);
            }
            c.rollback();
        }
    }

    @Test
    void con_el_negocio_activo_si_se_puede_escribir_en_el_propio() throws SQLException {
        UUID nuevo = UUID.randomUUID();
        try (Connection c = PostgresDePrueba.aplicacion(base)) {
            c.setAutoCommit(false);
            fijarNegocio(c, NEGOCIO_B);
            try (Statement s = c.createStatement()) {
                s.execute("""
                        INSERT INTO catalogo.producto (id, negocio_id, nombre, creado_en)
                        VALUES ('%s', '%s', 'Propio', now())
                        """.formatted(nuevo, NEGOCIO_B));
            }
            assertThat(ids(c, "SELECT id FROM catalogo.producto WHERE id = '%s'".formatted(nuevo))).hasSize(1);
            c.rollback();
        }
    }

    @Test
    void un_valor_que_no_es_uuid_falla_cerrado() throws SQLException {
        try (Connection c = PostgresDePrueba.aplicacion(base)) {
            c.setAutoCommit(false);
            fijarNegocio(c, "no-es-un-uuid' OR '1'='1");
            assertThatThrownBy(() -> ids(c, "SELECT id FROM catalogo.producto"))
                    .isInstanceOf(SQLException.class)
                    .satisfies(e -> assertThat(((SQLException) e).getSQLState()).isEqualTo("22P02"));
            c.rollback();
        }
    }

    @Test
    void ni_el_dueno_de_las_tablas_se_salta_la_rls_porque_esta_forzada() throws SQLException {
        try (Connection c = PostgresDePrueba.migrador(base)) {
            assertThat(ids(c, "SELECT rolsuper::text FROM pg_roles WHERE rolname = current_user")).containsExactly("false");
            // Es el dueño y sin FORCE vería las tres filas: con FORCE, sin negocio activo no ve nada.
            assertThat(ids(c, "SELECT id FROM catalogo.producto")).isEmpty();
            c.setAutoCommit(false);
            fijarNegocio(c, NEGOCIO_A);
            assertThat(ids(c, "SELECT id FROM catalogo.producto")).containsExactlyInAnyOrder(A1.toString(), A2.toString());
            c.rollback();
        }
    }

    @Test
    void la_variable_no_se_filtra_a_la_peticion_siguiente_aunque_comparta_conexion_del_pool() throws SQLException {
        HikariConfig configuracion = new HikariConfig();
        configuracion.setJdbcUrl(PostgresDePrueba.url(base));
        configuracion.setUsername(PostgresDePrueba.APLICACION);
        configuracion.setPassword(PostgresDePrueba.CONTRASENA);
        configuracion.setMaximumPoolSize(1);
        try (HikariDataSource pool = new HikariDataSource(configuracion)) {
            String procesoDeLaPrimera;
            try (Connection c = pool.getConnection()) {
                procesoDeLaPrimera = ids(c, "SELECT pg_backend_pid()::text").getFirst();
                c.setAutoCommit(false);
                fijarNegocio(c, NEGOCIO_A);
                assertThat(ids(c, "SELECT id FROM catalogo.producto")).hasSize(2);
                c.commit();
            }
            try (Connection c = pool.getConnection()) {
                // Misma conexión física del pool: la petición de otro negocio NO hereda al negocio A.
                assertThat(ids(c, "SELECT pg_backend_pid()::text").getFirst()).isEqualTo(procesoDeLaPrimera);
                assertThat(ids(c, "SELECT coalesce(current_setting('app.negocio_id', true), '')")).containsExactly("");
                assertThat(ids(c, "SELECT id FROM catalogo.producto")).isEmpty();
            }
            // También si la transacción se revirtió.
            try (Connection c = pool.getConnection()) {
                c.setAutoCommit(false);
                fijarNegocio(c, NEGOCIO_B);
                c.rollback();
            }
            try (Connection c = pool.getConnection()) {
                assertThat(ids(c, "SELECT coalesce(current_setting('app.negocio_id', true), '')")).containsExactly("");
                assertThat(ids(c, "SELECT id FROM catalogo.producto")).isEmpty();
            }
        }
    }

    @Test
    void la_aplicacion_no_puede_borrar_ni_actualizar_productos_ni_tocar_el_negocio() throws SQLException {
        try (Connection c = PostgresDePrueba.aplicacion(base); Statement s = c.createStatement()) {
            c.setAutoCommit(false);
            fijarNegocio(c, NEGOCIO_A);
            for (String sql : List.of(
                    "DELETE FROM catalogo.producto",
                    "UPDATE catalogo.producto SET nombre = 'x'",
                    "TRUNCATE catalogo.producto",
                    "INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, creado_en) VALUES (gen_random_uuid(), gen_random_uuid(), 'x', now())",
                    "UPDATE catalogo.negocio SET nombre_comercial = 'x'",
                    "DELETE FROM catalogo.negocio")) {
                assertThatThrownBy(() -> s.execute(sql)).as(sql)
                        .isInstanceOf(SQLException.class)
                        .satisfies(e -> assertThat(((SQLException) e).getSQLState()).isEqualTo("42501"));
                c.rollback();
                fijarNegocio(c, NEGOCIO_A);
            }
            c.rollback();
        }
    }

    @Test
    void la_aplicacion_solo_agrega_a_la_auditoria_y_no_la_puede_leer() throws SQLException {
        try (Connection c = PostgresDePrueba.aplicacion(base); Statement s = c.createStatement()) {
            s.execute("""
                    INSERT INTO catalogo.auditoria (id, accion, entidad, resultado, origen, creado_en)
                    VALUES (gen_random_uuid(), 'PRUEBA', 'producto', 'ok', 'web', now())
                    """);
            assertThatThrownBy(() -> s.executeQuery("SELECT * FROM catalogo.auditoria"))
                    .isInstanceOf(SQLException.class)
                    .satisfies(e -> assertThat(((SQLException) e).getSQLState()).isEqualTo("42501"));
        }
    }

    @Test
    void la_auditoria_es_inmutable_incluso_para_el_superusuario() throws SQLException {
        try (Connection c = PostgresDePrueba.superusuario(base); Statement s = c.createStatement()) {
            s.execute("""
                    INSERT INTO catalogo.auditoria (id, accion, entidad, resultado, origen, creado_en)
                    VALUES (gen_random_uuid(), 'INMUTABLE', 'producto', 'ok', 'web', now())
                    """);
            for (String sql : List.of("UPDATE catalogo.auditoria SET accion = 'x'", "DELETE FROM catalogo.auditoria",
                    "TRUNCATE catalogo.auditoria")) {
                assertThatThrownBy(() -> s.execute(sql)).as(sql)
                        .isInstanceOf(SQLException.class).hasMessageContaining("inmutable");
            }
        }
    }
}
