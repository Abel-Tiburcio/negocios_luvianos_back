package mx.rutaluvianos.catalogo.persistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;

/**
 * La V3 (docs/84 §3; docs/87 N27 y las reglas que la base defiende sola): migra sobre V1+V2 con datos sin tocarlos, el
 * disparador vigila los pasos del negocio y quién los da, los CHECK cierran lo que el dominio ya valida, y la RLS de las
 * tablas nuevas deja ver y escribir solo lo documentado. Todo con el rol de la aplicación (sin BYPASSRLS).
 */
class MigracionV3Test {

    private static final UUID DUENA = UUID.randomUUID();
    private static final UUID OTRA = UUID.randomUUID();
    private static final UUID BORRADOR = UUID.randomUUID();
    private static final UUID ACTIVO = UUID.randomUUID();
    private static final UUID SUSPENDIDO = UUID.randomUUID();
    private static final UUID DE_OTRA = UUID.randomUUID();
    private static final UUID CATEGORIA_ABIERTA = UUID.randomUUID();
    private static final UUID CATEGORIA_CERRADA = UUID.randomUUID();

    private static String base;

    @BeforeAll
    static void preparar() throws SQLException {
        base = PostgresDePrueba.baseMigrada();
        try (Connection c = PostgresDePrueba.superusuario(base); Statement s = c.createStatement()) {
            s.execute("""
                    INSERT INTO catalogo.categoria (id, padre_id, nombre, nombre_normalizado, estado_apertura, creado_en, actualizado_en)
                    VALUES ('%s', NULL, 'Prueba abierta v3', 'prueba abierta v3', 'ABIERTA', now(), now()),
                           ('%s', NULL, 'Prueba cerrada v3', 'prueba cerrada v3', 'CERRADA', now(), now())
                    """.formatted(CATEGORIA_ABIERTA, CATEGORIA_CERRADA));
            // Los estados ACTIVO y SUSPENDIDO no se pueden crear con el disparador: se siembran sin disparadores.
            s.execute("SET session_replication_role = replica");
            s.execute("""
                    INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, estado, telefono,
                        categoria_principal_id, motivo_suspension, creado_en) VALUES
                    ('%s', '%s', 'Borrador', 'BORRADOR', NULL, NULL, NULL, now()),
                    ('%s', '%s', 'Activo', 'ACTIVO', '2321234567', '%s', NULL, now()),
                    ('%s', '%s', 'Suspendido', 'SUSPENDIDO', '2321234567', '%s', 'quejas', now()),
                    ('%s', '%s', 'De otra', 'ACTIVO', '2329999999', '%s', NULL, now())
                    """.formatted(BORRADOR, DUENA, ACTIVO, DUENA, CATEGORIA_ABIERTA, SUSPENDIDO, DUENA, CATEGORIA_ABIERTA,
                    DE_OTRA, OTRA, CATEGORIA_ABIERTA));
            s.execute("""
                    INSERT INTO catalogo.sucursal (id, negocio_id, direccion, lat, lng, horario, creado_en, actualizado_en)
                    SELECT gen_random_uuid(), id, 'Calle 1', 19.4326, -99.1332,
                           '[{"dia":"LUNES","abre":"08:00","cierra":"20:00"}]'::jsonb, now(), now()
                    FROM catalogo.negocio WHERE id IN ('%s', '%s', '%s')
                    """.formatted(ACTIVO, SUSPENDIDO, DE_OTRA));
            s.execute("SET session_replication_role = origin");
        }
    }

    // ---------------------------------------------------------------- ayudas

    /** Corre las sentencias con el rol de la aplicación, con estas variables de sesión locales, y SIEMPRE deshace. */
    private static List<String> correr(Map<String, String> contexto, String... sentencias) throws SQLException {
        try (Connection c = PostgresDePrueba.aplicacion(base)) {
            c.setAutoCommit(false);
            try {
                for (Map.Entry<String, String> variable : contexto.entrySet()) {
                    try (PreparedStatement s = c.prepareStatement("SELECT set_config(?, ?, true)")) {
                        s.setString(1, variable.getKey());
                        s.setString(2, variable.getValue());
                        s.execute();
                    }
                }
                List<String> filas = new ArrayList<>();
                for (int i = 0; i < sentencias.length; i++) {
                    try (Statement s = c.createStatement()) {
                        boolean hayResultado = s.execute(sentencias[i]);
                        if (i == sentencias.length - 1) {
                            if (hayResultado) {
                                try (ResultSet r = s.getResultSet()) {
                                    while (r.next()) {
                                        filas.add(r.getString(1));
                                    }
                                }
                            } else {
                                filas.add("filas:%d".formatted(s.getUpdateCount()));
                            }
                        }
                    }
                }
                return filas;
            } finally {
                c.rollback();
            }
        }
    }

