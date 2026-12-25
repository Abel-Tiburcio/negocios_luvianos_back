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
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;

/**
 * La migración V1 «desde cero» (docs/84 §3 y §9 paso 1): qué tablas deja, con qué columnas, con la RLS activada Y
 * forzada, quién es dueño de qué y qué puede hacer el rol de la aplicación. Cada comprobación lee el catálogo de
 * PostgreSQL: si alguien quita el FORCE, la política o un privilegio de la migración, una de estas falla.
 */
class MigracionV1Test {

    private static String base;

    @BeforeAll
    static void migrarDesdeCero() {
        base = PostgresDePrueba.baseMigrada();
    }

    private static List<String> columna(String sql, Object... parametros) throws SQLException {
        List<String> filas = new ArrayList<>();
        try (Connection c = PostgresDePrueba.superusuario(base); PreparedStatement s = c.prepareStatement(sql)) {
            for (int i = 0; i < parametros.length; i++) {
                s.setObject(i + 1, parametros[i]);
            }
            try (ResultSet r = s.executeQuery()) {
                while (r.next()) {
                    filas.add(r.getString(1));
                }
            }
        }
        return filas;
    }

    @Test
    void la_migracion_desde_cero_crea_el_esquema_y_las_tablas() throws SQLException {
        // V1: negocio, producto, auditoria. V2 (paso 2) agrega las dos tablas globales de categorias.
        assertThat(columna("SELECT tablename FROM pg_tables WHERE schemaname = 'catalogo'"))
                .containsExactlyInAnyOrder("negocio", "producto", "auditoria", "categoria", "atributo_categoria",
                        "sucursal", "negocio_categoria_autorizada", "articulo", "valor_atributo", "limite_de_plan_negocio", "imagen_producto",
                        "reserva_stock", "flyway_schema_history");
        assertThat(columna("SELECT version FROM catalogo.flyway_schema_history WHERE success AND version IS NOT NULL ORDER BY installed_rank"))
                .containsExactly("1", "2", "3", "4", "5", "6", "7");
    }

    @Test
    void migrar_otra_vez_no_hace_nada_y_flyway_valida() {
        Flyway flyway = Flyway.configure()
                .dataSource(PostgresDePrueba.url(base), PostgresDePrueba.MIGRADOR, PostgresDePrueba.CONTRASENA)
                .schemas("catalogo").defaultSchema("catalogo")
                .locations("classpath:db/migration").load();
        assertThat(flyway.migrate().migrationsExecuted).isZero();
        flyway.validate();
    }

    @Test
    void toda_tabla_de_datos_tiene_la_rls_activada_y_forzada() throws SQLException {
        for (String tabla : List.of("negocio", "producto", "auditoria", "categoria", "atributo_categoria", "sucursal",
                "negocio_categoria_autorizada")) {
            assertThat(columna("""
                    SELECT relrowsecurity::text || '/' || relforcerowsecurity::text FROM pg_class
                    WHERE oid = ('catalogo.' || ?)::regclass
                    """, tabla))
                    .as("RLS activada/forzada de %s", tabla)
                    .containsExactly("true/true");
        }
    }

