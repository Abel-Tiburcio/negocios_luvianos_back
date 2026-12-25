package mx.rutaluvianos.catalogo.persistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.domain.valor.NombreDeCatalogo;
import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;

/**
 * La migración V2 (docs/86 K1, K3, K15, K18): árbol de arranque de docs/05 §4 bis, tablas globales que solo escribe
 * el administrador (privilegios + RLS forzada con {@code admin_activo()}), reglas en la base y migración sobre una V1
 * con datos. Cada comprobación lee la base real; quitar un privilegio, una política o un trigger de la migración
 * hace fallar alguna.
 */
class MigracionV2Test {

    private static final String SEMBRADO_DE_ARRANQUE = "SELECT set_config('app.admin', 'true', true);";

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

    /** nombre -> estado de las categorías de nivel 1. */
    private static Map<String, String> raices() throws SQLException {
        Map<String, String> mapa = new TreeMap<>();
        for (String fila : columna("SELECT nombre || '|' || estado_apertura FROM catalogo.categoria WHERE padre_id IS NULL")) {
            mapa.put(fila.substring(0, fila.indexOf('|')), fila.substring(fila.indexOf('|') + 1));
        }
        return mapa;
    }

    // ------------------------------------------------------------------------ K1

    @Test
    void k1_las_abiertas_de_nivel_1_del_arbol_inicial_son_abiertas() throws SQLException {
        Map<String, String> raices = raices();
        for (String abierta : List.of("Alimentos", "Bebidas sin alcohol", "Comida preparada", "Hogar", "Agro",
                "Cuidado personal", "Mascotas", "Ropa y calzado", "Juguetes", "Electrónica y accesorios", "Refacciones",
                "Papelería")) {
            assertThat(raices).as(abierta).containsEntry(abierta, "ABIERTA");
        }
    }

    @Test
    void k1_las_hijas_del_arbol_inicial_cuelgan_de_su_padre_y_son_abiertas() throws SQLException {
        Map<String, List<String>> esperadas = Map.of(
                "Alimentos", List.of("Abarrotes", "Botanas y dulces", "Carnes y lácteos", "Frutas y verduras",
                        "Panadería y tortillería"),
                "Hogar", List.of("Cocina y menaje", "Ferretería", "Limpieza"),
                "Agro", List.of("Herramientas", "Insumos agrícolas"));
        esperadas.forEach((padre, hijas) -> {
            try {
                assertThat(columna("""
                        SELECT h.nombre || '|' || h.estado_apertura FROM catalogo.categoria h
                        JOIN catalogo.categoria p ON p.id = h.padre_id WHERE p.nombre = ? ORDER BY h.nombre
                        """, padre)).as(padre).isEqualTo(hijas.stream().sorted().map(h -> "%s|ABIERTA".formatted(h)).toList());
            } catch (SQLException e) {
                throw new IllegalStateException(e);
            }
        });
        assertThat(columna("SELECT count(*)::text FROM catalogo.categoria WHERE padre_id IS NOT NULL")).containsExactly("10");
    }

    @Test
    void k1_las_17_abiertas_de_la_tabla_4_bis_existen_como_abiertas() throws SQLException {
        // «Hogar y limpieza» del docs/05 §4 bis es Hogar > Limpieza en el árbol; «Mascotas (alimento y accesorios)» es Mascotas.
        List<String> abiertas = List.of("Abarrotes", "Bebidas sin alcohol", "Comida preparada", "Panadería y tortillería",
                "Frutas y verduras", "Carnes y lácteos", "Botanas y dulces", "Ferretería", "Insumos agrícolas",
                "Papelería", "Limpieza", "Cuidado personal", "Mascotas", "Ropa y calzado", "Juguetes",
                "Electrónica y accesorios", "Refacciones");
        assertThat(abiertas).hasSize(17);
        for (String nombre : abiertas) {
            assertThat(columna("SELECT estado_apertura FROM catalogo.categoria WHERE nombre = ?", nombre))
                    .as(nombre).containsExactly("ABIERTA");
        }
    }

    @Test
    void k1_medicamentos_alcohol_tabaco_y_suplementos_son_cerradas() throws SQLException {
        Map<String, String> raices = raices();
        for (String cerrada : List.of("Medicamentos", "Alcohol", "Tabaco", "Suplementos")) {
            assertThat(raices).as(cerrada).containsEntry(cerrada, "CERRADA");
        }
    }

