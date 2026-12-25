package mx.rutaluvianos.catalogo.persistencia;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import mx.rutaluvianos.catalogo.bootstrap.GuardiaDeAislamiento;
import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;

/**
 * B24 (docs/93): la guardia de arranque vigila cada pieza de la V6 con el mismo rigor que la V4 y la V5: las políticas de lectura
 * pública de {@code valor_atributo} y {@code sucursal}, la función de plegado de texto y los siete índices de la búsqueda. A una
 * base migrada se le estropea UNA cosa como superusuario y el servicio no arranca; la base sin tocar sí arranca.
 */
class GuardiaDeAislamientoBusquedaTest {

    private static void arrancar(String base) {
        DriverManagerDataSource fuente = new DriverManagerDataSource(PostgresDePrueba.url(base),
                PostgresDePrueba.APLICACION, PostgresDePrueba.CONTRASENA);
        new GuardiaDeAislamiento(new JdbcTemplate(fuente)).afterSingletonsInstantiated();
    }

    private static Arguments caso(String nombre, String fragmento, String... sentencias) {
        return Arguments.of(nombre, fragmento, sentencias);
    }

    private static String sustituirPolitica(String tabla, String usando) {
        return "DROP POLICY lectura_publica ON catalogo.%s".formatted(tabla);
    }

    private static String funcionDePlegado(String cuerpo) {
        return "CREATE OR REPLACE FUNCTION catalogo.normalizar_busqueda(texto text) RETURNS text LANGUAGE sql IMMUTABLE PARALLEL SAFE AS $$ %s $$"
                .formatted(cuerpo);
    }