    @Test
    void cada_tabla_con_negocio_id_tiene_su_politica_por_negocio_activo() throws SQLException {
        assertThat(columna("""
                SELECT tablename || ':' || cmd FROM pg_policies WHERE schemaname = 'catalogo' ORDER BY 1
                """)).containsExactlyInAnyOrder("atributo_categoria:INSERT", "atributo_categoria:SELECT", "atributo_categoria:UPDATE",
                "auditoria:INSERT", "categoria:INSERT", "categoria:SELECT", "categoria:UPDATE", "negocio:ALL", "negocio:SELECT",
                "negocio:SELECT", "negocio:SELECT", "negocio_categoria_autorizada:INSERT",
                "negocio_categoria_autorizada:SELECT", "negocio_categoria_autorizada:SELECT", "producto:ALL",
                "sucursal:ALL", "sucursal:SELECT", "articulo:ALL", "valor_atributo:ALL", "limite_de_plan_negocio:SELECT",
                "limite_de_plan_negocio:INSERT", "limite_de_plan_negocio:UPDATE",
                // V5: las fotos y la lectura pública (solo con la marca publico_activo()) de producto y artículo.
                "imagen_producto:ALL", "imagen_producto:SELECT", "producto:SELECT", "articulo:SELECT",
                // V6: la lectura pública (solo con la marca) de los valores de atributo y de la sucursal activa.
                "valor_atributo:SELECT", "sucursal:SELECT",
                // V7: el modo servicio (reservas): lectura de negocio, producto y artículo; escritura de producto y artículo;
                // y las tres de la reserva.
                "negocio:SELECT", "producto:SELECT", "producto:UPDATE", "articulo:SELECT", "articulo:UPDATE",
                "reserva_stock:SELECT", "reserva_stock:INSERT", "reserva_stock:UPDATE");
        assertThat(columna("""
                SELECT qual FROM pg_policies WHERE schemaname = 'catalogo' AND tablename = 'producto'
                AND policyname = 'aislamiento_por_negocio'
                """).getFirst()).contains("negocio_activo()").contains("negocio_id");
        assertThat(columna("""
                SELECT with_check FROM pg_policies WHERE schemaname = 'catalogo' AND tablename = 'producto'
                AND policyname = 'aislamiento_por_negocio'
                """).getFirst()).contains("negocio_activo()");
        // Las tablas de datos del negocio llevan negocio_id (la auditoría y el propio negocio por su id).
        assertThat(columna("""
                SELECT column_name FROM information_schema.columns
                WHERE table_schema = 'catalogo' AND table_name = 'producto' AND column_name = 'negocio_id'
                """)).hasSize(1);
    }

    @Test
    void el_rol_de_la_aplicacion_no_salta_la_rls_ni_es_superusuario_ni_entra_solo() throws SQLException {
        assertThat(columna("""
                SELECT rolsuper::text || '/' || rolbypassrls::text || '/' || rolcanlogin::text
                FROM pg_roles WHERE rolname = 'catalogo_aplicacion'
                """)).containsExactly("false/false/false");
        // El usuario concreto con el que corren las pruebas (miembro del grupo) tampoco.
        assertThat(columna("""
                SELECT rolsuper::text || '/' || rolbypassrls::text FROM pg_roles WHERE rolname = ?
                """, PostgresDePrueba.APLICACION)).containsExactly("false/false");
    }

    @Test
    void las_tablas_son_del_migrador_y_ninguna_del_rol_de_la_aplicacion() throws SQLException {
        assertThat(columna("""
                SELECT DISTINCT tableowner FROM pg_tables WHERE schemaname = 'catalogo'
                """)).containsExactly(PostgresDePrueba.MIGRADOR);
    }

    @Test
    void privilegios_minimos_de_la_aplicacion() throws SQLException {
        assertThat(columna("""
                SELECT table_name || ':' || privilege_type FROM information_schema.role_table_grants
                WHERE grantee = 'catalogo_aplicacion' AND table_schema = 'catalogo' ORDER BY 1
                """)).containsExactlyInAnyOrder("atributo_categoria:INSERT", "atributo_categoria:SELECT", "atributo_categoria:UPDATE",
                "auditoria:INSERT", "categoria:INSERT", "categoria:SELECT", "categoria:UPDATE",
                "negocio:INSERT", "negocio:SELECT", "negocio:UPDATE", "negocio_categoria_autorizada:INSERT",
                "negocio_categoria_autorizada:SELECT", "producto:INSERT", "producto:SELECT", "producto:UPDATE", "sucursal:INSERT",
                "sucursal:SELECT", "sucursal:UPDATE", "articulo:INSERT", "articulo:SELECT",
                "valor_atributo:INSERT", "valor_atributo:SELECT", "valor_atributo:UPDATE", "limite_de_plan_negocio:INSERT",
                "limite_de_plan_negocio:SELECT", "limite_de_plan_negocio:UPDATE", "imagen_producto:SELECT",
                "imagen_producto:INSERT", "imagen_producto:DELETE",
                // V7: la reserva se lee y se agrega (su UPDATE es por columna: solo estado y actualizado_en); nunca DELETE.
                "reserva_stock:SELECT", "reserva_stock:INSERT");
    }

