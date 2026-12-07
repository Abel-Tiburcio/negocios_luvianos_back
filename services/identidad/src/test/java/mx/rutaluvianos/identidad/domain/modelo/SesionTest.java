package mx.rutaluvianos.identidad.domain.modelo;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;
import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.error.SesionInvalida;
import mx.rutaluvianos.identidad.domain.error.SesionRevocada;
import mx.rutaluvianos.identidad.domain.error.SesionVencida;

class SesionTest {

    private static final Instant AHORA = Instant.parse("2026-12-05T10:00:00Z");
    private static final String HASH = "9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08";

    @Test
    @DisplayName("Sin recordarme vence en 12 h; con recordarme, en 30 días (docs/55 §2.2)")
    void elVencimientoDependeDeRecordarme() {
        Sesion normal = Sesion.abrir(SesionId.generar(), UsuarioId.generar(), HASH,
                "Chrome en Android", "192.168.1.20", false, AHORA);
        Sesion recordada = Sesion.abrir(SesionId.generar(), UsuarioId.generar(), HASH,
                "Chrome en Android", "192.168.1.20", true, AHORA);

        assertAll(
                () -> assertEquals(AHORA.plus(Duration.ofHours(12)), normal.expiraEn()),
                () -> assertEquals(AHORA.plus(Duration.ofDays(30)), recordada.expiraEn()),
                () -> assertEquals(AHORA, normal.creadoEn()),
                () -> assertTrue(normal.revocadaEn().isEmpty()));
    }

    @Test
    @DisplayName("En el instante exacto del vencimiento ya no está vigente y exige volver a entrar")
    void elVencimientoEsExclusivo() {
        Sesion sesion = Sesion.abrir(SesionId.generar(), UsuarioId.generar(), HASH,
                "Chrome", "10.0.0.1", false, AHORA);
        Instant unSegundoAntes = sesion.expiraEn().minusSeconds(1);

        assertAll(
                () -> assertTrue(sesion.estaVigente(unSegundoAntes)),
                () -> assertFalse(sesion.estaVigente(sesion.expiraEn())),
                () -> assertThrows(SesionVencida.class, () -> sesion.exigirVigente(sesion.expiraEn())),
                () -> assertEquals(SesionVencida.MENSAJE,
                        assertThrows(SesionVencida.class,
                                () -> sesion.exigirVigente(sesion.expiraEn())).getMessage()));
    }

    @Test
    @DisplayName("Revocar cierra la sesión y una segunda revocación es SesionRevocada")
    void revocarDosVecesFalla() {
        Sesion sesion = Sesion.abrir(SesionId.generar(), UsuarioId.generar(), HASH,
                "Chrome", "10.0.0.1", false, AHORA);

        sesion.revocar(AHORA.plusSeconds(60));

        assertAll(
                () -> assertEquals(AHORA.plusSeconds(60), sesion.revocadaEn().orElseThrow()),
                () -> assertFalse(sesion.estaVigente(AHORA.plusSeconds(120))),
                () -> assertThrows(SesionRevocada.class,
                        () -> sesion.exigirVigente(AHORA.plusSeconds(120))),
                () -> assertThrows(SesionRevocada.class,
                        () -> sesion.revocar(AHORA.plusSeconds(120))));
    }

    @Test
    @DisplayName("Abrir rechaza sin token hasheado, sin usuario o con un dispositivo imposible")
    void abrirRechazaDatosImposibles() {
        assertAll(
                () -> assertThrows(SesionInvalida.class, () -> Sesion.abrir(SesionId.generar(),
                        UsuarioId.generar(), "  ", "Chrome", "10.0.0.1", false, AHORA)),
                () -> assertThrows(SesionInvalida.class, () -> Sesion.abrir(SesionId.generar(),
                        null, HASH, "Chrome", "10.0.0.1", false, AHORA)),
                () -> assertThrows(SesionInvalida.class, () -> Sesion.abrir(SesionId.generar(),
                        UsuarioId.generar(), HASH, "x".repeat(121), "10.0.0.1", false, AHORA)),
                () -> assertEquals(SesionInvalida.MENSAJE,
                        assertThrows(SesionInvalida.class, () -> Sesion.abrir(SesionId.generar(),
                                UsuarioId.generar(), "", "Chrome", "10.0.0.1", false, AHORA))
                                .getMessage()));
    }

    @Test
    @DisplayName("Reconstruir rechaza una fila que vence o se revoca antes de crearse")
    void reconstruirRechazaFilasImposibles() {
        SesionId id = SesionId.generar();
        UsuarioId usuario = UsuarioId.generar();

        assertAll(
                () -> assertThrows(SesionInvalida.class, () -> Sesion.reconstruir(id, usuario, HASH,
                        "Chrome", "10.0.0.1", AHORA, AHORA, null)),
                () -> assertThrows(SesionInvalida.class, () -> Sesion.reconstruir(id, usuario, HASH,
                        "Chrome", "10.0.0.1", AHORA, AHORA.plusSeconds(10), AHORA.minusSeconds(1))),
                () -> assertThrows(SesionInvalida.class, () -> Sesion.reconstruir(id, usuario, "",
                        "Chrome", "10.0.0.1", AHORA, AHORA.plusSeconds(10), null)));
    }

    @Test
    @DisplayName("Reconstruir conserva la vigencia y el cierre que ya estaban en la base")
    void reconstruirConservaEstado() {
        Instant revocada = AHORA.plusSeconds(60);
        Sesion sesion = Sesion.reconstruir(SesionId.generar(), UsuarioId.generar(), HASH,
                "Chrome", "10.0.0.1", AHORA, AHORA.plusSeconds(600), revocada);

        assertAll(
                () -> assertEquals(revocada, sesion.revocadaEn().orElseThrow()),
                () -> assertFalse(sesion.estaVigente(AHORA.plusSeconds(120))),
                () -> assertThrows(SesionRevocada.class,
                        () -> sesion.exigirVigente(AHORA.plusSeconds(120))));
    }

    @Test
    @DisplayName("toString no lleva el hash del token: los logs no guardan el secreto")
    void toStringNoLlevaElHash() {
        String hash = "hash-que-no-debe-aparecer";
        Sesion sesion = Sesion.abrir(SesionId.generar(), UsuarioId.generar(), hash,
                "Chrome", "10.0.0.1", false, AHORA);

        assertFalse(sesion.toString().contains(hash));
    }
}