    private static Map<String, String> contexto(String... paresClaveValor) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < paresClaveValor.length; i += 2) {
            m.put(paresClaveValor[i], paresClaveValor[i + 1]);
        }
        return m;
    }

    private static Map<String, String> enNegocio(UUID id) {
        return contexto("app.negocio_id", id.toString());
    }

    private static Map<String, String> comoAdmin() {
        return contexto("app.admin", "true");
    }

    private static Map<String, String> comoAdminEnNegocio(UUID id) {
        return contexto("app.admin", "true", "app.negocio_id", id.toString());
    }

    private static void debeFallar(String estadoSql, Map<String, String> contexto, String... sentencias) {
        assertThatThrownBy(() -> correr(contexto, sentencias)).isInstanceOf(SQLException.class)
                .satisfies(e -> assertThat(((SQLException) e).getSQLState()).as(String.valueOf(e.getMessage())).isEqualTo(estadoSql));
    }

    private static final String CHECK = "23514";
    private static final String UNICO = "23505";
    private static final String SIN_PERMISO = "42501";

    // ---------------------------------------------------------------- N27

    @Test
    void n27_la_v3_sobre_una_v1_y_v2_con_productos_y_categorias_no_los_cambia() {
        String conDatos = PostgresDePrueba.crearBaseVacia();
        Flyway.configure().dataSource(PostgresDePrueba.url(conDatos), PostgresDePrueba.MIGRADOR, PostgresDePrueba.CONTRASENA)
                .schemas("catalogo").defaultSchema("catalogo").locations("classpath:db/migration").target("2").load().migrate();
        UUID negocio = UUID.randomUUID();
        EscenarioDeApi.ejecutar(conDatos, """
                INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, creado_en)
                VALUES ('%s', gen_random_uuid(), 'Abarrotes Doña Mary', now())
                """.formatted(negocio), """
                INSERT INTO catalogo.producto (id, negocio_id, nombre, creado_en)
                VALUES (gen_random_uuid(), '%s', 'Refresco', now()), (gen_random_uuid(), '%s', 'Galletas', now())
                """.formatted(negocio, negocio), """
                UPDATE catalogo.categoria SET estado_apertura = 'CERRADA' WHERE nombre = 'Hogar'
                """);
        String antes = String.join("\n", EscenarioDeApi.textos(conDatos, """
                SELECT 'n:' || id || ':' || nombre_comercial || ':' || estado FROM catalogo.negocio
                UNION ALL SELECT 'p:' || id || ':' || negocio_id || ':' || nombre FROM catalogo.producto
                UNION ALL SELECT 'c:' || id || ':' || nombre || ':' || estado_apertura FROM catalogo.categoria ORDER BY 1
                """));
        assertThat(EscenarioDeApi.textos(conDatos, "SELECT to_regclass('catalogo.sucursal')::text")).containsExactly((String) null);

        PostgresDePrueba.migrar(conDatos);

        String despues = String.join("\n", EscenarioDeApi.textos(conDatos, """
                SELECT 'n:' || id || ':' || nombre_comercial || ':' || estado FROM catalogo.negocio
                UNION ALL SELECT 'p:' || id || ':' || negocio_id || ':' || nombre FROM catalogo.producto
                UNION ALL SELECT 'c:' || id || ':' || nombre || ':' || estado_apertura FROM catalogo.categoria ORDER BY 1
                """));
        assertThat(despues).as("productos, categorias y el negocio quedan igual").isEqualTo(antes);
        assertThat(EscenarioDeApi.contar(conDatos, "SELECT count(*) FROM catalogo.producto")).isEqualTo(2);
        assertThat(EscenarioDeApi.textos(conDatos, "SELECT version FROM catalogo.flyway_schema_history WHERE success AND version IS NOT NULL ORDER BY installed_rank"))
                .containsExactly("1", "2", "3", "4", "5", "6", "7");
        assertThat(EscenarioDeApi.textos(conDatos, "SELECT version::text FROM catalogo.negocio")).containsExactly("0");
        assertThat(Flyway.configure().dataSource(PostgresDePrueba.url(conDatos), PostgresDePrueba.MIGRADOR, PostgresDePrueba.CONTRASENA)
                .schemas("catalogo").defaultSchema("catalogo").locations("classpath:db/migration").load().migrate().migrationsExecuted).isZero();
    }

    // ---------------------------------------------------------------- disparador de estados

    @Test
    void un_negocio_nuevo_solo_nace_en_borrador() {
        UUID id = UUID.randomUUID();
        debeFallar(CHECK, enNegocio(id), """
                INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, estado, creado_en)
                VALUES ('%s', gen_random_uuid(), 'Nacido activo', 'ACTIVO', now())
                """.formatted(id));
    }

    @Test
    void la_aplicacion_crea_su_negocio_en_borrador_si_fija_el_id_nuevo_como_negocio_activo() throws SQLException {
        UUID id = UUID.randomUUID();
        assertThat(correr(enNegocio(id), """
                INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, creado_en)
                VALUES ('%s', gen_random_uuid(), 'Nuevo', now())
                """.formatted(id))).containsExactly("filas:1");
    }

    @Test
    void crear_un_negocio_sin_fijar_su_id_o_con_el_de_otro_negocio_lo_rechaza_la_rls() {
        UUID id = UUID.randomUUID();
        String insertar = """
                INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, creado_en)
                VALUES ('%s', gen_random_uuid(), 'Colado', now())
                """.formatted(id);
        debeFallar(SIN_PERMISO, contexto(), insertar);
        debeFallar(SIN_PERMISO, enNegocio(DE_OTRA), insertar);
        debeFallar(SIN_PERMISO, comoAdmin(), insertar);
        debeFallar(SIN_PERMISO, contexto("app.dueno_id", DUENA.toString()), insertar);
    }

    @Test
    void borrador_a_activo_directo_no_existe_ni_siendo_admin() {
        debeFallar(CHECK, comoAdminEnNegocio(BORRADOR), "UPDATE catalogo.negocio SET estado = 'ACTIVO' WHERE id = '%s'".formatted(BORRADOR));
    }

    @Test
    void pedir_revision_sin_datos_completos_lo_rechaza_la_base() {
        debeFallar(CHECK, enNegocio(BORRADOR), "UPDATE catalogo.negocio SET estado = 'EN_REVISION' WHERE id = '%s'".formatted(BORRADOR));
    }

    @Test
    void pedir_revision_con_datos_completos_funciona_sin_ser_admin() throws SQLException {
        UUID id = UUID.randomUUID();
        assertThat(correr(enNegocio(id), """
                INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, telefono, categoria_principal_id, creado_en)
                VALUES ('%s', gen_random_uuid(), 'Completo', '2321234567', '%s', now())
                """.formatted(id, CATEGORIA_ABIERTA), """
                INSERT INTO catalogo.sucursal (id, negocio_id, direccion, lat, lng, horario, creado_en, actualizado_en)
                VALUES (gen_random_uuid(), '%s', 'Calle 1', 19.4, -99.1, '[{"dia":"LUNES","abre":"08:00","cierra":"20:00"}]', now(), now())
                """.formatted(id), "UPDATE catalogo.negocio SET estado = 'EN_REVISION' WHERE id = '%s'".formatted(id)))
                .containsExactly("filas:1");
    }

    private static final String HORARIO_BUENO = "'[{\"dia\":\"LUNES\",\"abre\":\"08:00\",\"cierra\":\"20:00\"}]'::jsonb";

    /** Un intento de pedir revision con TODO completo salvo lo que se cambie; debe fallar con CHECK. */
    private static void pedirRevisionDebeFallar(String queFalta, String telefono, String categoria, String domicilio,
            String horario, String activa) {
        UUID id = UUID.randomUUID();
        String negocio = """
                INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, telefono, categoria_principal_id, creado_en)
                VALUES ('%s', gen_random_uuid(), 'Incompleto', %s, %s, now())
                """.formatted(id, telefono, categoria);
        String sucursal = """
                INSERT INTO catalogo.sucursal (id, negocio_id, direccion, lat, lng, horario, activa, creado_en, actualizado_en)
                VALUES (gen_random_uuid(), '%s', %s, %s, %s, now(), now())
                """.formatted(id, domicilio, horario, activa);
        assertThatCode(() -> debeFallar(CHECK, enNegocio(id), negocio, sucursal,
                "UPDATE catalogo.negocio SET estado = 'EN_REVISION' WHERE id = '%s'".formatted(id)))
                .as(queFalta).doesNotThrowAnyException();
    }

    @Test
    void pedir_revision_exige_horario_domicilio_telefono_categoria_y_sucursal_activa_uno_por_uno() {
        String categoria = "'%s'".formatted(CATEGORIA_ABIERTA);
        String domicilio = "'Calle 1', 19.4, -99.1";
        pedirRevisionDebeFallar("sin horario", "'2321234567'", categoria, domicilio, "NULL", "true");
        pedirRevisionDebeFallar("sin domicilio", "'2321234567'", categoria, "NULL, NULL, NULL", HORARIO_BUENO, "true");
        pedirRevisionDebeFallar("sin telefono", "NULL", categoria, domicilio, HORARIO_BUENO, "true");
        pedirRevisionDebeFallar("sin categoria", "'2321234567'", "NULL", domicilio, HORARIO_BUENO, "true");
        pedirRevisionDebeFallar("sucursal inactiva", "'2321234567'", categoria, domicilio, HORARIO_BUENO, "false");
    }

    @Test
    void aprobar_rechazar_suspender_y_reactivar_exigen_admin_en_la_base() throws SQLException {
        UUID id = UUID.randomUUID();
        String preparar = """
                INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, telefono, categoria_principal_id, creado_en)
                VALUES ('%s', gen_random_uuid(), 'Completo', '2321234567', '%s', now())
                """.formatted(id, CATEGORIA_ABIERTA);
        String sucursal = """
                INSERT INTO catalogo.sucursal (id, negocio_id, direccion, lat, lng, horario, creado_en, actualizado_en)
                VALUES (gen_random_uuid(), '%s', 'Calle 1', 19.4, -99.1, '[{"dia":"LUNES","abre":"08:00","cierra":"20:00"}]', now(), now())
                """.formatted(id);
        String revision = "UPDATE catalogo.negocio SET estado = 'EN_REVISION' WHERE id = '%s'".formatted(id);
        // Sin admin: aprobar y rechazar fallan.
        debeFallar(CHECK, enNegocio(id), preparar, sucursal, revision,
                "UPDATE catalogo.negocio SET estado = 'ACTIVO' WHERE id = '%s'".formatted(id));
        debeFallar(CHECK, enNegocio(id), preparar, sucursal, revision,
                "UPDATE catalogo.negocio SET estado = 'BORRADOR', motivo_rechazo = 'x' WHERE id = '%s'".formatted(id));
        // Con admin: aprobar funciona.
        assertThat(correr(comoAdminEnNegocio(id), preparar, sucursal, revision,
                "UPDATE catalogo.negocio SET estado = 'ACTIVO' WHERE id = '%s'".formatted(id))).containsExactly("filas:1");
        // Suspender y reactivar, solo admin.
        debeFallar(CHECK, enNegocio(ACTIVO),
                "UPDATE catalogo.negocio SET estado = 'SUSPENDIDO', motivo_suspension = 'x' WHERE id = '%s'".formatted(ACTIVO));
        assertThat(correr(comoAdminEnNegocio(ACTIVO),
                "UPDATE catalogo.negocio SET estado = 'SUSPENDIDO', motivo_suspension = 'quejas' WHERE id = '%s'".formatted(ACTIVO)))
                .containsExactly("filas:1");
        debeFallar(CHECK, enNegocio(SUSPENDIDO),
                "UPDATE catalogo.negocio SET estado = 'ACTIVO', motivo_suspension = NULL WHERE id = '%s'".formatted(SUSPENDIDO));
        assertThat(correr(comoAdminEnNegocio(SUSPENDIDO),
                "UPDATE catalogo.negocio SET estado = 'ACTIVO', motivo_suspension = NULL WHERE id = '%s'".formatted(SUSPENDIDO)))
                .containsExactly("filas:1");
    }

    @Test
    void un_activo_que_cambia_domicilio_puede_volver_a_revision_sin_ser_admin() throws SQLException {
        assertThat(correr(enNegocio(ACTIVO), "UPDATE catalogo.negocio SET estado = 'EN_REVISION' WHERE id = '%s'".formatted(ACTIVO)))
                .containsExactly("filas:1");
    }

    @Test
    void desde_en_revision_o_borrador_no_se_suspende_ni_aunque_sea_admin() throws SQLException {
        UUID enRevision = UUID.randomUUID();
        try (Connection c = PostgresDePrueba.superusuario(base); Statement st = c.createStatement()) {
            st.execute("SET session_replication_role = replica");
            st.execute("""
                    INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, estado, telefono, categoria_principal_id, creado_en)
                    VALUES ('%s', '%s', 'En revision', 'EN_REVISION', '2321234567', '%s', now())
                    """.formatted(enRevision, DUENA, CATEGORIA_ABIERTA));
            st.execute("""
                    INSERT INTO catalogo.sucursal (id, negocio_id, direccion, lat, lng, horario, creado_en, actualizado_en)
                    VALUES (gen_random_uuid(), '%s', 'Calle 1', 19.4, -99.1, '[{"dia":"LUNES","abre":"08:00","cierra":"20:00"}]'::jsonb, now(), now())
                    """.formatted(enRevision));
            st.execute("SET session_replication_role = origin");
        }
        try {
            debeFallar(CHECK, comoAdminEnNegocio(enRevision),
                    "UPDATE catalogo.negocio SET estado = 'SUSPENDIDO', motivo_suspension = 'x' WHERE id = '%s'".formatted(enRevision));
            debeFallar(CHECK, comoAdminEnNegocio(BORRADOR),
                    "UPDATE catalogo.negocio SET estado = 'SUSPENDIDO', motivo_suspension = 'x' WHERE id = '%s'".formatted(BORRADOR));
            debeFallar(CHECK, comoAdminEnNegocio(enRevision),
                    "UPDATE catalogo.negocio SET estado = 'REACTIVADO' WHERE id = '%s'".formatted(enRevision));
        } finally {
            // La prueba deja la base como la encontró: las demás cuentan filas.
            try (Connection c = PostgresDePrueba.superusuario(base); Statement st = c.createStatement()) {
                st.execute("DELETE FROM catalogo.sucursal WHERE negocio_id = '%s'".formatted(enRevision));
                st.execute("DELETE FROM catalogo.negocio WHERE id = '%s'".formatted(enRevision));
            }
        }
    }

    @Test
    void las_transiciones_imposibles_fallan_aunque_sea_admin() {
        for (String[] paso : new String[][] {{"SUSPENDIDO", "EN_REVISION"}, {"ACTIVO", "BORRADOR"}, {"SUSPENDIDO", "BORRADOR"}}) {
            UUID origen = paso[0].equals("SUSPENDIDO") ? SUSPENDIDO : ACTIVO;
            debeFallar(CHECK, comoAdminEnNegocio(origen),
                    "UPDATE catalogo.negocio SET estado = '%s', motivo_suspension = NULL WHERE id = '%s'".formatted(paso[1], origen));
        }
    }

    @Test
    void ni_el_id_ni_la_duena_ni_la_fecha_de_creacion_cambian() {
        debeFallar(CHECK, enNegocio(BORRADOR),
                "UPDATE catalogo.negocio SET id = gen_random_uuid() WHERE id = '%s'".formatted(BORRADOR));
        debeFallar(CHECK, enNegocio(BORRADOR),
                "UPDATE catalogo.negocio SET usuario_dueno_id = gen_random_uuid() WHERE id = '%s'".formatted(BORRADOR));
        debeFallar(CHECK, enNegocio(BORRADOR),
                "UPDATE catalogo.negocio SET creado_en = now() + interval '1 day' WHERE id = '%s'".formatted(BORRADOR));
    }

    @Test
    void la_aplicacion_no_borra_ni_trunca_ninguna_de_las_tablas_nuevas() {
        debeFallar(SIN_PERMISO, enNegocio(BORRADOR), "DELETE FROM catalogo.negocio WHERE id = '%s'".formatted(BORRADOR));
        debeFallar(SIN_PERMISO, enNegocio(ACTIVO), "DELETE FROM catalogo.sucursal");
        debeFallar(SIN_PERMISO, comoAdmin(), "DELETE FROM catalogo.negocio_categoria_autorizada");
        debeFallar(SIN_PERMISO, enNegocio(ACTIVO), "TRUNCATE catalogo.sucursal");
        debeFallar(SIN_PERMISO, comoAdmin(), "UPDATE catalogo.negocio_categoria_autorizada SET evidencia_ref = 'x'");
    }

    // ---------------------------------------------------------------- CHECK

    @Test
    void los_check_de_negocio_cierran_texto_telefono_logo_y_motivos() {
        String base = "UPDATE catalogo.negocio SET %s WHERE id = '%s'";
        for (String cambio : List.of("nombre_comercial = repeat('a', 121)", "nombre_comercial = 'a' || chr(7) || 'b'",
                "nombre_comercial = 'a' || chr(10) || 'b'", "descripcion = repeat('a', 2001)", "telefono = '123'",
                "telefono = '23212345ab'", "telefono = '+1234567890123456'", "logo_url = 'http://x.com/a.png'",
                "logo_url = 'https://x.com/a b.png'", "logo_url = 'javascript:alert(1)'", "motivo_rechazo = '   '", "motivo_rechazo = repeat('a', 501)",
                "motivo_suspension = 'solo con suspendido'")) {
            try {
                correr(enNegocio(BORRADOR), base.formatted(cambio, BORRADOR));
                org.assertj.core.api.Assertions.fail("No fallo: " + cambio);
            } catch (SQLException e) {
                assertThat(e.getSQLState()).as("%s -> %s", cambio, e.getMessage()).isEqualTo(CHECK);
            }
        }
        debeFallar(CHECK, enNegocio(ACTIVO), "UPDATE catalogo.negocio SET motivo_rechazo = 'fuera de borrador' WHERE id = '%s'".formatted(ACTIVO));
        debeFallar(CHECK, comoAdminEnNegocio(ACTIVO),
                "UPDATE catalogo.negocio SET estado = 'SUSPENDIDO', motivo_suspension = '   ' WHERE id = '%s'".formatted(ACTIVO));
        debeFallar(CHECK, comoAdminEnNegocio(ACTIVO),
                "UPDATE catalogo.negocio SET estado = 'SUSPENDIDO' WHERE id = '%s'".formatted(ACTIVO));
    }

    @Test
    void los_check_de_sucursal_cierran_pin_direccion_y_horario() {
        UUID id = UUID.randomUUID();
        String negocio = """
                INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, creado_en)
                VALUES ('%s', gen_random_uuid(), 'Con sucursal', now())
                """.formatted(id);
        String insertar = "INSERT INTO catalogo.sucursal (id, negocio_id, %s, creado_en, actualizado_en) VALUES (gen_random_uuid(), '%s', %s, now(), now())";
        for (String[] malo : new String[][] {
                {"direccion", "'Calle 1'"},
                {"direccion, lat", "'Calle 1', 19.4"},
                {"lat, lng", "19.4, -99.1"},
                {"direccion, lat, lng", "'Calle 1', 91, -99.1"},
                {"direccion, lat, lng", "'Calle 1', 19.4, 181"},
                {"direccion, lat, lng", "'" + "a".repeat(301) + "', 19.4, -99.1"},
                {"horario", "'{}'::jsonb"},
                {"horario", "'[]'::jsonb"},
                {"horario", "'\"texto\"'::jsonb"}}) {
            debeFallar(CHECK, enNegocio(id), negocio, insertar.formatted(malo[0], id, malo[1]));
        }
    }

    @Test
    void una_sucursal_por_negocio_y_cada_autorizacion_una_sola_vez() {
        String sucursal = """
                INSERT INTO catalogo.sucursal (id, negocio_id, direccion, lat, lng, creado_en, actualizado_en)
                VALUES (gen_random_uuid(), '%s', 'Otra', 19.4, -99.1, now(), now())
                """.formatted(ACTIVO);
        debeFallar(UNICO, enNegocio(ACTIVO), sucursal);
        String autorizar = """
                INSERT INTO catalogo.negocio_categoria_autorizada (id, negocio_id, categoria_id, evidencia_ref, autorizado_por, autorizado_en)
                VALUES (gen_random_uuid(), '%s', '%s', 'licencia', gen_random_uuid(), now())
                """.formatted(ACTIVO, CATEGORIA_CERRADA);
        debeFallar(UNICO, comoAdminEnNegocio(ACTIVO), autorizar, autorizar);
    }

    // ---------------------------------------------------------------- categorías autorizadas

    @Test
    void autorizar_exige_admin_negocio_activo_y_una_categoria_cerrada() throws SQLException {
        String autorizar = """
                INSERT INTO catalogo.negocio_categoria_autorizada (id, negocio_id, categoria_id, evidencia_ref, autorizado_por, autorizado_en)
                VALUES (gen_random_uuid(), '%s', '%s', 'licencia', gen_random_uuid(), now())
                """;
        assertThat(correr(comoAdminEnNegocio(ACTIVO), autorizar.formatted(ACTIVO, CATEGORIA_CERRADA))).containsExactly("filas:1");
        debeFallar(SIN_PERMISO, enNegocio(ACTIVO), autorizar.formatted(ACTIVO, CATEGORIA_CERRADA));
        debeFallar(SIN_PERMISO, comoAdmin(), autorizar.formatted(ACTIVO, CATEGORIA_CERRADA));
        debeFallar(SIN_PERMISO, comoAdminEnNegocio(DE_OTRA), autorizar.formatted(ACTIVO, CATEGORIA_CERRADA));
        debeFallar(CHECK, comoAdminEnNegocio(ACTIVO), autorizar.formatted(ACTIVO, CATEGORIA_ABIERTA));
        debeFallar(CHECK, comoAdminEnNegocio(ACTIVO), """
                INSERT INTO catalogo.negocio_categoria_autorizada (id, negocio_id, categoria_id, evidencia_ref, autorizado_por, autorizado_en)
                SELECT gen_random_uuid(), '%s', id, 'x', gen_random_uuid(), now() FROM catalogo.categoria
                WHERE estado_apertura = 'PROHIBIDA' LIMIT 1
                """.formatted(ACTIVO));
        debeFallar(CHECK, comoAdminEnNegocio(ACTIVO), autorizar.formatted(ACTIVO, CATEGORIA_CERRADA).replace("'licencia'", "'   '"));
    }

    // ---------------------------------------------------------------- RLS: lo que se ve

    private static List<String> nombres(Map<String, String> contexto) throws SQLException {
        List<String> n = new ArrayList<>(correr(contexto, "SELECT nombre_comercial FROM catalogo.negocio ORDER BY 1"));
        return n;
    }

    @Test
    void sin_contexto_solo_se_ven_los_negocios_activos_y_nada_de_sucursales() throws SQLException {
        assertThat(nombres(contexto())).containsExactlyInAnyOrder("Activo", "De otra");
        assertThat(correr(contexto(), "SELECT count(*) FROM catalogo.sucursal")).containsExactly("0");
        assertThat(correr(contexto(), "SELECT count(*) FROM catalogo.negocio_categoria_autorizada")).containsExactly("0");
    }

    @Test
    void el_negocio_activo_se_ve_a_si_mismo_en_cualquier_estado_y_solo_ese_mas_los_publicos() throws SQLException {
        assertThat(nombres(enNegocio(BORRADOR))).containsExactlyInAnyOrder("Borrador", "Activo", "De otra");
        assertThat(correr(enNegocio(BORRADOR), "SELECT count(*) FROM catalogo.sucursal")).containsExactly("0");
        assertThat(correr(enNegocio(ACTIVO), "SELECT count(*) FROM catalogo.sucursal")).containsExactly("1");
    }

    @Test
    void la_duena_ve_todos_los_suyos_y_ninguno_privado_de_otra_persona() throws SQLException {
        assertThat(nombres(contexto("app.dueno_id", DUENA.toString())))
                .containsExactlyInAnyOrder("Borrador", "Activo", "Suspendido", "De otra");
        assertThat(nombres(contexto("app.dueno_id", OTRA.toString()))).containsExactlyInAnyOrder("Activo", "De otra");
        assertThat(nombres(contexto("app.dueno_id", UUID.randomUUID().toString()))).containsExactlyInAnyOrder("Activo", "De otra");
        assertThat(correr(contexto("app.dueno_id", DUENA.toString()), "SELECT count(*) FROM catalogo.sucursal")).containsExactly("0");
    }

    @Test
    void la_variable_de_duena_vacia_o_basura_no_abre_nada() throws SQLException {
        assertThat(nombres(contexto("app.dueno_id", ""))).containsExactlyInAnyOrder("Activo", "De otra");
        debeFallar("22P02", contexto("app.dueno_id", "no-es-uuid"), "SELECT 1 FROM catalogo.negocio");
    }

    @Test
    void el_admin_lee_todos_los_negocios_y_sucursales_pero_no_escribe_sin_negocio_activo() throws SQLException {
        assertThat(nombres(comoAdmin())).containsExactlyInAnyOrder("Borrador", "Activo", "Suspendido", "De otra");
        assertThat(correr(comoAdmin(), "SELECT count(*) FROM catalogo.sucursal")).containsExactly("3");
        assertThat(correr(comoAdmin(), "UPDATE catalogo.negocio SET descripcion = 'x'")).containsExactly("filas:0");
        debeFallar(SIN_PERMISO, comoAdmin(), """
                INSERT INTO catalogo.sucursal (id, negocio_id, direccion, lat, lng, creado_en, actualizado_en)
                VALUES (gen_random_uuid(), '%s', 'Calle', 19.4, -99.1, now(), now())
                """.formatted(BORRADOR));
    }

    @Test
    void con_un_negocio_activo_solo_se_escribe_ese_y_no_los_de_otra_persona() throws SQLException {
        assertThat(correr(enNegocio(BORRADOR), "UPDATE catalogo.negocio SET descripcion = 'x'")).containsExactly("filas:1");
        assertThat(correr(enNegocio(ACTIVO), "UPDATE catalogo.negocio SET descripcion = 'x' WHERE id = '%s'".formatted(DE_OTRA)))
                .containsExactly("filas:0");
        debeFallar(SIN_PERMISO, enNegocio(BORRADOR), """
                INSERT INTO catalogo.sucursal (id, negocio_id, direccion, lat, lng, creado_en, actualizado_en)
                VALUES (gen_random_uuid(), '%s', 'Calle', 19.4, -99.1, now(), now())
                """.formatted(ACTIVO));
    }

    @Test
    void la_duena_sola_con_su_variable_no_escribe_nada() throws SQLException {
        assertThat(correr(contexto("app.dueno_id", DUENA.toString()), "UPDATE catalogo.negocio SET descripcion = 'x'"))
                .containsExactly("filas:0");
    }

    @Test
    void las_politicas_de_las_tres_tablas_son_exactamente_las_documentadas() throws SQLException {
        assertThat(correr(contexto(), """
                SELECT tablename || '.' || policyname || ':' || cmd FROM pg_policies
                WHERE schemaname = 'catalogo' AND tablename IN ('negocio', 'sucursal', 'negocio_categoria_autorizada') ORDER BY 1
                """)).containsExactly("negocio.aislamiento_por_negocio:ALL", "negocio.lectura_admin:SELECT",
                "negocio.lectura_del_dueno:SELECT", "negocio.lectura_publica:SELECT", "negocio.lectura_servicio:SELECT",
                "negocio_categoria_autorizada.escritura_admin_insertar:INSERT",
                "negocio_categoria_autorizada.lectura_admin:SELECT", "negocio_categoria_autorizada.lectura_por_negocio:SELECT",
                "sucursal.aislamiento_por_negocio:ALL", "sucursal.lectura_admin:SELECT", "sucursal.lectura_publica:SELECT");
    }
}
