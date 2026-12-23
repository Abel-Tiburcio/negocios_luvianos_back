package mx.rutaluvianos.catalogo.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.domain.estado.OrigenDeAuditoria;
import mx.rutaluvianos.catalogo.domain.evento.EventosDeNegocio.Llamada;
import mx.rutaluvianos.catalogo.domain.evento.EventosDeProducto;
import mx.rutaluvianos.catalogo.domain.modelo.Articulo;
import mx.rutaluvianos.catalogo.domain.modelo.LimiteDePlan;
import mx.rutaluvianos.catalogo.domain.modelo.Producto;
import mx.rutaluvianos.catalogo.domain.politica.SaneadorDeDatosAuditados;
import mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria;

/** Lo que queda en el rastro (docs/88 P16, P20, P22): antes y después, y el costo nunca en claro. */
class EventosDeProductoTest {

    private static final Instant AHORA = Instant.parse("2026-12-22T10:00:00Z");
    private static final UUID NEGOCIO = UUID.randomUUID();
    private static final Llamada LLAMADA = new Llamada(UUID.randomUUID(), OrigenDeAuditoria.WEB, "127.0.0.1", "prueba", AHORA);

    private static Articulo articulo(String precio, String costo, String stock) {
        return Articulo.nuevo(UUID.randomUUID(), NEGOCIO, UUID.randomUUID(), "S-1", "Kilo", new BigDecimal(precio),
                costo == null ? null : new BigDecimal(costo), new BigDecimal(stock), "kilo", AHORA);
    }

    @Test
    void p22_el_costo_va_oculto_en_los_datos_y_nulo_si_no_existe() {
        var con = EventosDeProducto.datos(articulo("25.5", "777.77", "3"));
        assertThat(con.get("costo")).isEqualTo("[OCULTO]");
        assertThat(con.toString()).doesNotContain("777.77");
        assertThat(EventosDeProducto.datos(articulo("25.5", null, "3")).get("costo")).isNull();
        assertThat(EventosDeProducto.datos(articulo("25.5", "0", "3")).get("costo")).isEqualTo("[OCULTO]");
    }

    @Test
    void p22_el_saneador_oculta_cualquier_clave_costo_en_cualquier_nivel() {
        var saneado = SaneadorDeDatosAuditados.sanear(java.util.Map.of("costo", "9.99", "nada", java.util.Map.of("Costo", "8.88"), "otro", "ok"));
        assertThat(saneado.toString()).doesNotContain("9.99").doesNotContain("8.88").contains("[OCULTO]").contains("ok");
    }

    @Test
    void p20_el_cambio_de_precio_lleva_el_antes_y_el_despues_con_dos_decimales() {
        Articulo antes = articulo("25.5", "10", "3");
        Articulo despues = antes.editar(null, null, new BigDecimal("30"), null, null, AHORA);
        EventoDeAuditoria evento = EventosDeProducto.articuloCambiado("EDITAR_ARTICULO", LLAMADA, "dueno:x", antes, despues);
        assertThat(evento.datosAntes().get("precio")).isEqualTo("25.50");
        assertThat(evento.datosDespues().get("precio")).isEqualTo("30.00");
        assertThat(evento.datosAntes().toString() + evento.datosDespues()).doesNotContain("10.00");
        assertThat(evento.negocioId()).isEqualTo(NEGOCIO);
        assertThat(evento.entidadId()).isEqualTo(antes.id());
    }

    @Test
    void p16_el_ajuste_de_stock_lleva_antes_despues_motivo_reservado_y_estado_del_producto() {
        Articulo antes = articulo("5", null, "5");
        Articulo despues = antes.conStock(new BigDecimal("0"), AHORA);
        Producto producto = Producto.borrador(antes.productoId(), NEGOCIO, null, "P", null, null, null, null, null, false, false, AHORA);
        EventoDeAuditoria evento = EventosDeProducto.stockAjustado("AJUSTAR_STOCK", LLAMADA, "dueno:x", antes, despues, "Se vendió todo", producto, producto);
        assertThat(evento.datosAntes()).containsEntry("stock", 5).containsEntry("stockReservado", 0);
        assertThat(evento.datosDespues()).containsEntry("stock", 0).containsEntry("motivo", "Se vendió todo");
    }

    @Test
    void p14_los_limites_se_anotan_con_el_antes_nulo_la_primera_vez() {
        LimiteDePlan nuevo = LimiteDePlan.nuevo(NEGOCIO, 10, null, 5, null, AHORA);
        EventoDeAuditoria primera = EventosDeProducto.limitesFijados("FIJAR_LIMITES_DE_PLAN", LLAMADA, "admin", null, nuevo);
        assertThat(primera.datosAntes()).isNullOrEmpty();
        assertThat(primera.datosDespues()).containsEntry("maxProductos", 10).containsEntry("maxUnidades", null);
        EventoDeAuditoria segunda = EventosDeProducto.limitesFijados("FIJAR_LIMITES_DE_PLAN", LLAMADA, "admin", nuevo,
                nuevo.con(20, null, 5, null, AHORA));
        assertThat(segunda.datosAntes()).containsEntry("maxProductos", 10);
        assertThat(segunda.datosDespues()).containsEntry("maxProductos", 20);
    }
}