    @Test
    void k1_las_seis_prohibidas_son_prohibidas() throws SQLException {
        Map<String, String> raices = raices();
        for (String prohibida : List.of("Pirotecnia", "Armas y municiones", "Animales vivos", "Dinero y metales preciosos",
                "Documentos oficiales", "Productos falsificados")) {
            assertThat(raices).as(prohibida).containsEntry(prohibida, "PROHIBIDA");
        }
        assertThat(columna("SELECT count(*)::text FROM catalogo.categoria WHERE estado_apertura = 'PROHIBIDA'"))
                .containsExactly("6");
        assertThat(columna("SELECT count(*)::text FROM catalogo.categoria WHERE estado_apertura = 'CERRADA'"))
                .containsExactly("4");
        assertThat(columna("SELECT count(*)::text FROM catalogo.categoria")).containsExactly("32");
    }

    @Test
    void k1_el_arbol_de_arranque_no_trae_nada_de_precios_ni_atributos_inventados() throws SQLException {
        assertThat(columna("SELECT count(*)::text FROM catalogo.atributo_categoria")).containsExactly("0");
        assertThat(columna("""
                SELECT table_name || '.' || column_name FROM information_schema.columns
                WHERE table_schema = 'catalogo' AND table_name IN ('categoria', 'atributo_categoria')
                  AND (column_name ILIKE '%precio%' OR column_name ILIKE '%costo%' OR column_name ILIKE '%limite%'
                       OR data_type IN ('numeric', 'real', 'double precision', 'money'))
                """)).isEmpty();
    }

    @Test
    void el_nombre_normalizado_sembrado_es_el_que_calcula_el_dominio() throws SQLException {
        List<String> filas = columna("SELECT nombre || '|' || nombre_normalizado FROM catalogo.categoria");
        assertThat(filas).hasSize(32);
        for (String fila : filas) {
            String nombre = fila.substring(0, fila.indexOf('|'));
            String guardado = fila.substring(fila.indexOf('|') + 1);
            assertThat(NombreDeCatalogo.de(nombre).normalizado()).as(nombre).isEqualTo(guardado);
            assertThat(NombreDeCatalogo.de(nombre).texto()).as(nombre).isEqualTo(nombre);
        }
    }

    // ------------------------------------------------------------------------ K3 (el árbol en la base)

    @Test
    void k3_el_arbol_sembrado_tiene_maximo_2_niveles() throws SQLException {
        assertThat(columna("""
                SELECT count(*)::text FROM catalogo.categoria h JOIN catalogo.categoria p ON p.id = h.padre_id
                WHERE p.padre_id IS NOT NULL
                """)).containsExactly("0");
    }

    /** Ejecuta como el DUEÑO (migrador) pero ya declarado administrador de la transacción; se deshace al final. */
    private static int comoMigradorAdmin(String sql) throws SQLException {
        try (Connection c = PostgresDePrueba.migrador(base)) {
            c.setAutoCommit(false);
            try (Statement s = c.createStatement()) {
                s.execute("SELECT set_config('app.admin', 'true', true)");
                return s.executeUpdate(sql);
            } finally {
                c.rollback();
            }
        }
    }

    private static final String ID_ALIMENTOS = "(SELECT id FROM catalogo.categoria WHERE nombre = 'Alimentos')";
    private static final String ID_ABARROTES = "(SELECT id FROM catalogo.categoria WHERE nombre = 'Abarrotes')";
    private static final String ID_ARMAS = "(SELECT id FROM catalogo.categoria WHERE nombre = 'Armas y municiones')";
    private static final String ID_ALCOHOL = "(SELECT id FROM catalogo.categoria WHERE nombre = 'Alcohol')";

    private static String insertar(String nombre, String normalizado, String padre) {
        return """
                INSERT INTO catalogo.categoria (id, padre_id, nombre, nombre_normalizado, estado_apertura, creado_en, actualizado_en)
                VALUES (gen_random_uuid(), %s, '%s', '%s', 'ABIERTA', now(), now())
                """.formatted(padre, nombre, normalizado);
    }

