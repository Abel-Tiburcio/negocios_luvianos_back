package mx.rutaluvianos.identidad.application.caso;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.adapter.out.limitedetasa.LimitadorDeTasaEnMemoria;
import mx.rutaluvianos.identidad.application.dobles.GeneradorCodigoFijo;
import mx.rutaluvianos.identidad.application.dobles.SesionesVivasEnMemoria;
import mx.rutaluvianos.identidad.application.dto.SolicitudCodigo;
import mx.rutaluvianos.identidad.application.dto.SolicitudDeRestablecimiento;
import mx.rutaluvianos.identidad.application.dto.TopeDeTasa;
import mx.rutaluvianos.identidad.application.port.salida.AvisadorDeSeguridad;
import mx.rutaluvianos.identidad.application.port.salida.ServicioHash;
import mx.rutaluvianos.identidad.application.soporte.CierreDeSesionesBasico;
import mx.rutaluvianos.identidad.application.soporte.OperacionAuditadaTransaccional;
import mx.rutaluvianos.identidad.domain.error.CodigoInvalido;
import mx.rutaluvianos.identidad.domain.error.ContrasenaDebil;
import mx.rutaluvianos.identidad.domain.error.DemasiadasPeticiones;
import mx.rutaluvianos.identidad.domain.error.DemasiadosIntentos;
import mx.rutaluvianos.identidad.domain.estado.TipoCodigo;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.SesionId;

/**
 * Restablecer la contraseña, el caso de uso con dobles en memoria (docs/85 §2: C1 a C6, C10 y R8). El mismo
 * comportamiento por HTTP contra PostgreSQL está en {@code ContrasenaApiTest}; aquí se prueba lo que la base
 * podría tapar (por ejemplo el vencimiento del código, que en la base también lo notaría el mapeo).
 */
class ServicioRestablecerContrasenaTest {

    private static final String NUEVA = "otra frase distinta y larga 2027";

    private final ContextoDePrueba c = new ContextoDePrueba();
    private final SesionesVivasEnMemoria vivas = new SesionesVivasEnMemoria();
    private final List<String> avisos = new ArrayList<>();
    private Usuario ana;

    @BeforeEach
    void preparar() {
        ana = c.activar(c.registrar().id());
        c.solicitarCodigo().ejecutar(new SolicitudCodigo(ContextoDePrueba.CORREO, TipoCodigo.RECUPERAR));
    }

    /** Cuenta cuántas veces se compara contra un hash (cada comparación es el trabajo caro de Argon2id). */
    private final class HashContador implements ServicioHash {

        int comparaciones;

        @Override
        public String hash(String contrasena) {
            return c.servicioHash.hash(contrasena);
        }

        @Override
        public boolean coincide(String contrasena, String hash) {
            comparaciones++;
            return c.servicioHash.coincide(contrasena, hash);
        }
    }

    private ServicioRestablecerContrasena servicio() {
        return servicioCon(c.servicioHash);
    }

    private ServicioRestablecerContrasena servicioCon(ServicioHash hash) {
        AvisadorDeSeguridad avisador = new AvisadorDeSeguridad() {
            @Override
            public void avisarBloqueoDelSegundoPaso(Correo destino, Duration duracion) {
                // No se usa.
            }

            @Override
            public void avisarCambioDeContrasena(Correo destino) {
                avisos.add(destino.valor());
            }
        };
        return new ServicioRestablecerContrasena(c.usuarios, c.codigos, c.intentos, hash,
                new CierreDeSesionesBasico(c.sesiones, vivas, c.revocadas, Duration.ofMinutes(15)), avisador,
                new OperacionAuditadaTransaccional(c.libreta.transaccion(), c.libreta.registro()), limitador,
                new TopeDeTasa(10, Duration.ofHours(1)), c.reloj);
    }

    private final LimitadorDeTasaEnMemoria limitador = new LimitadorDeTasaEnMemoria(c.reloj, 1000);

    private SolicitudDeRestablecimiento pedir(String correo, String codigo, String nueva) {
        return new SolicitudDeRestablecimiento(correo, codigo, nueva, ContextoDePrueba.IP, "pruebas");
    }

