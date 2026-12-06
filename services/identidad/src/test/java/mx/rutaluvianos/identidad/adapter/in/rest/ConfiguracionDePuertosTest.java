package mx.rutaluvianos.identidad.adapter.in.rest;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Deuda 175: el puerto y la base por defecto tienen que estar vigilados (docs/59 §9).
 *
 * <p>Estas dos pruebas leen el {@code application.yml} que de verdad se empaqueta. Si alguien
 * cambia el puerto por defecto a 8080 —ocupado por otra aplicación de la máquina— o la base a otro
 * puerto, la suite falla en vez de arrancar el servicio donde no debe. No hay nada que mockear:
 * es una prueba del archivo de configuración.</p>
 */
class ConfiguracionDePuertosTest {

    private static final String ARCHIVO = "/application.yml";

    @Test
    @DisplayName("175: application.yml declara ${IDENTIDAD_PUERTO:8070} y falla si se cambia a 8080")
    void elPuertoPorDefectoEs8070() {
        String contenido = leerConfiguracion();

        assertAll(
                () -> assertTrue(contenido.contains("${IDENTIDAD_PUERTO:8070}"),
                        "el puerto por defecto tiene que seguir siendo 8070"),
                () -> assertFalse(contenido.contains("IDENTIDAD_PUERTO:8080"),
                        "8080 está ocupado por otra aplicación de la máquina"),
                () -> assertFalse(contenido.contains("server.port: 8080"),
                        "el puerto no puede quedar fijo en 8080"));
    }

    @Test
    @DisplayName("175: la URL por defecto apunta a localhost:5423")
    void laBasePorDefectoEsLa5423() {
        String contenido = leerConfiguracion();

        assertAll(
                () -> assertTrue(contenido.contains(
                                "jdbc:postgresql://localhost:5423/rutaluvianos"),
                        "la base de desarrollo vive en el 5423"),
                () -> assertTrue(contenido.contains(
                                "${IDENTIDAD_DB_URL:jdbc:postgresql://localhost:5423/rutaluvianos}"),
                        "la URL tiene que ser configurable y caer al 5423"),
                () -> assertFalse(contenido.contains("localhost:5432"),
                        "5432 es el PostgreSQL por defecto de otra instalación"));
    }

    /** El mismo archivo que Spring Boot carga en el arranque, no una copia de la prueba. */
    private static String leerConfiguracion() {
        try (InputStream entrada =
                ConfiguracionDePuertosTest.class.getResourceAsStream(ARCHIVO)) {
            assertNotNull(entrada, "no se encontró " + ARCHIVO + " en el classpath");
            return new String(entrada.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException error) {
            throw new IllegalStateException("no se pudo leer " + ARCHIVO, error);
        }
    }
}
