package mx.rutaluvianos.identidad.adapter.in.comando;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.application.dto.OrigenDelComando;
import mx.rutaluvianos.identidad.application.dto.PrimerAdminCreado;
import mx.rutaluvianos.identidad.application.dto.SolicitudDePrimerAdmin;
import mx.rutaluvianos.identidad.application.port.entrada.CrearPrimerAdmin;
import mx.rutaluvianos.identidad.application.soporte.AuditoriaNoRegistrada;
import mx.rutaluvianos.identidad.domain.error.PrimerAdminYaExiste;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * La conversacion del comando (docs/83 A2, A6, A10 y A11), con entrada y salida falsas y un caso de uso
 * falso que cuenta cuantas veces lo llaman: lo que importa es que NO lo llamen cuando algo falta.
 */
class ConsolaDelPrimerAdminTest {

    private static final String CONTRASENA = "Qw8Rt-Yu3Pm-Kz7Hn-Bv4Xc-Jd9Fa";
    private static final String DATOS = "Rafael\nVega Torres\ndueno@rutaluvianos.com\n7221234567\n";
    private static final OrigenDelComando ORIGEN = new OrigenDelComando("rafa", "servidor", null);

    private final List<SolicitudDePrimerAdmin> llamadas = new ArrayList<>();
    private final ByteArrayOutputStream bytesSalida = new ByteArrayOutputStream();
    private final ByteArrayOutputStream bytesError = new ByteArrayOutputStream();
    private Supplier<PrimerAdminCreado> respuesta = () -> new PrimerAdminCreado(UsuarioId.generar(),
            new Correo("dueno@rutaluvianos.com"), CONTRASENA);

    private final CrearPrimerAdmin casoFalso = (solicitud, origen) -> {
        llamadas.add(solicitud);
        return respuesta.get();
    };

    private int correr(String entrada, String entorno, boolean hayTerminal, boolean permitirSinTerminal) {
        return new ConsolaDelPrimerAdmin(casoFalso, new BufferedReader(new StringReader(entrada)),
                new PrintStream(bytesSalida, true, StandardCharsets.UTF_8),
                new PrintStream(bytesError, true, StandardCharsets.UTF_8),
                entorno, hayTerminal, permitirSinTerminal, ORIGEN).ejecutar();
    }

    private String salida() {
        return bytesSalida.toString(StandardCharsets.UTF_8);
    }

