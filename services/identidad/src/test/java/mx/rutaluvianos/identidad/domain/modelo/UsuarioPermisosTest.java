package mx.rutaluvianos.identidad.domain.modelo;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.error.CredencialesInvalidas;
import mx.rutaluvianos.identidad.domain.error.CuentaBloqueada;
import mx.rutaluvianos.identidad.domain.error.FechaNacimientoRequerida;

class UsuarioPermisosTest {

    private static final Instant AHORA = UsuarioDePrueba.REGISTRO;
    private static final LocalDate HOY = LocalDate.of(2026, 12, 5);

    @Test
    @DisplayName("PENDIENTE entra a la app (docs/55 §5), pero no compra ni vende")
    void pendienteEntraPeroNoOpera() {
        Usuario usuario = UsuarioDePrueba.registrado();

        assertAll(
                () -> assertTrue(usuario.puedeIniciarSesion(),
                        "docs/55 §5 deja entrar a PENDIENTE para mostrar \"verifica tu correo\""),
                () -> assertTrue(usuario.puedeEntrar()),
                () -> assertFalse(usuario.puedeComprar()),
                () -> assertFalse(usuario.puedeVender(true)));
    }

    @Test
    @DisplayName("137: puedeEntrar dice que sí a PENDIENTE, ACTIVO y SUSPENDIDO; no a BLOQUEADO ni BAJA")
    void puedeEntrarEnLosCincoEstados() {
        assertAll(
                () -> assertTrue(UsuarioDePrueba.registrado().puedeEntrar(), "PENDIENTE entra"),
                () -> assertTrue(UsuarioDePrueba.activo().puedeEntrar(), "ACTIVO entra"),
                () -> assertTrue(suspendido().puedeEntrar(), "SUSPENDIDO entra a ver el motivo"),
                () -> assertFalse(bloqueado().puedeEntrar(), "BLOQUEADO no entra"),
                () -> assertFalse(dadoDeBaja().puedeEntrar(), "BAJA no entra"));
    }

    @Test
    @DisplayName("141: puedeRecibirCodigo dice sí a PENDIENTE, ACTIVO y SUSPENDIDO; no a BLOQUEADO ni BAJA")
    void puedeRecibirCodigoEnLosCincoEstados() {
        assertAll(
                () -> assertTrue(UsuarioDePrueba.registrado().puedeRecibirCodigo(),
                        "PENDIENTE puede verificar su correo"),
                () -> assertTrue(UsuarioDePrueba.activo().puedeRecibirCodigo(), "ACTIVO sí"),
                () -> assertTrue(suspendido().puedeRecibirCodigo(),
                        "SUSPENDIDO puede recuperar la contraseña"),
                () -> assertFalse(bloqueado().puedeRecibirCodigo(),
                        "una cuenta bloqueada no recibe nada"),
                () -> assertFalse(dadoDeBaja().puedeRecibirCodigo(),
                        "una cuenta dada de baja ya no existe"));
    }

    @Test
    @DisplayName("137: exigirEntradaPermitida lanza CuentaBloqueada o CredencialesInvalidas según el estado")
    void exigirEntradaPermitidaLanzaLoQueToca() {
        CuentaBloqueada bloqueada = assertThrows(CuentaBloqueada.class,
                () -> bloqueado().exigirEntradaPermitida());
        CredencialesInvalidas baja = assertThrows(CredencialesInvalidas.class,
                () -> dadoDeBaja().exigirEntradaPermitida());

        assertAll(
                () -> assertDoesNotThrow(() -> UsuarioDePrueba.registrado().exigirEntradaPermitida()),
                () -> assertDoesNotThrow(() -> UsuarioDePrueba.activo().exigirEntradaPermitida()),
                () -> assertDoesNotThrow(() -> suspendido().exigirEntradaPermitida()),
                () -> assertEquals(CuentaBloqueada.MENSAJE, bloqueada.getMessage()),
                () -> assertEquals(CredencialesInvalidas.MENSAJE, baja.getMessage()));
    }

    private static Usuario suspendido() {
        Usuario usuario = UsuarioDePrueba.activo();
        usuario.suspender("Revisión de documentos", AHORA.plusSeconds(60));
        return usuario;
    }

    private static Usuario bloqueado() {
        Usuario usuario = UsuarioDePrueba.activo();
        usuario.bloquear("Fraude confirmado", AHORA.plusSeconds(60));
        return usuario;
    }

    private static Usuario dadoDeBaja() {
        Usuario usuario = UsuarioDePrueba.registrado();
        usuario.darDeBaja("Ya no quiero la cuenta", AHORA.plusSeconds(60));
        return usuario;
    }