    static Stream<Arguments> desviaciones() {
        return Stream.of(
                // --- lectura pública de valor_atributo
                caso("B24a valor_atributo sin lectura publica", "politica valor_atributo.lectura_publica",
                        sustituirPolitica("valor_atributo", "")),
                caso("B24b valor_atributo con lectura abierta", "valor_atributo.lectura_publica",
                        sustituirPolitica("valor_atributo", ""),
                        "CREATE POLICY lectura_publica ON catalogo.valor_atributo FOR SELECT USING (true)"),
                caso("B24c valor_atributo sin la marca", "valor_atributo.lectura_publica",
                        sustituirPolitica("valor_atributo", ""),
                        "CREATE POLICY lectura_publica ON catalogo.valor_atributo FOR SELECT USING (EXISTS (SELECT 1 FROM catalogo.producto p WHERE p.id = valor_atributo.producto_id) OR EXISTS (SELECT 1 FROM catalogo.articulo a WHERE a.id = valor_atributo.articulo_id))"),
                caso("B24d valor_atributo solo con la marca (sin mirar lo publicado)", "valor_atributo.lectura_publica",
                        sustituirPolitica("valor_atributo", ""),
                        "CREATE POLICY lectura_publica ON catalogo.valor_atributo FOR SELECT USING (catalogo.publico_activo())"),
                caso("B24e valor_atributo que ignora los articulos", "valor_atributo.lectura_publica",
                        sustituirPolitica("valor_atributo", ""),
                        "CREATE POLICY lectura_publica ON catalogo.valor_atributo FOR SELECT USING (catalogo.publico_activo() AND EXISTS (SELECT 1 FROM catalogo.producto p WHERE p.id = valor_atributo.producto_id))"),
                caso("B24f valor_atributo tambien para escribir", "politica valor_atributo.lectura_publica",
                        sustituirPolitica("valor_atributo", ""),
                        "CREATE POLICY lectura_publica ON catalogo.valor_atributo FOR ALL USING (catalogo.publico_activo() AND (EXISTS (SELECT 1 FROM catalogo.producto p WHERE p.id = valor_atributo.producto_id) OR EXISTS (SELECT 1 FROM catalogo.articulo a WHERE a.id = valor_atributo.articulo_id)))"),
                caso("B24g politica extra en valor_atributo", "valor_atributo.extra",
                        "CREATE POLICY extra ON catalogo.valor_atributo FOR SELECT USING (true)"),
                // --- lectura pública de sucursal
                caso("B24h sucursal sin lectura publica", "politica sucursal.lectura_publica",
                        sustituirPolitica("sucursal", "")),
                caso("B24i sucursal con lectura abierta", "sucursal.lectura_publica",
                        sustituirPolitica("sucursal", ""),
                        "CREATE POLICY lectura_publica ON catalogo.sucursal FOR SELECT USING (true)"),
                caso("B24j sucursal sin exigir que este activa", "sucursal.lectura_publica",
                        sustituirPolitica("sucursal", ""),
                        "CREATE POLICY lectura_publica ON catalogo.sucursal FOR SELECT USING (catalogo.publico_activo() AND EXISTS (SELECT 1 FROM catalogo.negocio n WHERE n.id = sucursal.negocio_id AND n.estado = 'ACTIVO'))"),
                caso("B24k sucursal sin mirar el negocio", "sucursal.lectura_publica",
                        sustituirPolitica("sucursal", ""),
                        "CREATE POLICY lectura_publica ON catalogo.sucursal FOR SELECT USING (catalogo.publico_activo() AND activa)"),
                caso("B24l sucursal de negocios en cualquier estado", "sucursal.lectura_publica",
                        sustituirPolitica("sucursal", ""),
                        "CREATE POLICY lectura_publica ON catalogo.sucursal FOR SELECT USING (catalogo.publico_activo() AND activa AND EXISTS (SELECT 1 FROM catalogo.negocio n WHERE n.id = sucursal.negocio_id))"),
                caso("B24m sucursal sin la marca", "sucursal.lectura_publica",
                        sustituirPolitica("sucursal", ""),
                        "CREATE POLICY lectura_publica ON catalogo.sucursal FOR SELECT USING (activa AND EXISTS (SELECT 1 FROM catalogo.negocio n WHERE n.id = sucursal.negocio_id AND n.estado = 'ACTIVO'))"),
                // --- función de plegado
                caso("B24n sin la funcion de plegado", "normalizar_busqueda",
                        "DROP INDEX catalogo.idx_valor_atributo_filtro", "DROP FUNCTION catalogo.normalizar_busqueda(text)"),
                caso("B24o plegado que ya no quita acentos", "normalizar_busqueda",
                        funcionDePlegado("SELECT lower(texto)")),
                caso("B24p plegado volatil", "normalizar_busqueda",
                        "ALTER FUNCTION catalogo.normalizar_busqueda(text) VOLATILE"),
                caso("G03 plegado que ya no es PARALLEL SAFE", "normalizar_busqueda",
                        "ALTER FUNCTION catalogo.normalizar_busqueda(text) PARALLEL UNSAFE"),
                caso("G03b plegado PARALLEL RESTRICTED", "normalizar_busqueda",
                        "ALTER FUNCTION catalogo.normalizar_busqueda(text) PARALLEL RESTRICTED"),
                caso("B24q plegado con SECURITY DEFINER", "normalizar_busqueda",
                        "ALTER FUNCTION catalogo.normalizar_busqueda(text) SECURITY DEFINER"),
                caso("B24r plegado con search_path propio", "normalizar_busqueda",
                        "ALTER FUNCTION catalogo.normalizar_busqueda(text) SET search_path = public"),
                caso("B24s plegado ejecutable por todos", "normalizar_busqueda",
                        "GRANT EXECUTE ON FUNCTION catalogo.normalizar_busqueda(text) TO PUBLIC"),
                caso("B24t plegado que la aplicacion no puede ejecutar", "normalizar_busqueda",
                        "REVOKE EXECUTE ON FUNCTION catalogo.normalizar_busqueda(text) FROM catalogo_aplicacion"),
                caso("B24u plegado que ya no agrupa la n con tilde", "normalizar_busqueda",
                        funcionDePlegado("SELECT regexp_replace(lower(translate(texto, 'ÁÀÂÄÃÅáàâäãåÉÈÊËéèêëÍÌÎÏíìîïÓÒÔÖÕóòôöõÚÙÛÜúùûüÇçÝýÿ', 'AAAAAAaaaaaaEEEEeeeeIIIIiiiiOOOOOoooooUUUUuuuuCcYyy')), '[\\u0300-\\u036f]', '', 'g')")),
                // --- índices
                caso("B24v sin indice de productos recientes", "indice de busqueda idx_producto_publico_reciente",
                        "DROP INDEX catalogo.idx_producto_publico_reciente"),
                caso("B24w productos recientes sin la condicion de estado", "indice de busqueda idx_producto_publico_reciente",
                        "DROP INDEX catalogo.idx_producto_publico_reciente",
                        "CREATE INDEX idx_producto_publico_reciente ON catalogo.producto (creado_en DESC, id DESC)"),
                caso("B24x sin indice por categoria", "indice de busqueda idx_producto_publico_categoria",
                        "DROP INDEX catalogo.idx_producto_publico_categoria"),
                caso("B24y indice por categoria sin el orden", "indice de busqueda idx_producto_publico_categoria",
                        "DROP INDEX catalogo.idx_producto_publico_categoria",
                        "CREATE INDEX idx_producto_publico_categoria ON catalogo.producto (categoria_id) WHERE estado = 'ACTIVO'"),
                caso("B24z sin indice por negocio", "indice de busqueda idx_producto_publico_negocio",
                        "DROP INDEX catalogo.idx_producto_publico_negocio"),
                caso("B24aa sin indice de articulos disponibles", "indice de busqueda idx_articulo_disponible",
                        "DROP INDEX catalogo.idx_articulo_disponible"),
                caso("B24ab articulos disponibles con otra condicion", "indice de busqueda idx_articulo_disponible",
                        "DROP INDEX catalogo.idx_articulo_disponible",
                        "CREATE INDEX idx_articulo_disponible ON catalogo.articulo (producto_id) INCLUDE (precio_lista) WHERE stock > 0"),
                caso("B24ac sin indice por precio", "indice de busqueda idx_articulo_disponible_precio",
                        "DROP INDEX catalogo.idx_articulo_disponible_precio"),
                caso("B24ad indice por precio sin la condicion", "indice de busqueda idx_articulo_disponible_precio",
                        "DROP INDEX catalogo.idx_articulo_disponible_precio",
                        "CREATE INDEX idx_articulo_disponible_precio ON catalogo.articulo (precio_lista, producto_id)"),
                caso("B24ae sin indice de zona", "indice de busqueda idx_sucursal_zona",
                        "DROP INDEX catalogo.idx_sucursal_zona"),
                caso("B24af indice de zona con columnas al reves", "indice de busqueda idx_sucursal_zona",
                        "DROP INDEX catalogo.idx_sucursal_zona",
                        "CREATE INDEX idx_sucursal_zona ON catalogo.sucursal (negocio_id, zona_id) WHERE activa"),
                caso("B24ag sin indice de atributos", "indice de busqueda idx_valor_atributo_filtro",
                        "DROP INDEX catalogo.idx_valor_atributo_filtro"),
                caso("B24ah indice de atributos sin el plegado", "indice de busqueda idx_valor_atributo_filtro",
                        "DROP INDEX catalogo.idx_valor_atributo_filtro",
                        "CREATE INDEX idx_valor_atributo_filtro ON catalogo.valor_atributo (atributo_id, valor)"),
                caso("B24ai indice invalido", "indice de busqueda idx_producto_publico_negocio",
                        "UPDATE pg_index SET indisvalid = false WHERE indexrelid = 'catalogo.idx_producto_publico_negocio'::regclass"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("desviaciones")
    void b24_una_desviacion_en_la_v6_impide_arrancar(String nombre, String fragmento, String[] sentencias) {
        String base = PostgresDePrueba.baseMigrada();
        EscenarioDeApi.ejecutar(base, sentencias);
        assertThatThrownBy(() -> arrancar(base)).as(nombre).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(fragmento);
    }

    @Test
    void b24_la_base_migrada_con_la_v6_arranca() {
        assertThatCode(() -> arrancar(PostgresDePrueba.baseMigrada())).doesNotThrowAnyException();
    }
}