    private String errores() {
        return bytesError.toString(StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------------
    // A2 y A6: la contraseña se muestra una sola vez y solo por la salida normal
    // ------------------------------------------------------------------

    @Test
    @DisplayName("A2: en desarrollo, tras escribir «si», crea y muestra la contraseña UNA sola vez en la salida normal")
    void a2_muestraLaContrasenaUnaVez() {
        int codigo = correr(DATOS + "si\n", "desarrollo", true, false);

        assertAll(
                () -> assertEquals(ConsolaDelPrimerAdmin.OK, codigo),
                () -> assertEquals(1, llamadas.size()),
                () -> assertEquals("dueno@rutaluvianos.com", llamadas.getFirst().correo()),
                () -> assertEquals(1, salida().split(java.util.regex.Pattern.quote(CONTRASENA), -1).length - 1,
                        "una sola vez"),
                () -> assertFalse(errores().contains(CONTRASENA), "nunca por la salida de errores"));
    }

    @Test
    @DisplayName("H-02: junto a la contraseña avisa que complete el segundo paso AHORA, sin grabar la terminal, y que no hay cambio de contraseña")
    void h02_avisaDelSegundoPasoYDeLaTemporal() {
        correr(DATOS + "si\n", "desarrollo", true, false);

        assertAll(
                () -> assertTrue(salida().contains("Completa el segundo paso AHORA, en una terminal que no se grabe"), salida()),
                () -> assertTrue(salida().contains("esta contraseña es temporal y hoy no existe cambio de contraseña"), salida()));
    }

    @Test
    @DisplayName("A6 [abuso]: si el caso de uso falla con la contraseña dentro del mensaje, no se imprime")
    void a6_unErrorNoFiltraLaContrasena() {
        respuesta = () -> {
            throw new IllegalStateException("fallo con " + CONTRASENA + " dentro");
        };

        int codigo = correr(DATOS + "si\n", "desarrollo", true, false);

        assertAll(
                () -> assertEquals(ConsolaDelPrimerAdmin.FALLO_TECNICO, codigo),
                () -> assertFalse((salida() + errores()).contains(CONTRASENA)),
                () -> assertTrue(errores().contains("IllegalStateException"), "solo la clase del error"),
                () -> assertTrue(errores().contains("no se creó nada")));
    }

    @Test
    @DisplayName("A6 [abuso]: sin terminal (salida a un archivo) se niega ANTES de crear, para no guardar la contraseña")
    void a6_sinTerminalSeNiega() {
        int codigo = correr(DATOS + "si\n", "desarrollo", false, false);

        assertAll(
                () -> assertEquals(ConsolaDelPrimerAdmin.USO_INCORRECTO, codigo),
                () -> assertTrue(llamadas.isEmpty(), "no se llamo al caso de uso"),
                () -> assertTrue(errores().contains("terminal")));
    }

    @Test
    @DisplayName("sin terminal pero con el permiso explicito (solo pruebas) si funciona")
    void sinTerminalConPermisoFunciona() {
        assertEquals(ConsolaDelPrimerAdmin.OK, correr(DATOS + "si\n", "desarrollo", false, true));
        assertEquals(1, llamadas.size());
    }

    // ------------------------------------------------------------------
    // A11: confirmacion escrita en produccion
    // ------------------------------------------------------------------

    @Test
    @DisplayName("A11: en produccion pide la frase escrita y con la frase correcta SI crea")
    void a11_produccionConLaFrase() {
        int codigo = correr(DATOS + ConsolaDelPrimerAdmin.FRASE_DE_PRODUCCION + "\n", "produccion", true, false);

        assertAll(
                () -> assertEquals(ConsolaDelPrimerAdmin.OK, codigo),
                () -> assertEquals(1, llamadas.size()),
                () -> assertTrue(salida().contains(ConsolaDelPrimerAdmin.FRASE_DE_PRODUCCION), "la pide en pantalla"));
    }

    @Test
    @DisplayName("A11 [abuso]: en produccion «si», una frase parecida, mayusculas distintas o vacio NO crean nada")
    void a11_produccionSinLaFraseNoCrea() {
        for (String intento : List.of("si", "SI", "CREAR ADMIN EN PRODUCCION ", "crear admin en produccion",
                "CREAR ADMIN", "", "no")) {
            llamadas.clear();
            // El intento puede traer espacios al final: los quita el trim, asi que ese caso SI es valido.
            int codigo = correr(DATOS + intento + "\n", "produccion", true, false);
            if (intento.trim().equals(ConsolaDelPrimerAdmin.FRASE_DE_PRODUCCION)) {
                assertEquals(ConsolaDelPrimerAdmin.OK, codigo);
            } else {
                assertAll("«" + intento + "»",
                        () -> assertEquals(ConsolaDelPrimerAdmin.USO_INCORRECTO, codigo),
                        () -> assertTrue(llamadas.isEmpty(), "no se llamo al caso de uso"));
            }
        }
    }

    @Test
    @DisplayName("A11 [abuso]: en produccion, si la entrada se acaba sin confirmar no se crea nada")
    void a11_produccionSinEntradaNoCrea() {
        int codigo = correr(DATOS, "produccion", true, false);

        assertEquals(ConsolaDelPrimerAdmin.USO_INCORRECTO, codigo);
        assertTrue(llamadas.isEmpty());
    }

    @Test
    @DisplayName("fuera de produccion tambien hace falta escribir «si»; otra cosa cancela")
    void sinSiNoCrea() {
        assertEquals(ConsolaDelPrimerAdmin.USO_INCORRECTO, correr(DATOS + "claro\n", "qa", true, false));
        assertEquals(ConsolaDelPrimerAdmin.USO_INCORRECTO, correr(DATOS + "\n", "desarrollo", true, false));
        assertTrue(llamadas.isEmpty());
    }

    @Test
    @DisplayName("[abuso] un ENTORNO desconocido o vacio se niega (un typo en «produccion» no salta la confirmacion)")
    void entornoDesconocidoSeNiega() {
        for (String entorno : List.of("", "prod", "PRODUCTION", "produccion ;", "desarrollo-2")) {
            int codigo = correr(DATOS + "si\n", entorno, true, false);
            assertAll("«" + entorno + "»",
                    () -> assertEquals(ConsolaDelPrimerAdmin.USO_INCORRECTO, codigo),
                    () -> assertTrue(llamadas.isEmpty()));
        }
        assertEquals(ConsolaDelPrimerAdmin.OK, correr(DATOS + "si\n", "  QA ", true, false),
                "mayusculas y espacios del entorno valido si se toleran");
    }

    // ------------------------------------------------------------------
    // Datos: mismas reglas del registro, y una negativa no se vuelve exito
    // ------------------------------------------------------------------

    @Test
    @DisplayName("un dato invalido se vuelve a preguntar; tres fallos seguidos abortan sin crear")
    void datosInvalidosSeVuelvenAPreguntar() {
        assertEquals(ConsolaDelPrimerAdmin.OK, correr(
                "R2\nRafael\nVega\nsin-arroba\ndueno@rutaluvianos.com\n123\n7221234567\nsi\n", "desarrollo", true, false));
        assertEquals("Rafael", llamadas.getFirst().nombre());
        assertEquals("dueno@rutaluvianos.com", llamadas.getFirst().correo());

        llamadas.clear();
        assertEquals(ConsolaDelPrimerAdmin.USO_INCORRECTO,
                correr("1\n2\n3\n", "desarrollo", true, false));
        assertTrue(llamadas.isEmpty());
    }

    @Test
    @DisplayName("si lo niega una regla (ya hay admin) sale con codigo 1 y no muestra ninguna contraseña")
    void unaNegativaNoMuestraContrasena() {
        respuesta = () -> {
            throw new PrimerAdminYaExiste();
        };

        int codigo = correr(DATOS + "si\n", "desarrollo", true, false);

        assertAll(
                () -> assertEquals(ConsolaDelPrimerAdmin.RECHAZADO, codigo),
                () -> assertTrue(errores().contains(PrimerAdminYaExiste.MENSAJE)),
                () -> assertFalse(salida().contains("TEMPORAL")));
    }

    @Test
    @DisplayName("si no se pudo auditar, avisa que no se creo nada")
    void sinAuditoriaAvisa() {
        respuesta = () -> {
            throw new AuditoriaNoRegistrada("CREAR_PRIMER_ADMIN", "java.sql.SQLException", "23000");
        };

        int codigo = correr(DATOS + "si\n", "desarrollo", true, false);

        assertAll(
                () -> assertEquals(ConsolaDelPrimerAdmin.FALLO_TECNICO, codigo),
                () -> assertTrue(errores().contains("NO se creó nada")),
                () -> assertFalse(salida().contains("TEMPORAL")));
    }
}
