package mx.rutaluvianos.catalogo.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.domain.error.ErrorDominio;
import mx.rutaluvianos.catalogo.domain.error.NombreDeProductoInvalido;
import mx.rutaluvianos.catalogo.domain.error.StockPorDebajoDeLoReservado;
import mx.rutaluvianos.catalogo.domain.error.TransicionDeProductoInvalida;
import mx.rutaluvianos.catalogo.domain.estado.EstadoProducto;
import mx.rutaluvianos.catalogo.domain.modelo.Articulo;
import mx.rutaluvianos.catalogo.domain.modelo.Producto;

/** El producto y el artículo del dominio (docs/88 P1, P6, P15, P16, P18, P19, P22, P24, P29). */
class ProductoYArticuloTest {

    private static final Instant AHORA = Instant.parse("2026-12-22T10:00:00Z");
    private static final UUID NEGOCIO = UUID.randomUUID();

    private static Producto borrador() {
        return Producto.borrador(UUID.randomUUID(), NEGOCIO, null, "  Tortillas  ", "  ", null, null, null, null, false, false, AHORA);
    }

    private static Producto completo() {
        return Producto.borrador(UUID.randomUUID(), NEGOCIO, UUID.randomUUID(), "Tortillas", "Maíz", new BigDecimal("1.250"),
                new BigDecimal("5"), new BigDecimal("6"), new BigDecimal("7"), true, false, AHORA);
    }

    private static Articulo articulo(String stock) {
        return Articulo.nuevo(UUID.randomUUID(), NEGOCIO, UUID.randomUUID(), "SKU-1", "Kilo", new BigDecimal("25.5"),
                new BigDecimal("12"), new BigDecimal(stock), "kilo", AHORA);
    }

    @Test
    void p1_un_producto_nuevo_siempre_nace_en_borrador_en_su_negocio_aunque_este_incompleto() {
        Producto p = borrador();
        assertThat(p.estado()).isEqualTo(EstadoProducto.BORRADOR);
        assertThat(p.negocioId()).isEqualTo(NEGOCIO);
        assertThat(p.nombre()).isEqualTo("Tortillas");
        assertThat(p.descripcion()).isNull();
        assertThat(p.version()).isZero();
    }

    @Test
    void p24_el_nombre_la_descripcion_y_las_medidas_se_validan() {
        for (String malo : new String[] {null, "", "   ", "Pan\u0000", "Pan\u0007", "Pan\u200b", "P\u0430n", "a".repeat(201)}) {
            assertThatThrownBy(() -> Producto.borrador(UUID.randomUUID(), NEGOCIO, null, malo, null, null, null, null, null, false, false, AHORA))
                    .as("nombre %s", malo).isInstanceOf(NombreDeProductoInvalido.class);
        }
        for (String mala : new String[] {"Hola\u0000", "x".repeat(2001)}) {
            assertThatThrownBy(() -> Producto.borrador(UUID.randomUUID(), NEGOCIO, null, "Ok", mala, null, null, null, null, false, false, AHORA))
                    .as("descripción").isInstanceOf(ErrorDominio.class);
        }
        assertThat(Producto.borrador(UUID.randomUUID(), NEGOCIO, null, "Ok", "Línea 1\nLínea 2", null, null, null, null, false, false, AHORA)
                .descripcion()).isEqualTo("Línea 1\nLínea 2");
        for (String malo : new String[] {"0", "-1", "1.2345", "100000"}) {
            assertThatThrownBy(() -> completo().editar(null, null, null, new BigDecimal(malo), null, null, null, null, null, AHORA)).as("peso %s", malo)
                    .isInstanceOf(ErrorDominio.class);
        }
        for (String malo : new String[] {"0", "-1", "1.234", "1000000"}) {
            assertThatThrownBy(() -> completo().editar(null, null, null, null, new BigDecimal(malo), null, null, null, null, AHORA)).as("alto %s", malo)
                    .isInstanceOf(ErrorDominio.class);
        }
    }

    @Test
    void p6_la_ficha_dice_exactamente_lo_que_le_falta() {
        assertThat(borrador().faltantesDeLaFicha()).hasSize(3).anySatisfy(f -> assertThat(f).containsIgnoringCase("peso"))
                .anySatisfy(f -> assertThat(f).containsIgnoringCase("categor"));
        assertThat(completo().faltantesDeLaFicha()).isEmpty();
        assertThat(completo().editar(null, null, null, null, null, new BigDecimal("3"), null, null, null, AHORA).altoCm()).isEqualByComparingTo("5");
    }