    @Test
    void k3_la_base_rechaza_una_hija_de_una_hija_y_una_hija_de_una_prohibida() {
        assertThatThrownBy(() -> comoMigradorAdmin(insertar("Enlatados", "enlatados", ID_ABARROTES)))
                .isInstanceOf(SQLException.class).hasMessageContaining("2 niveles");
        assertThatThrownBy(() -> comoMigradorAdmin(insertar("Cuchillos", "cuchillos", ID_ARMAS)))
                .isInstanceOf(SQLException.class).hasMessageContaining("prohibida");
        // Y una hija normal si cabe (la prueba no es «todo falla»).
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> comoMigradorAdmin(insertar("Enlatados", "enlatados", ID_ALIMENTOS)));
    }

    @Test
    void k3_k7_la_base_no_deja_cambiar_una_prohibida_ni_pasar_otra_a_prohibida_ni_mudar_de_padre() {
        assertThatThrownBy(() -> comoMigradorAdmin("UPDATE catalogo.categoria SET estado_apertura = 'ABIERTA' WHERE id = %s"
                .formatted(ID_ARMAS))).isInstanceOf(SQLException.class).hasMessageContaining("prohibida no cambia");
        assertThatThrownBy(() -> comoMigradorAdmin("UPDATE catalogo.categoria SET nombre = 'Otro' WHERE id = %s"
                .formatted(ID_ARMAS))).isInstanceOf(SQLException.class).hasMessageContaining("prohibida no cambia");
        assertThatThrownBy(() -> comoMigradorAdmin("UPDATE catalogo.categoria SET estado_apertura = 'PROHIBIDA' WHERE id = %s"
                .formatted(ID_ALCOHOL))).isInstanceOf(SQLException.class).hasMessageContaining("no pasa a prohibida");
        assertThatThrownBy(() -> comoMigradorAdmin("UPDATE catalogo.categoria SET padre_id = %s WHERE id = %s"
                .formatted(ID_ALIMENTOS, ID_ALCOHOL))).isInstanceOf(SQLException.class).hasMessageContaining("padre");
        // Abrir una cerrada si se puede.
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> comoMigradorAdmin(
                "UPDATE catalogo.categoria SET estado_apertura = 'ABIERTA' WHERE id = %s".formatted(ID_ALCOHOL)));
    }

    @Test
    void k4_el_nombre_no_se_repite_bajo_el_mismo_padre_en_la_base() {
        assertThatThrownBy(() -> comoMigradorAdmin(insertar("abarrotes", "abarrotes", ID_ALIMENTOS)))
                .isInstanceOf(SQLException.class).hasMessageContaining("uq_categoria_nombre");
        assertThatThrownBy(() -> comoMigradorAdmin(insertar("Hogar", "hogar", "NULL")))
                .as("tambien entre las de nivel 1").isInstanceOf(SQLException.class).hasMessageContaining("uq_categoria_nombre");
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> comoMigradorAdmin(insertar("Abarrotes", "abarrotes", "NULL")));
    }

    @Test
    void k11_la_base_tambien_rechaza_nombres_vacios_largos_o_con_control() {
        assertThatThrownBy(() -> comoMigradorAdmin(insertar(" ", "x", "NULL"))).isInstanceOf(SQLException.class)
                .hasMessageContaining("chk_categoria_nombre");
        assertThatThrownBy(() -> comoMigradorAdmin(insertar("a".repeat(101), "a", "NULL"))).isInstanceOf(SQLException.class)
                .hasMessageContaining("chk_categoria_nombre");
        assertThatThrownBy(() -> comoMigradorAdmin(insertar("a\tb", "ab", "NULL"))).isInstanceOf(SQLException.class)
                .hasMessageContaining("chk_categoria_nombre");
        assertThatThrownBy(() -> comoMigradorAdmin(insertar("Nueva", " ", "NULL"))).isInstanceOf(SQLException.class)
                .hasMessageContaining("chk_categoria_normalizado");
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> comoMigradorAdmin(insertar("a".repeat(100), "a", "NULL")));
    }

    // ------------------------------------------------------------------------ K15

    @Test
    void k15_las_tablas_son_globales_sin_negocio_id() throws SQLException {
        assertThat(columna("""
                SELECT table_name || '.' || column_name FROM information_schema.columns
                WHERE table_schema = 'catalogo' AND table_name IN ('categoria', 'atributo_categoria')
                  AND column_name LIKE '%negocio%'
                """)).isEmpty();
    }

    @Test
    void k15_la_rls_esta_activada_y_forzada_y_las_politicas_son_las_documentadas() throws SQLException {
        for (String tabla : List.of("categoria", "atributo_categoria")) {
            assertThat(columna("""
                    SELECT relrowsecurity::text || '/' || relforcerowsecurity::text FROM pg_class
                    WHERE oid = ('catalogo.' || ?)::regclass
                    """, tabla)).as(tabla).containsExactly("true/true");
            assertThat(columna("SELECT policyname || ':' || cmd FROM pg_policies WHERE schemaname = 'catalogo' AND tablename = ? ORDER BY 1",
                    tabla)).as(tabla).containsExactly("escritura_admin_actualizar:UPDATE", "escritura_admin_insertar:INSERT",
                    "lectura_global:SELECT");
            assertThat(columna("SELECT qual FROM pg_policies WHERE tablename = ? AND policyname = 'lectura_global'", tabla))
                    .containsExactly("true");
            assertThat(columna("SELECT with_check FROM pg_policies WHERE tablename = ? AND policyname = 'escritura_admin_insertar'", tabla))
                    .first().asString().contains("admin_activo()");
            assertThat(columna("SELECT qual || ' ' || with_check FROM pg_policies WHERE tablename = ? AND policyname = 'escritura_admin_actualizar'", tabla))
                    .first().asString().contains("admin_activo()");
        }
    }

    @Test
    void k15_la_aplicacion_puede_leer_insertar_y_actualizar_pero_nunca_borrar_ni_truncar() throws SQLException {
        for (String tabla : List.of("categoria", "atributo_categoria")) {
            assertThat(columna("""
                    SELECT privilege_type FROM information_schema.role_table_grants
                    WHERE grantee = 'catalogo_aplicacion' AND table_schema = 'catalogo' AND table_name = ? ORDER BY 1
                    """, tabla)).as(tabla).containsExactly("INSERT", "SELECT", "UPDATE");
        }
    }

    private static final String INSERTAR_CATEGORIA_NUEVA = """
            INSERT INTO catalogo.categoria (id, padre_id, nombre, nombre_normalizado, estado_apertura, creado_en, actualizado_en)
            VALUES (gen_random_uuid(), NULL, 'Nueva', 'nueva', 'ABIERTA', now(), now())
            """;

    private static final String ACTUALIZAR_ALCOHOL = "UPDATE catalogo.categoria SET nombre = 'Alcohol 2' WHERE nombre = 'Alcohol'";

    private static int ejecutarComoAplicacion(String valorDeAdmin, String sql) throws SQLException {
        try (Connection c = PostgresDePrueba.aplicacion(base)) {
            c.setAutoCommit(false);
            try (Statement s = c.createStatement()) {
                if (valorDeAdmin != null) {
                    s.execute("SELECT set_config('app.admin', '%s', true)".formatted(valorDeAdmin));
                }
                return s.executeUpdate(sql);
            } finally {
                c.rollback();
            }
        }
    }

    @Test
    void k15_sin_ser_administrador_de_la_transaccion_la_aplicacion_no_escribe_las_categorias() throws SQLException {
        assertThatThrownBy(() -> ejecutarComoAplicacion(null, INSERTAR_CATEGORIA_NUEVA)).isInstanceOf(SQLException.class)
                .hasMessageContaining("row-level security");
        assertThat(ejecutarComoAplicacion(null, ACTUALIZAR_ALCOHOL)).as("la RLS esconde la fila: 0 actualizadas").isZero();
        assertThat(columna("SELECT nombre FROM catalogo.categoria WHERE nombre LIKE 'Alcohol%'")).containsExactly("Alcohol");
    }

    @Test
    void k15_solo_el_valor_exacto_true_hace_administrador() throws SQLException {
        for (String valor : List.of("", "false", "TRUE", "True", "1", "t", "yes", " true", "true ", "admin")) {
            assertThatThrownBy(() -> ejecutarComoAplicacion(valor, INSERTAR_CATEGORIA_NUEVA))
                    .as("[%s]", valor).isInstanceOf(SQLException.class).hasMessageContaining("row-level security");
            assertThat(ejecutarComoAplicacion(valor, ACTUALIZAR_ALCOHOL)).as("[%s]", valor).isZero();
        }
    }

    @Test
    void k15_como_administrador_de_la_transaccion_si_escribe_y_el_permiso_no_se_queda_pegado() throws SQLException {
        assertThat(ejecutarComoAplicacion("true", INSERTAR_CATEGORIA_NUEVA)).isEqualTo(1);
        assertThat(ejecutarComoAplicacion("true", ACTUALIZAR_ALCOHOL)).isEqualTo(1);
        // Tras confirmar, la variable local a la transaccion ya no existe: la conexion del pool no queda como admin.
        try (Connection c = PostgresDePrueba.aplicacion(base)) {
            c.setAutoCommit(false);
            try (Statement s = c.createStatement()) {
                s.execute("SELECT set_config('app.admin', 'true', true)");
                c.commit();
                ResultSet r = s.executeQuery("SELECT coalesce(current_setting('app.admin', true), '')");
                r.next();
                assertThat(r.getString(1)).isEmpty();
                assertThatThrownBy(() -> s.executeUpdate(INSERTAR_CATEGORIA_NUEVA)).isInstanceOf(SQLException.class)
                        .hasMessageContaining("row-level security");
            } finally {
                c.rollback();
            }
        }
    }

    @Test
    void k15_nunca_borra_ni_trunca_ni_siendo_administrador() {
        for (String tabla : List.of("categoria", "atributo_categoria")) {
            assertThatThrownBy(() -> ejecutarComoAplicacion("true", "DELETE FROM catalogo.%s".formatted(tabla)))
                    .as("DELETE de %s", tabla).isInstanceOf(SQLException.class).hasMessageContaining("permission denied");
            assertThatThrownBy(() -> ejecutarComoAplicacion("true", "TRUNCATE catalogo.%s".formatted(tabla)))
                    .as("TRUNCATE de %s", tabla).isInstanceOf(SQLException.class).hasMessageContaining("permission denied");
        }
    }

    @Test
    void k15_ni_el_dueno_siendo_administrador_borra_porque_no_hay_politica_de_borrado() throws SQLException {
        // Sin politica de DELETE la RLS forzada deja 0 filas visibles para borrar: no falla, simplemente no borra.
        assertThat(comoMigradorAdmin("DELETE FROM catalogo.categoria WHERE nombre = 'Alcohol'")).isZero();
        assertThat(comoMigradorAdmin("DELETE FROM catalogo.categoria")).isZero();
        assertThat(columna("SELECT count(*)::text FROM catalogo.categoria")).containsExactly("32");
    }

    @Test
    void k15_los_atributos_tienen_la_misma_proteccion() throws SQLException {
        String insertar = """
                INSERT INTO catalogo.atributo_categoria (id, categoria_id, nombre, nombre_normalizado, nivel, creado_en, actualizado_en)
                VALUES (gen_random_uuid(), %s, 'Marca', 'marca', 'PRODUCTO', now(), now())
                """.formatted(ID_ALIMENTOS);
        assertThatThrownBy(() -> ejecutarComoAplicacion(null, insertar)).isInstanceOf(SQLException.class)
                .hasMessageContaining("row-level security");
        assertThat(ejecutarComoAplicacion("true", insertar)).isEqualTo(1);
        // Una prohibida no lleva atributos (ni por la puerta del administrador).
        assertThatThrownBy(() -> ejecutarComoAplicacion("true", insertar.replace(ID_ALIMENTOS, ID_ARMAS)))
                .isInstanceOf(SQLException.class).hasMessageContaining("prohibida no lleva atributos");
        // Un atributo no se muda de categoria ni cambia de nivel.
        String sembrar = insertar + ";";
        try (Connection c = PostgresDePrueba.aplicacion(base)) {
            c.setAutoCommit(false);
            try (Statement s = c.createStatement()) {
                s.execute("SELECT set_config('app.admin', 'true', true)");
                s.executeUpdate(sembrar.replace(";", ""));
                assertThatThrownBy(() -> s.executeUpdate("UPDATE catalogo.atributo_categoria SET nivel = 'ARTICULO'"))
                        .isInstanceOf(SQLException.class).hasMessageContaining("no cambia");
            } finally {
                c.rollback();
            }
        }
    }

    @Test
    void k15_la_aplicacion_lee_las_categorias_sin_ninguna_variable_de_sesion() throws SQLException {
        try (Connection c = PostgresDePrueba.aplicacion(base); Statement s = c.createStatement();
                ResultSet r = s.executeQuery("SELECT count(*) FROM catalogo.categoria")) {
            r.next();
            assertThat(r.getInt(1)).isEqualTo(32);
        }
    }

    // ------------------------------------------------------------------------ K18

    private static String datosDeV1(String baseConDatos) {
        return String.join("\n", EscenarioDeApi.textos(baseConDatos, """
                SELECT 'n:' || id || ':' || nombre_comercial || ':' || estado FROM catalogo.negocio
                UNION ALL SELECT 'p:' || id || ':' || negocio_id || ':' || nombre || ':' || estado FROM catalogo.producto
                UNION ALL SELECT 'a:' || id || ':' || accion FROM catalogo.auditoria ORDER BY 1
                """));
    }

    @Test
    void k18_sobre_una_v1_con_datos_migra_sin_tocar_negocios_productos_ni_auditoria() {
        String conDatos = PostgresDePrueba.crearBaseVacia();
        Flyway.configure().dataSource(PostgresDePrueba.url(conDatos), PostgresDePrueba.MIGRADOR, PostgresDePrueba.CONTRASENA)
                .schemas("catalogo").defaultSchema("catalogo").locations("classpath:db/migration").target("1").load().migrate();
        UUID negocio = UUID.randomUUID();
        EscenarioDeApi.ejecutar(conDatos, """
                INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, creado_en)
                VALUES ('%s', gen_random_uuid(), 'Abarrotes Doña Mary', now())
                """.formatted(negocio), """
                INSERT INTO catalogo.producto (id, negocio_id, nombre, creado_en)
                VALUES (gen_random_uuid(), '%s', 'Refresco', now()), (gen_random_uuid(), '%s', 'Galletas', now())
                """.formatted(negocio, negocio), """
                INSERT INTO catalogo.auditoria (id, accion, entidad, resultado, origen, creado_en)
                VALUES (gen_random_uuid(), 'X', 'producto', 'ok', 'web', now())
                """);
        String antes = datosDeV1(conDatos);
        assertThat(antes).isNotBlank();
        assertThat(EscenarioDeApi.textos(conDatos, "SELECT to_regclass('catalogo.categoria')::text")).containsExactly((String) null);

        PostgresDePrueba.migrar(conDatos);

        assertThat(datosDeV1(conDatos)).as("lo de la V1 queda igual").isEqualTo(antes);
        assertThat(EscenarioDeApi.contar(conDatos, "SELECT count(*) FROM catalogo.categoria")).isEqualTo(32);
        assertThat(EscenarioDeApi.contar(conDatos, "SELECT count(*) FROM catalogo.producto")).isEqualTo(2);
        assertThat(EscenarioDeApi.textos(conDatos, "SELECT version FROM catalogo.flyway_schema_history WHERE success AND version IS NOT NULL ORDER BY installed_rank"))
                .containsExactly("1", "2", "3", "4", "5", "6", "7");
        // Migrar otra vez no hace nada.
        assertThat(Flyway.configure().dataSource(PostgresDePrueba.url(conDatos), PostgresDePrueba.MIGRADOR, PostgresDePrueba.CONTRASENA)
                .schemas("catalogo").defaultSchema("catalogo").locations("classpath:db/migration").load().migrate().migrationsExecuted).isZero();
    }

    @Test
    void k18_los_datos_de_arranque_son_idempotentes_repetirlos_no_duplica_ni_falla() throws IOException, SQLException {
        String script = new String(getClass().getResourceAsStream("/db/migration/V2__categorias_y_atributos.sql").readAllBytes(),
                StandardCharsets.UTF_8);
        int inicio = script.indexOf(SEMBRADO_DE_ARRANQUE);
        assertThat(inicio).as("el sembrado esta al final de la migracion").isPositive();
        String sembrado = script.substring(inicio);
        String otraBase = PostgresDePrueba.baseMigrada();
        long antes = EscenarioDeApi.contar(otraBase, "SELECT count(*) FROM catalogo.categoria");
        String ids = String.join(",", EscenarioDeApi.textos(otraBase, "SELECT id::text FROM catalogo.categoria ORDER BY id"));
        try (Connection c = PostgresDePrueba.migrador(otraBase)) {
            c.setAutoCommit(false);
            try (Statement s = c.createStatement()) {
                s.execute(sembrado);
                s.execute(sembrado);
                c.commit();
            }
        }
        assertThat(EscenarioDeApi.contar(otraBase, "SELECT count(*) FROM catalogo.categoria")).isEqualTo(antes).isEqualTo(32);
        assertThat(String.join(",", EscenarioDeApi.textos(otraBase, "SELECT id::text FROM catalogo.categoria ORDER BY id")))
                .as("las mismas filas, no otras nuevas").isEqualTo(ids);
    }

    @Test
    void la_migracion_desde_cero_deja_la_version_en_cero_y_las_fechas_de_arranque() throws SQLException {
        assertThat(columna("SELECT DISTINCT version::text FROM catalogo.categoria")).containsExactly("0");
        assertThat(columna("SELECT count(*)::text FROM catalogo.categoria WHERE creado_en IS NULL OR actualizado_en IS NULL"))
                .containsExactly("0");
    }
}
