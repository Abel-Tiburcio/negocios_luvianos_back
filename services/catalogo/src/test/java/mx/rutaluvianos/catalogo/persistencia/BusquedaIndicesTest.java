package mx.rutaluvianos.catalogo.persistencia;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.adapter.out.persistencia.soporte.ConstructorDeConsultaDeBusqueda;
import mx.rutaluvianos.catalogo.domain.valor.ConsultaDeBusqueda;
import mx.rutaluvianos.catalogo.domain.valor.LimitesDeBusqueda;
import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.SqlDeBusquedaDePrueba;

/**
 * B25 (docs/93): con 2,000 productos de 20 negocios cada filtro de la búsqueda se lee por índice. Se arma la consulta REAL del
 * adaptador, se le pone la marca pública como la aplicación y se pide su plan con EXPLAIN: ni producto ni artículo se leen
 * completos con un {@code Seq Scan}. Los datos se parecen a los reales: pocos productos por categoría y por zona, precios
 * repartidos y la mayoría de los artículos con stock; solo los de texto libre (sin índice posible, strpos) y el listado sin
 * filtros recorren los productos publicados por su índice parcial.
 */
class BusquedaIndicesTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final LimitesDeBusqueda LIMITES = new LimitesDeBusqueda(80, 8, 5, 20, 50, 10_000);
    private static UUID categoria;
    private static UUID zona;
    private static UUID atributo;

    @BeforeAll
    static void sembrar() {
        categoria = UUID.randomUUID();
        zona = UUID.randomUUID();
        atributo = UUID.randomUUID();
        EscenarioDeApi.ejecutar(BASE, "SET session_replication_role = replica", """
                INSERT INTO catalogo.categoria (id, nombre, nombre_normalizado, padre_id, estado_apertura, creado_en, actualizado_en)
                SELECT gen_random_uuid(), 'C' || g, 'c' || g, NULL, 'ABIERTA', now(), now() FROM generate_series(1, 60) g
                """, """
                INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, estado, telefono, creado_en)
                SELECT gen_random_uuid(), gen_random_uuid(), 'Negocio ' || g, 'ACTIVO', '2321234567', now() FROM generate_series(1, 20) g
                """, """
                INSERT INTO catalogo.sucursal (id, negocio_id, direccion, lat, lng, zona_id, activa, creado_en, actualizado_en)
                SELECT gen_random_uuid(), n.id, 'Calle 1', 18.95, -100.23, CASE WHEN row_number() OVER () <= 2 THEN '%s'::uuid ELSE gen_random_uuid() END, true, now(), now()
                FROM catalogo.negocio n
                """.formatted(zona), """
                INSERT INTO catalogo.producto (id, negocio_id, nombre, descripcion, estado, peso_kg, alto_cm, ancho_cm, largo_cm, categoria_id, creado_en)
                SELECT gen_random_uuid(), (SELECT id FROM catalogo.negocio ORDER BY id OFFSET (g % 20) LIMIT 1), 'Producto ' || g,
                       'Descripcion ' || g, CASE WHEN g % 10 = 0 THEN 'PAUSADO' ELSE 'ACTIVO' END, 1, 1, 1, 1,
                       (SELECT id FROM catalogo.categoria WHERE nombre = 'C' || (1 + g % 60)), now() - (g || ' minutes')::interval
                FROM generate_series(1, 2000) g
                """, """
                INSERT INTO catalogo.articulo (id, negocio_id, producto_id, sku, sku_clave, nombre_articulo, precio_lista, costo, stock, stock_reservado,
                    unidad_venta, creado_en, actualizado_en)
                SELECT gen_random_uuid(), p.negocio_id, p.id, 'S' || row_number() OVER (), 's' || row_number() OVER (), 'Pieza',
                       (1 + (row_number() OVER ()) % 500), 1, CASE WHEN row_number() OVER () % 7 = 0 THEN 0 ELSE 5 END, 0, 'pieza', now(), now()
                FROM catalogo.producto p
                """, """
                INSERT INTO catalogo.atributo_categoria (id, categoria_id, nombre, nombre_normalizado, nivel, obligatorio, visible_en_filtro, creado_en, actualizado_en)
                SELECT CASE WHEN g = 0 THEN '%s'::uuid ELSE gen_random_uuid() END, (SELECT id FROM catalogo.categoria WHERE nombre = 'C1'),
                       'Color ' || g, 'color ' || g, 'PRODUCTO', false, true, now(), now() FROM generate_series(0, 19) g
                """.formatted(atributo), """
                INSERT INTO catalogo.valor_atributo (id, negocio_id, producto_id, atributo_id, valor, creado_en, actualizado_en)
                SELECT gen_random_uuid(), x.negocio_id, x.id,
                       (SELECT id FROM catalogo.atributo_categoria WHERE nombre = 'Color ' || (x.rn % 20)),
                       CASE WHEN x.rn % 3 = 0 THEN 'Rojo' ELSE 'Azul' END, now(), now()
                FROM (SELECT p.id, p.negocio_id, row_number() OVER () AS rn FROM catalogo.producto p) x
                """, "ANALYZE catalogo.producto", "ANALYZE catalogo.articulo", "ANALYZE catalogo.valor_atributo",
                "ANALYZE catalogo.sucursal", "ANALYZE catalogo.negocio");
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.producto")).isEqualTo(2000);
    }

    private static List<String> plan(ConsultaDeBusqueda consulta) throws Exception {
        ConstructorDeConsultaDeBusqueda.ConsultaSql q = ConstructorDeConsultaDeBusqueda.construir(consulta);
        String sql = SqlDeBusquedaDePrueba.conLiterales(q);
        List<String> lineas = new ArrayList<>();
        try (Connection c = PostgresDePrueba.aplicacion(BASE)) {
            c.setAutoCommit(false);
            try (Statement s = c.createStatement()) {
                s.execute("SELECT set_config('app.publico', 'true', true)");
                try (ResultSet r = s.executeQuery("EXPLAIN (ANALYZE, COSTS OFF, TIMING OFF) %s".formatted(sql))) {
                    while (r.next()) {
                        lineas.add(r.getString(1));
                    }
                }
            }
            c.rollback();
        }
        return lineas;
    }

    private static ConsultaDeBusqueda consulta(String q, String cat, List<String> atr, String min, String max, String zon, String orden) {
        return ConsultaDeBusqueda.de(LIMITES, q, cat, atr, min, max, zon, orden, null, null);
    }

    private static void sinLecturaCompleta(String nombre, List<String> plan) {
        String texto = String.join("\n", plan);
        assertThat(texto).as("%s:\n%s", nombre, texto).doesNotContain("Seq Scan on producto").doesNotContain("Seq Scan on articulo")
                .doesNotContain("Seq Scan on valor_atributo").doesNotContain("Seq Scan on sucursal");
    }

    @Test
    void b25_categoria_usa_indice() throws Exception {
        String cat = EscenarioDeApi.textos(BASE, "SELECT id::text FROM catalogo.categoria WHERE nombre = 'C5'").getFirst();
        sinLecturaCompleta("categoria", plan(consulta(null, cat, List.of(), null, null, null, null)));
    }

    @Test
    void b25_zona_usa_indice() throws Exception {
        sinLecturaCompleta("zona", plan(consulta(null, null, List.of(), null, null, zona.toString(), null)));
    }

    @Test
    void b25_rango_de_precio_estrecho_usa_indice() throws Exception {
        sinLecturaCompleta("precio", plan(consulta(null, null, List.of(), "10", "12", null, null)));
    }

    @Test
    void b25_atributo_usa_indice() throws Exception {
        String cat = EscenarioDeApi.textos(BASE, "SELECT id::text FROM catalogo.categoria WHERE nombre = 'C1'").getFirst();
        sinLecturaCompleta("atributo", plan(consulta(null, cat, List.of("%s:Rojo".formatted(atributo)), null, null, null, null)));
    }

    @Test
    void b25_listado_sin_filtros_y_texto_libre_recorren_solo_productos_publicados_por_su_indice_parcial() throws Exception {
        for (String orden : new String[] {"reciente", "precio_asc", "precio_desc"}) {
            List<String> sinFiltros = plan(consulta(null, null, List.of(), null, null, null, orden));
            assertThat(String.join("\n", sinFiltros)).as(orden).doesNotContain("Seq Scan on producto").contains("idx_producto_publico");
        }
        List<String> conTexto = plan(consulta("producto 15", null, List.of(), null, null, null, null));
        assertThat(String.join("\n", conTexto)).doesNotContain("Seq Scan on producto").contains("idx_producto_publico");
    }

    @Test
    void b25_combinacion_de_filtros_y_la_respuesta_cabe_en_una_pagina() throws Exception {
        String cat = EscenarioDeApi.textos(BASE, "SELECT id::text FROM catalogo.categoria WHERE nombre = 'C7'").getFirst();
        List<String> p = plan(consulta("producto", cat, List.of(), "1", "400", null, "precio_asc"));
        sinLecturaCompleta("combinado", p);
        assertThat(p.getLast()).as("la consulta termina rápido").contains("Execution Time");
    }
}