    @Test
    @DisplayName("C1: con el código bueno cambia la contraseña, gasta el código, cierra las sesiones y avisa")
    void c1_restablece() {
        SesionId sesion = SesionId.generar();
        vivas.sembrar(ana.id(), sesion);

        servicio().ejecutar(pedir(ContextoDePrueba.CORREO, GeneradorCodigoFijo.CODIGO, NUEVA));

        assertAll(
                () -> assertTrue(c.servicioHash.coincide(NUEVA, c.usuario(ana.id()).contrasenaHash())),
                () -> assertTrue(c.codigos.buscarVigente(ana.id(), TipoCodigo.RECUPERAR).isEmpty(), "gastado"),
                () -> assertTrue(c.revocadas.estaRevocada(sesion), "su acceso queda cortado"),
                () -> assertEquals(List.of(ContextoDePrueba.CORREO), avisos));
    }

    @Test
    @DisplayName("C2 [abuso]: el código sirve una sola vez")
    void c2_unSoloUso() {
        servicio().ejecutar(pedir(ContextoDePrueba.CORREO, GeneradorCodigoFijo.CODIGO, NUEVA));

        assertThrows(CodigoInvalido.class,
                () -> servicio().ejecutar(pedir(ContextoDePrueba.CORREO, GeneradorCodigoFijo.CODIGO,
                        "una tercera frase larga 2028")));
        assertTrue(c.servicioHash.coincide(NUEVA, c.usuario(ana.id()).contrasenaHash()));
    }

    @Test
    @DisplayName("C3 [abuso]: un código vencido no sirve aunque sea el correcto (el mismo CodigoInvalido)")
    void c3_vencido() {
        c.reloj.avanzar(TipoCodigo.RECUPERAR.vigencia().plusSeconds(1));

        assertThrows(CodigoInvalido.class,
                () -> servicio().ejecutar(pedir(ContextoDePrueba.CORREO, GeneradorCodigoFijo.CODIGO, NUEVA)));

        assertFalse(c.servicioHash.coincide(NUEVA, c.usuario(ana.id()).contrasenaHash()));
        assertTrue(avisos.isEmpty());
    }

    @Test
    @DisplayName("C3/C4 [abuso]: código equivocado y cuenta inexistente lanzan la misma excepción con el mismo texto")
    void c4_mismoRechazo() {
        CodigoInvalido equivocado = assertThrows(CodigoInvalido.class,
                () -> servicio().ejecutar(pedir(ContextoDePrueba.CORREO, "000000", NUEVA)));
        CodigoInvalido sinCuenta = assertThrows(CodigoInvalido.class,
                () -> servicio().ejecutar(pedir("nadie@correo.com", "000000", NUEVA)));

        assertEquals(equivocado.getMessage(), sinCuenta.getMessage());
        assertEquals(equivocado.getClass(), sinCuenta.getClass());
    }

    @Test
    @DisplayName("C4 [abuso]: una cuenta inexistente hace el MISMO trabajo caro (una comparación de hash) que un código malo de una cuenta real")
    void c4_mismoTrabajo() {
        HashContador conCuenta = new HashContador();
        HashContador sinCuenta = new HashContador();

        assertThrows(CodigoInvalido.class,
                () -> servicioCon(conCuenta).ejecutar(pedir(ContextoDePrueba.CORREO, "000000", NUEVA)));
        assertThrows(CodigoInvalido.class,
                () -> servicioCon(sinCuenta).ejecutar(pedir("nadie@correo.com", "000000", NUEVA)));

        assertEquals(1, conCuenta.comparaciones);
        assertEquals(conCuenta.comparaciones, sinCuenta.comparaciones, "no se distingue por tiempo");
    }

    @Test
    @DisplayName("C4/H-03 [abuso]: cuenta real SIN código, cuenta real con código malo e inexistente hacen el mismo número de comparaciones de hash")
    void c4_mismoTrabajoEnLosTresCasos() {
        // Cuenta real sin ningún código pedido.
        ContextoDePrueba otro = new ContextoDePrueba();
        otro.activar(otro.registrar().id());
        HashContador sinCodigo = new HashContador();
        HashContador conCodigoMalo = new HashContador();
        HashContador inexistente = new HashContador();

        assertThrows(CodigoInvalido.class, () -> new ServicioRestablecerContrasena(otro.usuarios, otro.codigos,
                otro.intentos, sinCodigo, new CierreDeSesionesBasico(otro.sesiones, vivas, otro.revocadas,
                        Duration.ofMinutes(15)), avisadorNulo(),
                new OperacionAuditadaTransaccional(otro.libreta.transaccion(), otro.libreta.registro()),
                new LimitadorDeTasaEnMemoria(otro.reloj, 100), new TopeDeTasa(10, Duration.ofHours(1)), otro.reloj)
                .ejecutar(pedir(ContextoDePrueba.CORREO, "000000", NUEVA)));
        assertThrows(CodigoInvalido.class,
                () -> servicioCon(conCodigoMalo).ejecutar(pedir(ContextoDePrueba.CORREO, "000000", NUEVA)));
        assertThrows(CodigoInvalido.class,
                () -> servicioCon(inexistente).ejecutar(pedir("nadie@correo.com", "000000", NUEVA)));

        assertAll(
                () -> assertEquals(1, sinCodigo.comparaciones),
                () -> assertEquals(1, conCodigoMalo.comparaciones),
                () -> assertEquals(1, inexistente.comparaciones));
    }

