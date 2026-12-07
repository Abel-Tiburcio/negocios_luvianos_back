package mx.rutaluvianos.identidad.domain.modelo;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import mx.rutaluvianos.identidad.domain.estado.NivelConfianza;
import mx.rutaluvianos.identidad.domain.politica.UmbralNivel;
import mx.rutaluvianos.identidad.domain.valor.Dinero;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.error.CalificacionInvalida;
import mx.rutaluvianos.identidad.domain.error.ErrorDominio;
import mx.rutaluvianos.identidad.domain.error.MontoInvalido;

class UsuarioNivelConfianzaTest {

    private static final Instant AHORA = UsuarioDePrueba.REGISTRO;

    @Test
    @DisplayName("Una cuenta nueva es nivel 0")
    void nivelInicialNuevo() {
        Usuario usuario = UsuarioDePrueba.activo();
        assertEquals(NivelConfianza.NUEVO, usuario.nivelConfianza());
        assertEquals(NivelConfianza.NUEVO, usuario.calcularNivelConfianza(UsuarioDePrueba.umbrales(), AHORA));
    }

    @Test
    @DisplayName("H-02: registrarPedidoEntregado recalcula el nivel en la misma llamada")
    void registrarPedidoEntregadoRecalculaElNivel() {
        Usuario usuario = UsuarioDePrueba.activo();
        Instant cienDias = AHORA.plus(100, ChronoUnit.DAYS);

        for (int i = 0; i < 5; i++) {
            usuario.registrarPedidoEntregado(Dinero.pesos(300), cienDias, UsuarioDePrueba.umbrales());
        }

        assertAll(
                () -> assertEquals(NivelConfianza.CONFIABLE, usuario.nivelConfianza()),
                () -> assertEquals(cienDias, usuario.actualizadoEn()),
                () -> assertEquals(5, usuario.pedidosEntregados()),
                () -> assertEquals(Dinero.pesos(1500), usuario.montoCompradoTotal()));
    }

    @Test
    @DisplayName("Con monto, entregas y antiguedad suficientes el calculo da Confiable")
    void subeNivelConLosUmbralesRecibidos() {
        Usuario usuario = UsuarioDePrueba.activo();
        for (int i = 0; i < 5; i++) {
            usuario.registrarPedidoEntregado(Dinero.pesos(300), AHORA, Map.of());
        }

        NivelConfianza nivel = usuario.calcularNivelConfianza(UsuarioDePrueba.umbrales(),
                AHORA.plus(100, ChronoUnit.DAYS));

        assertAll(
                () -> assertEquals(NivelConfianza.CONFIABLE, nivel),
                () -> assertEquals(5, usuario.pedidosEntregados()),
                () -> assertEquals(Dinero.pesos(1500), usuario.montoCompradoTotal()));
    }

    @Test
    @DisplayName("Sin los 90 dias de antiguedad no alcanza el nivel aunque tenga el monto")
    void noSubeSinAntiguedad() {
        Usuario usuario = UsuarioDePrueba.activo();
        for (int i = 0; i < 5; i++) {
            usuario.registrarPedidoEntregado(Dinero.pesos(300), AHORA, Map.of());
        }

        assertEquals(NivelConfianza.NUEVO,
                usuario.calcularNivelConfianza(UsuarioDePrueba.umbrales(), AHORA.plus(30, ChronoUnit.DAYS)));
    }

    @Test
    @DisplayName("Sin las 5 entregas no alcanza el nivel aunque tenga el monto")
    void noSubeSinEntregas() {
        Usuario usuario = UsuarioDePrueba.activo();
        usuario.registrarPedidoEntregado(Dinero.pesos(2000), AHORA, Map.of());

        assertEquals(NivelConfianza.NUEVO,
                usuario.calcularNivelConfianza(UsuarioDePrueba.umbrales(), AHORA.plus(200, ChronoUnit.DAYS)));
    }

    @Test
    @DisplayName("Los montos no estan en el codigo: con umbrales chicos sube de inmediato")
    void umbralesLleganPorParametro() {
        Usuario usuario = UsuarioDePrueba.activo();
        Map<NivelConfianza, UmbralNivel> configurados = Map.of(
                NivelConfianza.CONFIABLE, new UmbralNivel(Dinero.pesos(10), 1, 0));

        usuario.registrarPedidoEntregado(Dinero.pesos(50), AHORA, configurados);

        assertAll(
                () -> assertEquals(NivelConfianza.CONFIABLE, usuario.nivelConfianza()),
                () -> assertEquals(NivelConfianza.CONFIABLE,
                        usuario.calcularNivelConfianza(configurados, AHORA)));
    }

