package mx.rutaluvianos.identidad.adapter.in.comando;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** docs/83 A8: el modo comando no abre ningun puerto y solo se pide con el argumento explicito. */
class ArranqueDeComandoTest {

    @Test
    @DisplayName("A8: el comando siempre arranca con server.port=-1 y descarta un --server.port ajeno")
    void elPuertoSiempreQuedaCerrado() {
        assertArrayEquals(new String[] {"--rutaluvianos.comando=crear-admin", "--server.port=-1"},
                ArranqueDeComando.conPuertoCerrado(new String[] {"--rutaluvianos.comando=crear-admin"}));
        assertArrayEquals(new String[] {"--rutaluvianos.comando=crear-admin", "--server.port=-1"},
                ArranqueDeComando.conPuertoCerrado(new String[] {"--server.port=8070", "--rutaluvianos.comando=crear-admin"}));
        assertArrayEquals(new String[] {"--server.port=-1"},
                ArranqueDeComando.conPuertoCerrado(new String[] {"--server.port", "--server.port=9000"}));
    }

    @Test
    @DisplayName("un comando desconocido o vacio se niega con codigo 2 SIN arrancar el servicio")
    void unComandoDesconocidoNoArranca() {
        assertEquals(2, ArranqueDeComando.ejecutar(Object.class, new String[] {"--rutaluvianos.comando=borrar-todo"}));
        assertEquals(2, ArranqueDeComando.ejecutar(Object.class, new String[] {"--rutaluvianos.comando="}));
        assertEquals("crear-admin", ArranqueDeComando.comandoPedido(new String[] {"--rutaluvianos.comando=crear-admin"}));
    }

    @Test
    @DisplayName("H-04: si la causa raiz es una IllegalStateException de configuracion se muestra su mensaje curado")
    void h04_muestraElMensajeDeLaConfiguracionRota() {
        Exception fallo = new RuntimeException("Error creating bean",
                new IllegalStateException("No se pudo leer la clave privada del JWT: formato PEM invalido"));

        String mensaje = ArranqueDeComando.mensajeDeFallo(fallo);

        assertTrue(mensaje.contains("NO se creó nada"), mensaje);
        assertTrue(mensaje.contains("Causa: No se pudo leer la clave privada del JWT: formato PEM invalido"), mensaje);
    }

    @Test
    @DisplayName("H-04 [abuso]: con cualquier otra causa (driver, red) solo se da el nombre de la clase, no su mensaje")
    void h04_otrasCausasNoMuestranSuMensaje() {
        Exception fallo = new RuntimeException("x",
                new java.io.IOException("jdbc:postgresql://servidor-secreto:5432/db usuario=admin"));

        String mensaje = ArranqueDeComando.mensajeDeFallo(fallo);

        assertTrue(mensaje.contains("Causa: IOException"), mensaje);
        assertFalse(mensaje.contains("servidor-secreto"), mensaje);
    }

    @Test
    @DisplayName("H-05: el entorno y el permiso de «sin terminal» solo se leen de ARGUMENTOS, no de variables de entorno")
    void h05_soloSeLeenDeArgumentos() {
        var conArgumentos = new org.springframework.boot.DefaultApplicationArguments(
                "--rutaluvianos.entorno=produccion", "--rutaluvianos.comando-permitir-sin-terminal=true");
        var sinArgumentos = new org.springframework.boot.DefaultApplicationArguments();

        assertEquals("produccion", ComandoCrearPrimerAdmin.valorDeArgumento(conArgumentos, ComandoCrearPrimerAdmin.PROPIEDAD_ENTORNO));
        assertEquals("true", ComandoCrearPrimerAdmin.valorDeArgumento(conArgumentos, ComandoCrearPrimerAdmin.PROPIEDAD_SIN_TERMINAL));
        assertEquals("", ComandoCrearPrimerAdmin.valorDeArgumento(sinArgumentos, ComandoCrearPrimerAdmin.PROPIEDAD_ENTORNO));
    }

    @Test
    @DisplayName("H-07: la deteccion de terminal con System.console() esta pensada para Java 21; si sube, hay que revisarla")
    void h07_laDeteccionDeTerminalEsLaDeJava21() {
        assertEquals(21, Runtime.version().feature(),
                "Desde Java 22 System.console() devuelve consola aun sin terminal: usar isTerminal() en ComandoCrearPrimerAdmin.run");
    }

    @Test
    @DisplayName("A8: solo el ARGUMENTO --rutaluvianos.comando= pide el modo comando; ni un texto parecido lo activa")
    void soloElArgumentoExplicitoPideElComando() {
        assertTrue(ArranqueDeComando.pideComando(new String[] {"--rutaluvianos.comando=crear-admin"}));
        assertTrue(ArranqueDeComando.pideComando(new String[] {"--x", "--rutaluvianos.comando=otro"}));
        assertFalse(ArranqueDeComando.pideComando(new String[] {}));
        assertFalse(ArranqueDeComando.pideComando(new String[] {"rutaluvianos.comando=crear-admin"}));
        assertFalse(ArranqueDeComando.pideComando(new String[] {"--rutaluvianos.comandos=crear-admin"}));
        assertFalse(ArranqueDeComando.pideComando(new String[] {"--server.port=8070"}));
    }
}