    private AvisadorDeSeguridad avisadorNulo() {
        return new AvisadorDeSeguridad() {
            @Override
            public void avisarBloqueoDelSegundoPaso(Correo destino, Duration duracion) {
                // No se usa.
            }

            @Override
            public void avisarCambioDeContrasena(Correo destino) {
                // No se usa.
            }
        };
    }

    @Test
    @DisplayName("C5 [abuso]: cinco códigos malos bloquean: el sexto, aunque sea el bueno, da DemasiadosIntentos")
    void c5_bloqueo() {
        for (int i = 0; i < 5; i++) {
            assertThrows(CodigoInvalido.class,
                    () -> servicio().ejecutar(pedir(ContextoDePrueba.CORREO, "000000", NUEVA)));
        }

        assertThrows(DemasiadosIntentos.class,
                () -> servicio().ejecutar(pedir(ContextoDePrueba.CORREO, GeneradorCodigoFijo.CODIGO, NUEVA)));
        assertFalse(c.servicioHash.coincide(NUEVA, c.usuario(ana.id()).contrasenaHash()));
    }

    @Test
    @DisplayName("C6: una contraseña débil se rechaza sin gastar el código: con otra buena el mismo código sirve")
    void c6_debilNoGasta() {
        assertThrows(ContrasenaDebil.class,
                () -> servicio().ejecutar(pedir(ContextoDePrueba.CORREO, GeneradorCodigoFijo.CODIGO, "corta")));

        servicio().ejecutar(pedir(ContextoDePrueba.CORREO, GeneradorCodigoFijo.CODIGO, NUEVA));

        assertTrue(c.servicioHash.coincide(NUEVA, c.usuario(ana.id()).contrasenaHash()));
    }

    @Test
    @DisplayName("C10 [abuso]: una cuenta dada de baja recibe el mismo rechazo y no cambia")
    void c10_baja() {
        Usuario baja = c.usuario(ana.id());
        baja.darDeBaja("prueba", c.reloj.ahora());
        c.usuarios.guardar(baja);

        assertThrows(CodigoInvalido.class,
                () -> servicio().ejecutar(pedir(ContextoDePrueba.CORREO, GeneradorCodigoFijo.CODIGO, NUEVA)));

        assertFalse(c.servicioHash.coincide(NUEVA, c.usuario(ana.id()).contrasenaHash()));
    }

    @Test
    @DisplayName("R8 [abuso]: la 11.ª petición por el mismo correo en una hora da DemasiadasPeticiones, exista o no la cuenta")
    void r8_tope() {
        for (String correo : List.of(ContextoDePrueba.CORREO, "nadie@correo.com")) {
            ServicioRestablecerContrasena servicio = servicio();
            // Cada petición desde otra IP: así el bloqueo por intentos (correo + IP) no se mezcla con el tope por correo.
            for (int i = 0; i < 10; i++) {
                String ip = "192.168.7." + (i + 1);
                assertThrows(CodigoInvalido.class, () -> servicio.ejecutar(
                        new SolicitudDeRestablecimiento(correo, "000000", NUEVA, ip, "pruebas")));
            }
            assertThrows(DemasiadasPeticiones.class, () -> servicio.ejecutar(
                    new SolicitudDeRestablecimiento(correo, "000000", NUEVA, "192.168.7.99", "pruebas")));
            // Tampoco evade con otra escritura del mismo correo.
            assertThrows(DemasiadasPeticiones.class, () -> servicio.ejecutar(new SolicitudDeRestablecimiento(
                    "  " + correo.toUpperCase() + " ", "000000", NUEVA, "192.168.7.98", "pruebas")));
        }
    }
}
