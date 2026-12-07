package mx.rutaluvianos.identidad.domain.error;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.evento.UsuarioBloqueado;

import mx.rutaluvianos.identidad.domain.error.CuentaBloqueada;
import mx.rutaluvianos.identidad.domain.error.ErrorDominio;

class CuentaBloqueadaTest {

    @Test
    @DisplayName("N-05: la excepcion es CuentaBloqueada y el evento sigue siendo UsuarioBloqueado")
    void excepcionYEventoTienenNombresDistintos() {
        assertAll(
                () -> assertTrue(ErrorDominio.class.isAssignableFrom(CuentaBloqueada.class)),
                () -> assertEquals("CuentaBloqueada", CuentaBloqueada.class.getSimpleName()),
                () -> assertEquals("mx.rutaluvianos.identidad.domain.error",
                        CuentaBloqueada.class.getPackageName()),
                () -> assertEquals("UsuarioBloqueado", UsuarioBloqueado.class.getSimpleName()),
                () -> assertEquals("mx.rutaluvianos.identidad.domain.evento",
                        UsuarioBloqueado.class.getPackageName()),
                () -> assertThrows(ClassNotFoundException.class,
                        () -> Class.forName("mx.rutaluvianos.identidad.domain.UsuarioBloqueado")));
    }

    @Test
    @DisplayName("N-05: CuentaBloqueada lleva el mensaje de docs/50 seccion 8")
    void mensajeParaElUsuario() {
        CuentaBloqueada conMensaje = new CuentaBloqueada(CuentaBloqueada.MENSAJE);
        CuentaBloqueada sinParametros = new CuentaBloqueada();

        assertAll(
                () -> assertEquals("Tu cuenta está bloqueada. Escríbenos", CuentaBloqueada.MENSAJE),
                () -> assertEquals(CuentaBloqueada.MENSAJE, conMensaje.getMessage()),
                () -> assertEquals(CuentaBloqueada.MENSAJE, sinParametros.getMessage()));
    }
}
