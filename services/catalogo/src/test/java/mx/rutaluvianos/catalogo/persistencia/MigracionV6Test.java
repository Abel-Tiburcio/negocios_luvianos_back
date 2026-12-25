package mx.rutaluvianos.catalogo.persistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;

/**
 * La migración V6 (búsqueda pública): se aplica sobre una base con datos de la V5, deja las políticas y los índices que dice y la
 * función de plegado de texto se comporta igual para cada letra (docs/93 decisión 1: sin extensiones de superusuario).
 */
class MigracionV6Test {

    private static final String BASE = PostgresDePrueba.baseMigrada();

    private static String plegar(String texto) throws Exception {
        try (Connection c = PostgresDePrueba.aplicacion(BASE); PreparedStatement s = c.prepareStatement("SELECT catalogo.normalizar_busqueda(?)")) {
            s.setString(1, texto);
            try (ResultSet r = s.executeQuery()) {
                r.next();
                return r.getString(1);
            }
        }
    }

    @Test
    void sobre_una_v5_con_datos_los_conserva_y_agrega_politicas_indices_y_funcion() {
        String conDatos = PostgresDePrueba.crearBaseVacia();
        Flyway.configure().dataSource(PostgresDePrueba.url(conDatos), PostgresDePrueba.MIGRADOR, PostgresDePrueba.CONTRASENA)
                .schemas("catalogo").defaultSchema("catalogo").locations("classpath:db/migration").target("5").load().migrate();
        UUID negocio = UUID.randomUUID();
        EscenarioDeApi.ejecutar(conDatos, """
                INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, creado_en)
                VALUES ('%s', gen_random_uuid(), 'Con datos', now())
                """.formatted(negocio), """
                INSERT INTO catalogo.producto (id, negocio_id, nombre, descripcion, creado_en)
                VALUES (gen_random_uuid(), '%s', 'Refresco', 'Frío', now())
                """.formatted(negocio));
        String antes = String.join("|", EscenarioDeApi.textos(conDatos, "SELECT id || ':' || nombre || ':' || estado FROM catalogo.producto ORDER BY id"));

        PostgresDePrueba.migrar(conDatos);

        assertThat(String.join("|", EscenarioDeApi.textos(conDatos, "SELECT id || ':' || nombre || ':' || estado FROM catalogo.producto ORDER BY id")))
                .as("los productos de la V5 no cambian").isEqualTo(antes);
        assertThat(EscenarioDeApi.textos(conDatos, "SELECT version FROM catalogo.flyway_schema_history WHERE success AND version IS NOT NULL ORDER BY installed_rank"))
                .containsExactly("1", "2", "3", "4", "5", "6", "7");
        for (String tabla : List.of("valor_atributo", "sucursal")) {
            assertThat(EscenarioDeApi.textos(conDatos, "SELECT polname || ':' || polcmd::text FROM pg_policy WHERE polrelid = 'catalogo.%s'::regclass AND polname = 'lectura_publica'".formatted(tabla)))
                    .as(tabla).containsExactly("lectura_publica:r");
            assertThat(EscenarioDeApi.textos(conDatos, "SELECT relrowsecurity::text || '/' || relforcerowsecurity::text FROM pg_class WHERE oid = 'catalogo.%s'::regclass".formatted(tabla)))
                    .containsExactly("true/true");
        }
        assertThat(EscenarioDeApi.textos(conDatos, "SELECT indexname FROM pg_indexes WHERE schemaname = 'catalogo' AND indexname IN ('idx_producto_publico_reciente', 'idx_producto_publico_categoria', 'idx_producto_publico_negocio', 'idx_articulo_disponible', 'idx_articulo_disponible_precio', 'idx_sucursal_zona', 'idx_valor_atributo_filtro') ORDER BY 1"))
                .hasSize(7);
        assertThat(EscenarioDeApi.textos(conDatos, "SELECT provolatile::text || proparallel::text || prosecdef::text FROM pg_proc WHERE proname = 'normalizar_busqueda'"))
                .containsExactly("isfalse");
        assertThat(EscenarioDeApi.textos(conDatos, "SELECT count(*)::text FROM pg_extension WHERE extname NOT IN ('plpgsql')")).as("sin extensiones nuevas")
                .containsExactly("0");
        assertThat(Flyway.configure().dataSource(PostgresDePrueba.url(conDatos), PostgresDePrueba.MIGRADOR, PostgresDePrueba.CONTRASENA)
                .schemas("catalogo").defaultSchema("catalogo").locations("classpath:db/migration").load().migrate().migrationsExecuted).isZero();
    }