    @Test
    void p29_las_transiciones_permitidas_y_las_que_no() {
        Producto p = completo();
        assertThatThrownBy(() -> p.pausar(AHORA)).isInstanceOf(TransicionDeProductoInvalida.class);
        assertThatThrownBy(() -> p.reactivar(true, AHORA)).isInstanceOf(TransicionDeProductoInvalida.class);
        Producto activo = p.publicar(AHORA);
        assertThat(activo.estado()).isEqualTo(EstadoProducto.ACTIVO);
        assertThatThrownBy(() -> activo.publicar(AHORA)).isInstanceOf(TransicionDeProductoInvalida.class);
        assertThatThrownBy(() -> activo.reactivar(true, AHORA)).isInstanceOf(TransicionDeProductoInvalida.class);
        Producto pausado = activo.pausar(AHORA);
        assertThat(pausado.estado()).isEqualTo(EstadoProducto.PAUSADO);
        assertThatThrownBy(() -> pausado.pausar(AHORA)).isInstanceOf(TransicionDeProductoInvalida.class);
        assertThatThrownBy(() -> pausado.publicar(AHORA)).isInstanceOf(TransicionDeProductoInvalida.class);
        assertThat(pausado.reactivar(true, AHORA).estado()).isEqualTo(EstadoProducto.ACTIVO);
        assertThat(pausado.reactivar(false, AHORA).estado()).isEqualTo(EstadoProducto.AGOTADO);
        Producto agotado = activo.conDisponibilidad(false, AHORA);
        assertThat(agotado.estado()).isEqualTo(EstadoProducto.AGOTADO);
        assertThat(agotado.pausar(AHORA).estado()).isEqualTo(EstadoProducto.PAUSADO);
        assertThatThrownBy(() -> agotado.publicar(AHORA)).isInstanceOf(TransicionDeProductoInvalida.class);
        for (EstadoProducto desde : EstadoProducto.values()) {
            assertThat(desde.puedePasarA(EstadoProducto.BORRADOR)).as("%s -> BORRADOR", desde).isFalse();
            assertThat(desde.puedePasarA(desde)).as("%s -> %s", desde, desde).isFalse();
        }
    }

    @Test
    void p29_la_tabla_completa_de_transiciones_del_estado_es_exactamente_esta() {
        var permitidas = java.util.Map.of(
                EstadoProducto.BORRADOR, java.util.Set.of(EstadoProducto.ACTIVO),
                EstadoProducto.ACTIVO, java.util.Set.of(EstadoProducto.PAUSADO, EstadoProducto.AGOTADO),
                EstadoProducto.PAUSADO, java.util.Set.of(EstadoProducto.ACTIVO, EstadoProducto.AGOTADO),
                EstadoProducto.AGOTADO, java.util.Set.of(EstadoProducto.ACTIVO, EstadoProducto.PAUSADO));
        for (EstadoProducto desde : EstadoProducto.values()) {
            for (EstadoProducto hasta : EstadoProducto.values()) {
                assertThat(desde.puedePasarA(hasta)).as("%s -> %s", desde, hasta).isEqualTo(permitidas.get(desde).contains(hasta));
            }
        }
    }

    @Test
    void p29_pausar_solo_se_puede_desde_activo_o_agotado_y_lo_decide_el_dominio() {
        Producto borrador = completo();
        Producto activo = borrador.publicar(AHORA);
        Producto agotado = activo.conDisponibilidad(false, AHORA);
        Producto pausado = activo.pausar(AHORA);
        assertThatThrownBy(() -> borrador.pausar(AHORA)).isInstanceOf(TransicionDeProductoInvalida.class);
        assertThatThrownBy(() -> pausado.pausar(AHORA)).isInstanceOf(TransicionDeProductoInvalida.class);
        assertThat(activo.pausar(AHORA).estado()).isEqualTo(EstadoProducto.PAUSADO);
        assertThat(agotado.pausar(AHORA).estado()).isEqualTo(EstadoProducto.PAUSADO);
        // Reactivar solo desde PAUSADO; publicar solo desde BORRADOR.
        for (Producto otro : new Producto[] {borrador, activo, agotado}) {
            assertThatThrownBy(() -> otro.reactivar(true, AHORA)).isInstanceOf(TransicionDeProductoInvalida.class);
        }
        for (Producto otro : new Producto[] {activo, agotado, pausado}) {
            assertThatThrownBy(() -> otro.publicar(AHORA)).isInstanceOf(TransicionDeProductoInvalida.class);
        }
    }

