package mx.rutaluvianos.catalogo.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.domain.error.LimiteDePlanExcedido;
import mx.rutaluvianos.catalogo.domain.error.PlanNoConfigurado;
import mx.rutaluvianos.catalogo.domain.error.ProductoNoPublicable;
import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;
import mx.rutaluvianos.catalogo.domain.estado.NivelDeAtributo;
import mx.rutaluvianos.catalogo.domain.modelo.Articulo;
import mx.rutaluvianos.catalogo.domain.modelo.AtributoDeCategoria;
import mx.rutaluvianos.catalogo.domain.modelo.LimiteDePlan;
import mx.rutaluvianos.catalogo.domain.modelo.Producto;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeLimitesDePlan;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDePublicacion;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeValoresDeAtributo;
import mx.rutaluvianos.catalogo.domain.valor.NombreDeCatalogo;

/** Límites del plan, publicación y valores de atributo (docs/88 P7, P9, P10 a P13). Ningún número del plan está en el código. */
class PoliticasDeProductosTest {

    private static final Instant AHORA = Instant.parse("2026-12-22T10:00:00Z");
    private static final UUID NEGOCIO = UUID.randomUUID();

    private static LimiteDePlan plan(Integer productos, Integer unidades) {
        return LimiteDePlan.nuevo(NEGOCIO, productos, unidades, null, null, AHORA);
    }

    @Test
    void p10_el_borde_exacto_de_productos_9_de_10_cabe_10_de_10_no() {
        LimiteDePlan diez = plan(10, null);
        assertThatCode(() -> PoliticaDeLimitesDePlan.exigirQueCabeUnProducto(diez, 0)).doesNotThrowAnyException();
        assertThatCode(() -> PoliticaDeLimitesDePlan.exigirQueCabeUnProducto(diez, 9)).doesNotThrowAnyException();
        assertThatThrownBy(() -> PoliticaDeLimitesDePlan.exigirQueCabeUnProducto(diez, 10)).isInstanceOf(LimiteDePlanExcedido.class)
                .hasMessageContaining("10");
        assertThatThrownBy(() -> PoliticaDeLimitesDePlan.exigirQueCabeUnProducto(diez, 11)).isInstanceOf(LimiteDePlanExcedido.class);
    }

    @Test
    void p11_el_borde_exacto_de_unidades_48_mas_2_cabe_48_mas_3_no() {
        LimiteDePlan cincuenta = plan(null, 50);
        assertThatCode(() -> PoliticaDeLimitesDePlan.exigirQueCabenUnidades(cincuenta, 48, 2)).doesNotThrowAnyException();
        assertThatThrownBy(() -> PoliticaDeLimitesDePlan.exigirQueCabenUnidades(cincuenta, 48, 3)).isInstanceOf(LimiteDePlanExcedido.class)
                .hasMessageContaining("50");
        assertThatThrownBy(() -> PoliticaDeLimitesDePlan.exigirQueCabenUnidades(cincuenta, 48, 5)).isInstanceOf(LimiteDePlanExcedido.class);
        // Quitar o no agregar nada nunca se rechaza, aunque el plan se haya reducido por debajo de lo que hay.
        assertThatCode(() -> PoliticaDeLimitesDePlan.exigirQueCabenUnidades(cincuenta, 80, 0)).doesNotThrowAnyException();
        assertThatCode(() -> PoliticaDeLimitesDePlan.exigirQueCabenUnidades(cincuenta, 80, -5)).doesNotThrowAnyException();
    }

    @Test
    void p12_sin_plan_no_se_crea_nada() {
        assertThatThrownBy(() -> PoliticaDeLimitesDePlan.exigirQueCabeUnProducto(null, 0)).isInstanceOf(PlanNoConfigurado.class);
        assertThatThrownBy(() -> PoliticaDeLimitesDePlan.exigirQueCabenUnidades(null, 0, 1)).isInstanceOf(PlanNoConfigurado.class);
        assertThatThrownBy(() -> PoliticaDeLimitesDePlan.exigirQueCabenUnidades(null, 0, 0)).isInstanceOf(PlanNoConfigurado.class);
        assertThatThrownBy(() -> PoliticaDeLimitesDePlan.exigirPlan(null)).isInstanceOf(PlanNoConfigurado.class);
    }

