package mx.rutaluvianos.identidad.domain.modelo;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.error.HashInvalido;

/** La contraseña temporal en el dominio (docs/85 §4, T1, T7 y T9): vigente hasta su caducidad y se apaga al cambiarla. */
class UsuarioContrasenaTemporalTest {

    private static final Instant AHORA = UsuarioDePrueba.REGISTRO;
    private static final Duration SIETE_DIAS = Duration.ofDays(7);

    @Test
    @DisplayName("T9: una cuenta nueva no es temporal ni está vigente")
    void sinMarcaPorDefecto() {
        Usuario usuario = UsuarioDePrueba.registrado();

        assertAll(
                () -> assertFalse(usuario.tieneContrasenaTemporal()),
                () -> assertFalse(usuario.contrasenaTemporalVigente(AHORA)),
                () -> assertFalse(usuario.contrasenaTemporalVencida(AHORA)),
                () -> assertTrue(usuario.contrasenaTemporalVenceEn().isEmpty()));
    }

    @Test
    @DisplayName("T1/T7: marcada, es vigente hasta su caducidad; en el instante exacto y después ya no sirve")
    void vigenteHastaCaducar() {
        Usuario usuario = UsuarioDePrueba.registrado();
        usuario.marcarContrasenaTemporal(AHORA.plus(SIETE_DIAS), AHORA);

        assertAll(
                () -> assertTrue(usuario.tieneContrasenaTemporal()),
                () -> assertTrue(usuario.contrasenaTemporalVigente(AHORA)),
                () -> assertTrue(usuario.contrasenaTemporalVigente(AHORA.plus(SIETE_DIAS).minusSeconds(1))),
                () -> assertFalse(usuario.contrasenaTemporalVigente(AHORA.plus(SIETE_DIAS))),
                () -> assertFalse(usuario.contrasenaTemporalVigente(AHORA.plus(SIETE_DIAS).plusSeconds(1))),
                () -> assertTrue(usuario.contrasenaTemporalVencida(AHORA.plus(SIETE_DIAS))),
                () -> assertFalse(usuario.contrasenaTemporalVencida(AHORA.plus(SIETE_DIAS).minusSeconds(1))));
    }

    @Test
    @DisplayName("T1 [abuso]: no se puede marcar una temporal sin caducidad, ni caducada, ni con fechas vacías")
    void siempreCaduca() {
        Usuario usuario = UsuarioDePrueba.registrado();

        assertAll(
                () -> assertThrows(RuntimeException.class, () -> usuario.marcarContrasenaTemporal(null, AHORA)),
                () -> assertThrows(HashInvalido.class, () -> usuario.marcarContrasenaTemporal(AHORA, AHORA)),
                () -> assertThrows(HashInvalido.class,
                        () -> usuario.marcarContrasenaTemporal(AHORA.minusSeconds(1), AHORA)),
                () -> assertFalse(usuario.tieneContrasenaTemporal(), "ningún intento fallido deja la marca"));
    }

    @Test
    @DisplayName("T5/T8: cambiar la contraseña apaga la marca y la caducidad")
    void cambiarLaApaga() {
        Usuario usuario = UsuarioDePrueba.registrado();
        usuario.marcarContrasenaTemporal(AHORA.plus(SIETE_DIAS), AHORA);

        usuario.cambiarContrasena("$argon2id$v=19$nuevoHash", AHORA.plusSeconds(60));

        assertAll(
                () -> assertFalse(usuario.tieneContrasenaTemporal()),
                () -> assertTrue(usuario.contrasenaTemporalVenceEn().isEmpty()),
                () -> assertFalse(usuario.contrasenaTemporalVigente(AHORA.plusSeconds(61))));
    }
}
