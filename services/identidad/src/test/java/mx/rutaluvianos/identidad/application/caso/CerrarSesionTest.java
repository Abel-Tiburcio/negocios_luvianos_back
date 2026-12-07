package mx.rutaluvianos.identidad.application.caso;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.application.dto.ResultadoCierre;
import mx.rutaluvianos.identidad.application.dto.SesionIniciada;
import mx.rutaluvianos.identidad.application.dto.UsuarioCreado;
import mx.rutaluvianos.identidad.domain.modelo.Sesion;
import mx.rutaluvianos.identidad.domain.error.SesionRevocada;
import mx.rutaluvianos.identidad.domain.error.SesionVencida;

class CerrarSesionTest {

    private final ContextoDePrueba contexto = new ContextoDePrueba();

    @Test
    @DisplayName("Cerrar sesión revoca el token de inmediato")
    void cerrarSesionInvalidaElToken() {
        SesionIniciada sesion = iniciar();

        ResultadoCierre resultado = contexto.cerrarSesion().ejecutar(sesion.token());
        Sesion guardada = contexto.sesiones.buscarPorId(sesion.sesionId()).orElseThrow();

        assertAll(
                () -> assertTrue(resultado.cerrada()),
                () -> assertEquals(contexto.reloj.ahora(), guardada.revocadaEn().orElseThrow()),
                () -> assertFalse(guardada.estaVigente(contexto.reloj.ahora())),
                () -> assertThrows(SesionRevocada.class,
                        () -> guardada.exigirVigente(contexto.reloj.ahora())),
                () -> assertEquals(1, contexto.sesiones.cuantas()));
    }

    @Test
    @DisplayName("Cerrar dos veces es neutro: no lanza y responde lo mismo")
    void cerrarDosVecesEsNeutro() {
        SesionIniciada sesion = iniciar();

        ResultadoCierre primera = contexto.cerrarSesion().ejecutar(sesion.token());
        ResultadoCierre segunda = contexto.cerrarSesion().ejecutar(sesion.token());

        assertAll(
                () -> assertEquals(primera, segunda),
                () -> assertTrue(segunda.cerrada()),
                () -> assertEquals(1, contexto.sesiones.cuantas()));
    }

    @Test
    @DisplayName("Un token que no existe sale neutro, sin error")
    void tokenDesconocidoEsNeutro() {
        ResultadoCierre inventado = contexto.cerrarSesion().ejecutar("token-que-nunca-existio");
        ResultadoCierre vacio = contexto.cerrarSesion().ejecutar("  ");
        ResultadoCierre nulo = contexto.cerrarSesion().ejecutar(null);

        assertAll(
                () -> assertTrue(inventado.cerrada()),
                () -> assertTrue(vacio.cerrada()),
                () -> assertTrue(nulo.cerrada()),
                () -> assertTrue(contexto.sesiones.todas().isEmpty()));
    }

    @Test
    @DisplayName("Un token vencido avisa con SesionVencida y no se revoca")
    void tokenVencidoDaSesionVencida() {
        SesionIniciada sesion = iniciar();
        contexto.reloj.avanzar(Duration.ofHours(12).plusSeconds(1));

        SesionVencida error = assertThrows(SesionVencida.class,
                () -> contexto.cerrarSesion().ejecutar(sesion.token()));
        Sesion guardada = contexto.sesiones.buscarPorId(sesion.sesionId()).orElseThrow();

        assertAll(
                () -> assertEquals(SesionVencida.MENSAJE, error.getMessage()),
                () -> assertTrue(guardada.revocadaEn().isEmpty()));
    }

    @Test
    @DisplayName("Cerrar una sesión no cierra las demás de la misma persona")
    void cerrarUnaSesionNoCierraLasDemas() {
        SesionIniciada primera = iniciar();
        SesionIniciada segunda = contexto.iniciarSesion().ejecutar(contexto.solicitudInicio());

        contexto.cerrarSesion().ejecutar(primera.token());
        Sesion otra = contexto.sesiones.buscarPorId(segunda.sesionId()).orElseThrow();

        assertAll(
                () -> assertTrue(otra.revocadaEn().isEmpty()),
                () -> assertTrue(otra.estaVigente(contexto.reloj.ahora())));
    }

    /** Crea la cuenta activa y abre una sesion de 12 h para ese contexto. */
    private SesionIniciada iniciar() {
        UsuarioCreado creado = contexto.registrar();
        contexto.activar(creado.id());
        return contexto.iniciarSesion().ejecutar(contexto.solicitudInicio());
    }
}