    @Test
    void p13_un_limite_nulo_es_sin_limite_y_cero_impide_crear() {
        LimiteDePlan sinLimite = plan(null, null);
        assertThatCode(() -> PoliticaDeLimitesDePlan.exigirQueCabeUnProducto(sinLimite, Integer.MAX_VALUE)).doesNotThrowAnyException();
        assertThatCode(() -> PoliticaDeLimitesDePlan.exigirQueCabenUnidades(sinLimite, 1_000_000, 1_000_000)).doesNotThrowAnyException();
        LimiteDePlan cero = plan(0, 0);
        assertThatThrownBy(() -> PoliticaDeLimitesDePlan.exigirQueCabeUnProducto(cero, 0)).isInstanceOf(LimiteDePlanExcedido.class);
        assertThatThrownBy(() -> PoliticaDeLimitesDePlan.exigirQueCabenUnidades(cero, 0, 1)).isInstanceOf(LimiteDePlanExcedido.class);
        assertThatCode(() -> PoliticaDeLimitesDePlan.exigirQueCabenUnidades(cero, 0, 0)).doesNotThrowAnyException();
    }

    @Test
    void p14_los_limites_no_aceptan_negativos() {
        assertThatThrownBy(() -> plan(-1, null)).isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> plan(null, -5)).isInstanceOf(RuntimeException.class);
        LimiteDePlan nuevo = plan(5, 5).con(7, null, 1, 2, AHORA.plusSeconds(1));
        assertThat(nuevo.maxProductos()).isEqualTo(7);
        assertThat(nuevo.maxUnidades()).isNull();
        assertThat(nuevo.negocioId()).isEqualTo(NEGOCIO);
        assertThat(nuevo.creadoEn()).isEqualTo(AHORA);
    }

    // -------------------------------------------------------------- publicación

    private static Producto completo(UUID categoria) {
        return Producto.borrador(UUID.randomUUID(), NEGOCIO, categoria, "Galletas", null, new BigDecimal("1"), new BigDecimal("1"),
                new BigDecimal("1"), new BigDecimal("1"), false, false, AHORA);
    }

    private static Articulo articulo(String stock) {
        return Articulo.nuevo(UUID.randomUUID(), NEGOCIO, UUID.randomUUID(), "S-%s".formatted(UUID.randomUUID()), "Paquete",
                new BigDecimal("5"), null, new BigDecimal(stock), "pieza", AHORA);
    }

    private static AtributoDeCategoria atributo(String nombre, NivelDeAtributo nivel, boolean obligatorio) {
        return new AtributoDeCategoria(UUID.randomUUID(), UUID.randomUUID(), NombreDeCatalogo.de(nombre), nivel, obligatorio, false,
                0L, AHORA, AHORA);
    }

    @Test
    void p9_publicar_exige_un_articulo_con_stock() {
        Producto p = completo(UUID.randomUUID());
        assertThatThrownBy(() -> PoliticaDePublicacion.exigirPublicable(p, List.of(), List.of(), Set.of(), Map.of(), true))
                .isInstanceOf(ProductoNoPublicable.class).hasMessageContaining("artículo");
        assertThatThrownBy(() -> PoliticaDePublicacion.exigirPublicable(p, List.of(articulo("0")), List.of(), Set.of(), Map.of(), true))
                .isInstanceOf(ProductoNoPublicable.class);
        assertThatCode(() -> PoliticaDePublicacion.exigirPublicable(p, List.of(articulo("0"), articulo("1")), List.of(), Set.of(), Map.of(), true))
                .doesNotThrowAnyException();
        // Un producto ya publicado que se edita puede estar sin stock.
        assertThatCode(() -> PoliticaDePublicacion.exigirPublicable(p, List.of(articulo("0")), List.of(), Set.of(), Map.of(), false))
                .doesNotThrowAnyException();
    }

    @Test
    void p6_p7_se_acumula_todo_lo_que_falta_y_los_atributos_obligatorios_se_nombran() {
        Producto vacio = Producto.borrador(UUID.randomUUID(), NEGOCIO, null, "Vacío", null, null, null, null, null, false, false, AHORA);
        assertThatThrownBy(() -> PoliticaDePublicacion.exigirPublicable(vacio, List.of(), List.of(), Set.of(), Map.of(), true))
                .isInstanceOfSatisfying(ProductoNoPublicable.class, e -> assertThat(e.faltantes()).hasSize(4));
        Producto p = completo(UUID.randomUUID());
        Articulo a = articulo("2");
        Articulo b = articulo("0");
        AtributoDeCategoria marca = atributo("Marca", NivelDeAtributo.PRODUCTO, true);
        AtributoDeCategoria sabor = atributo("Sabor", NivelDeAtributo.ARTICULO, true);
        AtributoDeCategoria nota = atributo("Nota", NivelDeAtributo.PRODUCTO, false);
        List<AtributoDeCategoria> atributos = List.of(marca, sabor, nota);
        assertThatThrownBy(() -> PoliticaDePublicacion.exigirPublicable(p, List.of(a, b), atributos, Set.of(), Map.of(), true))
                .isInstanceOfSatisfying(ProductoNoPublicable.class, e -> assertThat(e.getMessage()).contains("Marca").contains("Sabor").doesNotContain("Nota"));
        // El de nivel artículo se pide en TODOS los artículos.
        assertThatThrownBy(() -> PoliticaDePublicacion.exigirPublicable(p, List.of(a, b), atributos, Set.of(marca.id()),
                Map.of(a.id(), Set.of(sabor.id())), true))
                .isInstanceOfSatisfying(ProductoNoPublicable.class, e -> assertThat(e.getMessage()).doesNotContain("Marca").contains("Sabor"));
        assertThatCode(() -> PoliticaDePublicacion.exigirPublicable(p, List.of(a, b), atributos, Set.of(marca.id()),
                Map.of(a.id(), Set.of(sabor.id()), b.id(), Set.of(sabor.id())), true)).doesNotThrowAnyException();
    }

    @Test
    void p24_los_valores_de_atributo_se_validan_por_nivel_pertenencia_repeticion_y_texto() {
        AtributoDeCategoria marca = atributo("Marca", NivelDeAtributo.PRODUCTO, false);
        AtributoDeCategoria sabor = atributo("Sabor", NivelDeAtributo.ARTICULO, false);
        List<AtributoDeCategoria> aplicables = List.of(marca, sabor);
        var valores = PoliticaDeValoresDeAtributo.validar(List.of(Map.entry(marca.id(), "  Marinela ")), aplicables, NivelDeAtributo.PRODUCTO, UUID::randomUUID);
        assertThat(valores).singleElement().satisfies(v -> {
            assertThat(v.valor()).isEqualTo("Marinela");
            assertThat(v.atributoId()).isEqualTo(marca.id());
        });
        for (var pedido : List.of(
                List.of(Map.entry(sabor.id(), "x")),
                List.of(Map.entry(UUID.randomUUID(), "x")),
                List.of(Map.entry(marca.id(), "a"), Map.entry(marca.id(), "b")),
                List.of(Map.entry(marca.id(), " ")),
                List.of(Map.entry(marca.id(), "a\u0000")),
                List.of(Map.entry(marca.id(), "a".repeat(201))))) {
            assertThatThrownBy(() -> PoliticaDeValoresDeAtributo.validar(pedido, aplicables, NivelDeAtributo.PRODUCTO, UUID::randomUUID))
                    .as("%s", pedido).isInstanceOf(RuntimeException.class);
        }
        assertThatThrownBy(() -> PoliticaDeValoresDeAtributo.validar(List.of(Map.entry(marca.id(), "x")), aplicables, NivelDeAtributo.ARTICULO,
                UUID::randomUUID)).isInstanceOf(SolicitudDeCatalogoInvalida.class);
    }
}