    @Test
    void no_hay_columnas_de_punto_flotante_el_dinero_y_las_medidas_son_decimales() throws SQLException {
        assertThat(columna("""
                SELECT table_name || '.' || column_name FROM information_schema.columns
                WHERE table_schema = 'catalogo' AND data_type IN ('real', 'double precision')
                """)).isEmpty();
        assertThat(columna("""
                SELECT data_type FROM information_schema.columns
                WHERE table_schema = 'catalogo' AND table_name = 'producto' AND column_name = 'peso_kg'
                """)).containsExactly("numeric");
    }

    @Test
    void la_auditoria_tiene_el_mismo_formato_que_la_de_identidad() throws SQLException {
        assertThat(columna("""
                SELECT column_name || ':' || data_type FROM information_schema.columns
                WHERE table_schema = 'catalogo' AND table_name = 'auditoria' ORDER BY ordinal_position
                """)).containsExactly("id:uuid", "usuario_id:uuid", "accion:text", "entidad:text", "entidad_id:uuid",
                "negocio_id:uuid", "permiso_tipo:text", "permiso_ref:text", "resultado:text", "origen:text",
                "ip:inet", "user_agent:text", "datos_antes:jsonb", "datos_despues:jsonb",
                "creado_en:timestamp with time zone");
    }

    @Test
    void los_estados_y_el_producto_publicable_se_vigilan_en_la_base() throws SQLException {
        UUID negocio = UUID.randomUUID();
        try (Connection c = PostgresDePrueba.superusuario(base); Statement s = c.createStatement()) {
            s.execute("""
                    INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, creado_en)
                    VALUES ('%s', gen_random_uuid(), 'Tienda', now()), (gen_random_uuid(), gen_random_uuid(), 'Tienda', now())
                    """.formatted(negocio));
            // Dos negocios con el MISMO nombre se permiten (decisión 219).
            ResultSet repetidos = s.executeQuery("SELECT count(*) FROM catalogo.negocio WHERE nombre_comercial = 'Tienda'");
            repetidos.next();
            assertThat(repetidos.getInt(1)).isEqualTo(2);
            // Los CHECK de la V1 se prueban solos: sin los disparadores (que desde la V4 se les adelantan).
            s.execute("SET session_replication_role = replica");
            assertThatThrownBy(() -> s.execute("""
                    INSERT INTO catalogo.producto (id, negocio_id, nombre, estado, creado_en)
                    VALUES (gen_random_uuid(), '%s', 'X', 'INVENTADO', now())
                    """.formatted(negocio))).isInstanceOf(SQLException.class).hasMessageContaining("chk_producto_estado");
            assertThatThrownBy(() -> s.execute("""
                    INSERT INTO catalogo.producto (id, negocio_id, nombre, estado, creado_en)
                    VALUES (gen_random_uuid(), '%s', 'X', 'ACTIVO', now())
                    """.formatted(negocio))).isInstanceOf(SQLException.class).hasMessageContaining("chk_producto_publicable");
            assertThatThrownBy(() -> s.execute("""
                    INSERT INTO catalogo.producto (id, negocio_id, nombre, peso_kg, creado_en)
                    VALUES (gen_random_uuid(), '%s', 'X', -1, now())
                    """.formatted(negocio))).isInstanceOf(SQLException.class).hasMessageContaining("chk_producto_medidas");
        }
    }

    @Test
    void la_migracion_se_niega_si_el_rol_de_la_aplicacion_ya_existe_con_bypassrls() throws SQLException {
        String otraBase = PostgresDePrueba.crearBaseVacia();
        try (Connection c = PostgresDePrueba.superusuario("postgres"); Statement s = c.createStatement()) {
            s.execute("ALTER ROLE catalogo_aplicacion BYPASSRLS");
            try {
                assertThatThrownBy(() -> PostgresDePrueba.migrar(otraBase))
                        .isInstanceOf(FlywayException.class)
                        .hasMessageContaining("BYPASSRLS");
            } finally {
                s.execute("ALTER ROLE catalogo_aplicacion NOBYPASSRLS");
            }
        }
        // Con el rol corregido, la misma base migra bien.
        PostgresDePrueba.migrar(otraBase);
    }
}