    @Test
    void el_plegado_cubre_cada_letra_con_acento_en_mayuscula_y_minuscula() throws Exception {
        Map<String, String> casos = Map.ofEntries(
                Map.entry("áàâäãå", "aaaaaa"), Map.entry("ÁÀÂÄÃÅ", "aaaaaa"),
                Map.entry("éèêë", "eeee"), Map.entry("ÉÈÊË", "eeee"),
                Map.entry("íìîï", "iiii"), Map.entry("ÍÌÎÏ", "iiii"),
                Map.entry("óòôöõ", "ooooo"), Map.entry("ÓÒÔÖÕ", "ooooo"),
                Map.entry("úùûü", "uuuu"), Map.entry("ÚÙÛÜ", "uuuu"),
                Map.entry("ñÑ", "nn"), Map.entry("çÇ", "cc"), Map.entry("ýÿÝ", "yyy"));
        for (Map.Entry<String, String> caso : casos.entrySet()) {
            assertThat(plegar(caso.getKey())).as(caso.getKey()).isEqualTo(caso.getValue());
        }
    }

    @Test
    void el_plegado_es_minusculas_quita_acentos_sueltos_y_no_toca_lo_demas() throws Exception {
        assertThat(plegar("JABÓN de Barra")).isEqualTo("jabon de barra");
        assertThat(plegar("jabo\u0301n")).as("o + acento combinante (NFD)").isEqualTo("jabon");
        assertThat(plegar("n\u0303")).as("n + tilde combinante").isEqualTo("n");
        assertThat(plegar("PIÑATA")).isEqualTo("pinata");
        assertThat(plegar("100% algodón_1\\2")).as("% _ y \\ quedan tal cual").isEqualTo("100% algodon_1\\2");
        assertThat(plegar("")).isEmpty();
        assertThat(plegar(null)).isNull();
        assertThat(plegar("😀 abc 123")).isEqualTo("😀 abc 123");
        assertThat(plegar("ABC")).isEqualTo("abc");
        assertThat(plegar(plegar("Ñandú ÁÉ"))).as("idempotente").isEqualTo(plegar("Ñandú ÁÉ"));
    }

    @Test
    void f04_el_plegado_quita_las_marcas_combinantes_de_u0300_a_u036f_y_ninguna_otra() throws Exception {
        assertThat(plegar("a\u0300")).as("U+0300, el primero del rango").isEqualTo("a");
        assertThat(plegar("a\u036f")).as("U+036F, el último del rango").isEqualTo("a");
        assertThat(plegar("e\u0301\u0302\u0303")).as("varias marcas seguidas").isEqualTo("e");
        assertThat(plegar("a\u02ff")).as("U+02FF queda: está antes del rango").isEqualTo("a\u02ff");
        assertThat(plegar("a\u0371")).as("U+0371 queda: está después del rango").isEqualTo("a\u0371");
    }

    @Test
    void la_aplicacion_ejecuta_el_plegado_pero_no_puede_cambiarlo_ni_otro_rol_ejecutarlo() throws Exception {
        assertThat(plegar("Á")).isEqualTo("a");
        try (Connection c = PostgresDePrueba.aplicacion(BASE); Statement s = c.createStatement()) {
            assertThatThrownBy(() -> s.execute("CREATE OR REPLACE FUNCTION catalogo.normalizar_busqueda(texto text) RETURNS text LANGUAGE sql AS $$ SELECT texto $$"))
                    .hasMessageContaining("permission denied");
            assertThatThrownBy(() -> s.execute("CREATE INDEX x ON catalogo.producto (nombre)")).hasMessageContaining("must be owner");
            assertThatThrownBy(() -> s.execute("DROP INDEX catalogo.idx_producto_publico_reciente")).hasMessageContaining("must be owner");
        }
        assertThat(EscenarioDeApi.textos(BASE, "SELECT has_function_privilege('public', 'catalogo.normalizar_busqueda(text)', 'EXECUTE')::text"))
                .containsExactly("false");
    }
}