    @Test
    @DisplayName("Invariante 6: el nivel nunca baja al recalcular con umbrales mas altos")
    void elNivelNuncaBaja() {
        Usuario usuario = UsuarioDePrueba.activo();
        usuario.registrarPedidoEntregado(Dinero.pesos(50), AHORA, Map.of());
        Map<NivelConfianza, UmbralNivel> laxos = Map.of(
                NivelConfianza.PREFERENTE, new UmbralNivel(Dinero.pesos(10), 1, 0));
        usuario.registrarPedidoEntregado(Dinero.pesos(10), AHORA.plus(1, ChronoUnit.DAYS), laxos);

        NivelConfianza despues = usuario.calcularNivelConfianza(UsuarioDePrueba.umbrales(),
                AHORA.plus(2, ChronoUnit.DAYS));

        assertAll(
                () -> assertEquals(NivelConfianza.PREFERENTE, usuario.nivelConfianza()),
                () -> assertEquals(NivelConfianza.PREFERENTE, despues));
    }

    @Test
    @DisplayName("Invariante 5: el monto comprado solo crece")
    void montoCompradoNuncaDisminuye() {
        Usuario usuario = UsuarioDePrueba.activo();
        Dinero anterior = usuario.montoCompradoTotal();
        usuario.registrarPedidoEntregado(Dinero.pesos("120.50"), AHORA, Map.of());
        Dinero primero = usuario.montoCompradoTotal();
        usuario.registrarPedidoEntregado(Dinero.pesos("80.25"), AHORA, Map.of());
        Dinero segundo = usuario.montoCompradoTotal();

        assertAll(
                () -> assertTrue(primero.esMayorOIgualA(anterior)),
                () -> assertTrue(segundo.esMayorOIgualA(primero)),
                () -> assertEquals(new BigDecimal("200.75"), segundo.monto()),
                () -> assertEquals(2, usuario.pedidosEntregados()));
    }

    @Test
    @DisplayName("Un pedido de cero pesos no cuenta como entrega")
    void pedidoCeroRechazado() {
        Usuario usuario = UsuarioDePrueba.activo();
        assertAll(
                () -> assertThrows(MontoInvalido.class,
                        () -> usuario.registrarPedidoEntregado(Dinero.cero(), AHORA, Map.of())),
                () -> assertEquals(0, usuario.pedidosEntregados()));
    }

    @Test
    @DisplayName("Sin umbrales configurados todos quedan en nivel 0")
    void sinUmbralesSoloNuevo() {
        Usuario usuario = UsuarioDePrueba.activo();
        usuario.registrarPedidoEntregado(Dinero.pesos(5000), AHORA, Map.of());

        assertEquals(NivelConfianza.NUEVO,
                NivelConfianza.evaluar(usuario.montoCompradoTotal(), 1, 400, Map.of()));
    }

    @Test
    @DisplayName("H-12: contadores negativos son error de programacion, no MontoInvalido")
    void contadoresNegativosNoSonMontoInvalido() {
        RuntimeException contador = assertThrows(RuntimeException.class,
                () -> NivelConfianza.evaluar(Dinero.cero(), -1, 0, Map.of()));

        assertAll(
                () -> assertTrue(contador instanceof IllegalArgumentException),
                () -> assertTrue(!(contador instanceof ErrorDominio), "MontoInvalido es solo para dinero"),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> NivelConfianza.evaluar(Dinero.cero(), 0, -1, Map.of())),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new UmbralNivel(Dinero.cero(), -1, 0)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new UmbralNivel(Dinero.cero(), 0, -1)));
    }

    @Test
    @DisplayName("La calificacion interna solo acepta de 1 a 5")
    void calificacionEntreUnoYCinco() {
        Usuario usuario = UsuarioDePrueba.activo();
        usuario.actualizarCalificacion(new BigDecimal("4.5"), AHORA);

        assertAll(
                () -> assertEquals(new BigDecimal("4.5"), usuario.calificacionInterna().orElseThrow()),
                () -> assertThrows(CalificacionInvalida.class,
                        () -> usuario.actualizarCalificacion(BigDecimal.ZERO, AHORA)),
                () -> assertThrows(CalificacionInvalida.class,
                        () -> usuario.actualizarCalificacion(new BigDecimal("5.1"), AHORA)));
    }

    @Test
    @DisplayName("La calificacion admite maximo 2 decimales: 4.999 se rechaza, no se redondea")
    void calificacionRechazaMasDeDosDecimales() {
        Usuario usuario = UsuarioDePrueba.activo();
        usuario.actualizarCalificacion(new BigDecimal("4.50"), AHORA);

        assertAll(
                () -> assertThrows(CalificacionInvalida.class,
                        () -> usuario.actualizarCalificacion(new BigDecimal("4.999"), AHORA)),
                () -> assertEquals(new BigDecimal("4.50"), usuario.calificacionInterna().orElseThrow(),
                        "el valor con demasiados decimales no se guarda ni se redondea"),
                () -> assertEquals(new BigDecimal("5.00"),
                        guardada(usuario, new BigDecimal("5.00"))));
    }

    private static BigDecimal guardada(Usuario usuario, BigDecimal valor) {
        usuario.actualizarCalificacion(valor, AHORA);
        return usuario.calificacionInterna().orElseThrow();
    }
}
