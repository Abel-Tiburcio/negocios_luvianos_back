package mx.rutaluvianos.identidad.domain.modelo;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.error.ErrorDominio;
import mx.rutaluvianos.identidad.domain.error.FechaNacimientoInvalida;

class UsuarioFechaNacimientoTest {

    private static final Instant AHORA = UsuarioDePrueba.REGISTRO;
    private static final LocalDate HOY = LocalDate.of(2026, 12, 5);

    @Test
    @DisplayName("H-03: la fecha se captura al comprar alcohol o tabaco y desbloquea la categoria")
    void registraLaFechaCuandoSePideAlComprar() {
        Usuario usuario = UsuarioDePrueba.activoSinFechaDeNacimiento();

        usuario.registrarFechaNacimiento(LocalDate.of(1990, 5, 20), AHORA.plusSeconds(45));

        assertAll(
                () -> assertEquals(LocalDate.of(1990, 5, 20), usuario.fechaNacimiento().orElseThrow()),
                () -> assertEquals(AHORA.plusSeconds(45), usuario.actualizadoEn()),
                () -> assertTrue(usuario.puedeComprarCategoriaRestringida(HOY)));
    }

    @Test
    @DisplayName("H-03: una fecha futura sigue siendo invalida")
    void rechazaFechaFutura() {
        Usuario usuario = UsuarioDePrueba.activoSinFechaDeNacimiento();
        LocalDate manana = LocalDate.ofInstant(AHORA, ZoneOffset.UTC).plusDays(1);

        assertAll(
                () -> assertThrows(FechaNacimientoInvalida.class,
                        () -> usuario.registrarFechaNacimiento(manana, AHORA)),
                () -> assertTrue(usuario.fechaNacimiento().isEmpty()));
    }

    @Test
    @DisplayName("H-03: una edad imposible (mas de 120 años) se rechaza")
    void rechazaFechaAbsurda() {
        Usuario usuario = UsuarioDePrueba.activoSinFechaDeNacimiento();

        assertThrows(FechaNacimientoInvalida.class,
                () -> usuario.registrarFechaNacimiento(LocalDate.of(1850, 1, 1), AHORA));
    }

    @Test
    @DisplayName("H-03: si ya habia fecha, no se pisa: lanza error de dominio")
    void rechazaSegundaFecha() {
        Usuario usuario = UsuarioDePrueba.activo();

        assertAll(
                () -> assertThrows(ErrorDominio.class,
                        () -> usuario.registrarFechaNacimiento(LocalDate.of(2000, 1, 1), AHORA)),
                () -> assertEquals(UsuarioDePrueba.NACIMIENTO_ADULTO, usuario.fechaNacimiento().orElseThrow()));
    }

    @Test
    @DisplayName("H-03: la fecha nula no se guarda y es error de dominio")
    void rechazaFechaNula() {
        Usuario usuario = UsuarioDePrueba.activoSinFechaDeNacimiento();

        assertThrows(ErrorDominio.class, () -> usuario.registrarFechaNacimiento(null, AHORA));
        assertTrue(usuario.fechaNacimiento().isEmpty());
    }
}