    @Test
    void p18_el_estado_se_calcula_por_el_stock_solo_en_los_publicados() {
        Producto activo = completo().publicar(AHORA);
        assertThat(activo.conDisponibilidad(true, AHORA)).isSameAs(activo);
        assertThat(activo.conDisponibilidad(false, AHORA).estado()).isEqualTo(EstadoProducto.AGOTADO);
        assertThat(activo.conDisponibilidad(false, AHORA).conDisponibilidad(true, AHORA).estado()).isEqualTo(EstadoProducto.ACTIVO);
        Producto borrador = completo();
        assertThat(borrador.conDisponibilidad(false, AHORA)).isSameAs(borrador);
        assertThat(borrador.conDisponibilidad(true, AHORA)).isSameAs(borrador);
        Producto pausado = activo.pausar(AHORA);
        assertThat(pausado.conDisponibilidad(false, AHORA)).isSameAs(pausado);
    }

    @Test
    void p15_p16_el_stock_nunca_es_negativo_ni_baja_de_lo_reservado() {
        Articulo a = articulo("5");
        assertThat(a.stockReservado()).isZero();
        assertThat(a.conStock(new BigDecimal("0"), AHORA).stock()).isZero();
        assertThatThrownBy(() -> a.conStock(new BigDecimal("-1"), AHORA)).isInstanceOf(ErrorDominio.class);
        assertThatThrownBy(() -> a.conStock(new BigDecimal("5.5"), AHORA)).isInstanceOf(ErrorDominio.class);
        Articulo reservado = new Articulo(a.id(), a.negocioId(), a.productoId(), a.sku(), a.nombre(), a.precio(), a.costo(), a.moneda(), 5,
                3, a.unidadVenta(), 0, AHORA, AHORA);
        assertThatThrownBy(() -> reservado.conStock(new BigDecimal("2"), AHORA)).isInstanceOf(StockPorDebajoDeLoReservado.class);
        Articulo igual = reservado.conStock(new BigDecimal("3"), AHORA);
        assertThat(igual.stock()).isEqualTo(3);
        assertThat(igual.stockReservado()).as("lo reservado no se toca").isEqualTo(3);
        assertThatThrownBy(() -> new Articulo(a.id(), a.negocioId(), a.productoId(), "S", "N", a.precio(), null, "MXN", 1, 2, "u", 0, AHORA, AHORA))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void p22_el_costo_nunca_sale_en_el_texto_del_articulo_y_la_moneda_es_siempre_mxn() {
        // El costo lleva un punto decimal: un UUID (solo hex y guiones) jamás puede contener «4567.89» por azar.
        Articulo a = Articulo.nuevo(UUID.randomUUID(), NEGOCIO, UUID.randomUUID(), "SKU-1", "Kilo", new BigDecimal("25.5"),
                new BigDecimal("4567.89"), new BigDecimal("5"), "kilo", AHORA);
        assertThat(a.toString()).doesNotContain("4567.89").doesNotContainIgnoringCase("costo")
                .doesNotContain("25.5");
        assertThat(a.moneda()).isEqualTo("MXN");
        assertThat(a.precio().importe()).hasScaleOf(2);
        assertThat(a.costo().importe()).isEqualByComparingTo("4567.89");
    }

    @Test
    void p24_el_sku_el_nombre_y_la_unidad_se_validan_y_el_editar_respeta_lo_que_no_se_manda() {
        for (String malo : new String[] {null, "", "  ", "S\u0000", "S\u200b", "S\u0430", "x".repeat(65)}) {
            assertThatThrownBy(() -> Articulo.nuevo(UUID.randomUUID(), NEGOCIO, UUID.randomUUID(), malo, "N", new BigDecimal("5"), null,
                    BigDecimal.ONE, "pieza", AHORA)).as("sku %s", malo).isInstanceOf(ErrorDominio.class);
            assertThatThrownBy(() -> Articulo.nuevo(UUID.randomUUID(), NEGOCIO, UUID.randomUUID(), "S-1", "N", new BigDecimal("5"), null,
                    BigDecimal.ONE, malo, AHORA)).as("unidad %s", malo).isInstanceOf(ErrorDominio.class);
        }
        Articulo a = articulo("5");
        Articulo editado = a.editar(null, "Medio kilo", null, null, null, AHORA);
        assertThat(editado.nombre()).isEqualTo("Medio kilo");
        assertThat(editado.sku()).isEqualTo(a.sku());
        assertThat(editado.precio()).isEqualTo(a.precio());
        assertThat(editado.costo()).isEqualTo(a.costo());
        assertThat(editado.stock()).isEqualTo(5);
        assertThat(a.editar(null, null, new BigDecimal("30"), new BigDecimal("0"), null, AHORA).costo().importe()).isEqualByComparingTo("0");
    }
}