    @Test
    @DisplayName("Invariante 7: el suspendido entra a ver el motivo, pero no compra")
    void suspendidoEntraPeroNoCompra() {
        Usuario usuario = UsuarioDePrueba.activo();
        usuario.suspender("Cargo no reconocido", AHORA.plusSeconds(60));

        assertAll(
                () -> assertTrue(usuario.puedeIniciarSesion()),
                () -> assertFalse(usuario.puedeComprar()),
                () -> assertFalse(usuario.puedeVender(true)));
    }

    @Test
    @DisplayName("Invariante 7: el bloqueado no inicia sesion")
    void bloqueadoNoIniciaSesion() {
        Usuario usuario = UsuarioDePrueba.activo();
        usuario.bloquear("Fraude confirmado", AHORA.plusSeconds(60));

        assertAll(
                () -> assertFalse(usuario.puedeIniciarSesion()),
                () -> assertFalse(usuario.puedeComprar()),
                () -> assertEquals(EstadoUsuario.BLOQUEADO, usuario.estado()));
    }

    @Test
    @DisplayName("puedeVender exige rol de negocio aprobado ademas de poder comprar")
    void venderExigeRolAprobado() {
        Usuario usuario = UsuarioDePrueba.activo();
        assertAll(
                () -> assertTrue(usuario.puedeVender(true)),
                () -> assertFalse(usuario.puedeVender(false)));
    }

    @Test
    @DisplayName("CP-IDENT-016: sin fecha de nacimiento la app tiene que pedirla")
    void categoriaRestringidaPideFecha() {
        Usuario usuario = UsuarioDePrueba.activoSinFechaDeNacimiento();

        FechaNacimientoRequerida error = assertThrows(FechaNacimientoRequerida.class,
                () -> usuario.puedeComprarCategoriaRestringida(HOY));
        assertTrue(error.getMessage().contains("fecha de nacimiento"));
    }

    @Test
    @DisplayName("CP-IDENT-016: 17 años 11 meses no compra restringida, pero la cuenta sigue ACTIVA")
    void categoriaRestringidaBloqueaMenor() {
        Usuario usuario = activoNacidoEn(HOY.minusYears(18).plusMonths(1));

        assertAll(
                () -> assertEquals(EstadoUsuario.ACTIVO, usuario.estado(),
                        "la prueba debe llegar a la comparacion de edad, no caer en puedeComprar"),
                () -> assertTrue(usuario.puedeComprar(),
                        "con la cuenta activa lo unico que puede bloquear la compra es la edad"),
                () -> assertFalse(usuario.puedeComprarCategoriaRestringida(HOY)));
    }

    @Test
    @DisplayName("CP-IDENT-016: un dia antes de cumplir 18 tampoco compra")
    void categoriaRestringidaRechazaUnDiaAntes() {
        Usuario usuario = activoNacidoEn(HOY.minusYears(18).plusDays(1));

        assertAll(
                () -> assertTrue(usuario.puedeComprar()),
                () -> assertFalse(usuario.puedeComprarCategoriaRestringida(HOY)));
    }

    @Test
    @DisplayName("CP-IDENT-016: el dia que cumple 18 exactos ya compra")
    void categoriaRestringidaPermiteAlCumplirDieciocho() {
        Usuario usuario = activoNacidoEn(HOY.minusYears(18));

        assertTrue(usuario.puedeComprarCategoriaRestringida(HOY));
    }

    @Test
    @DisplayName("CP-IDENT-016: un adulto con cuenta activa si compra categoria restringida")
    void categoriaRestringidaPermiteAdulto() {
        Usuario usuario = activoNacidoEn(HOY.minusYears(30));

        assertTrue(usuario.puedeComprarCategoriaRestringida(HOY));
    }

    @Test
    @DisplayName("Una cuenta que no puede comprar tampoco compra categoria restringida")
    void categoriaRestringidaExigeCuentaActiva() {
        Usuario usuario = UsuarioDePrueba.registrado(AHORA, UsuarioDePrueba.NACIMIENTO_ADULTO);

        assertFalse(usuario.puedeComprarCategoriaRestringida(HOY));
    }

    /** Usuario ACTIVO (verificado y activado) con la fecha de nacimiento indicada. */
    private static Usuario activoNacidoEn(LocalDate nacimiento) {
        Usuario usuario = UsuarioDePrueba.registrado(AHORA, nacimiento);
        usuario.verificarCorreo(AHORA);
        usuario.confirmarTelefono(AHORA);
        usuario.activar(AHORA);
        return usuario;
    }
}
