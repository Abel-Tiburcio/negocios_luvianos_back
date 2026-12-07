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
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.error.SesionRevocada;
import mx.rutaluvianos.identidad.domain.error.SesionVencida;

class CerrarSesionTest {

    private final ContextoDePrueba contexto = new ContextoDePrueba();

    @Test
    @DisplayName("Cerrar sesión revoca el refresco de inmediato (docs/70 §1)")
    void cerrarSesionInvalidaElToken() {
        SesionIniciada sesion = iniciar();

        // Desde 7b-1 se cierra por `sid`, no por el token: el acceso es un JWT y lo que se revoca
        // es el refresco, que es la fila de `sesion`.
        ResultadoCierre resultado = contexto.cerrarSesion().ejecutar(sesion.sesionId());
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

        ResultadoCierre primera = contexto.cerrarSesion().ejecutar(sesion.sesionId());
        ResultadoCierre segunda = contexto.cerrarSesion().ejecutar(sesion.sesionId());

        assertAll(
                () -> assertEquals(primera, segunda),
                () -> assertTrue(segunda.cerrada()),
                () -> assertEquals(1, contexto.sesiones.cuantas()));
    }

    @Test
    @DisplayName("Una sesión que no existe sale neutra, sin error")
    void tokenDesconocidoEsNeutro() {
        ResultadoCierre inventado = contexto.cerrarSesion().ejecutar(SesionId.generar());
        ResultadoCierre nulo = contexto.cerrarSesion().ejecutar(null);

        assertAll(
                () -> assertTrue(inventado.cerrada()),
                () -> assertTrue(nulo.cerrada()),
                () -> assertTrue(contexto.sesiones.todas().isEmpty()));
    }

    @Test
    @DisplayName("Una sesión vencida NO es un error al cerrar: sale neutro y el acceso muere igual (H4)")
    void tokenVencidoCierraEnNeutro() {
        SesionIniciada sesion = iniciar();
        contexto.reloj.avanzar(Duration.ofHours(12).plusSeconds(1));

        // Contrato de docs/59 §3.6: cerrar siempre responde 204. La fila del refresco ya venció
        // (no hay nada que revocar), pero el ACCESO que llegó con ese sid debe morir en el acto
        // (decisión 194). Antes esto lanzaba SesionVencida y el cliente recibía 401.
        ResultadoCierre resultado = contexto.cerrarSesion().ejecutar(sesion.sesionId());
        Sesion guardada = contexto.sesiones.buscarPorId(sesion.sesionId()).orElseThrow();

        assertAll(
                () -> assertTrue(resultado.cerrada(), "cerrar en neutro devuelve cerrada"),
                () -> assertTrue(guardada.revocadaEn().isEmpty(),
                        "una fila ya vencida no se toca: no hay refresco que revocar"),
                () -> assertTrue(contexto.revocadas.estaRevocada(sesion.sesionId()),
                        "pero el ACCESO con ese sid sí tiene que morir en el acto (decisión 194)"));
    }

    @Test
    @DisplayName("Cerrar una sesión no cierra las demás de la misma persona")
    void cerrarUnaSesionNoCierraLasDemas() {
        SesionIniciada primera = iniciar();
        SesionIniciada segunda = contexto.iniciarSesion().ejecutar(contexto.solicitudInicio());

        contexto.cerrarSesion().ejecutar(primera.sesionId());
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
