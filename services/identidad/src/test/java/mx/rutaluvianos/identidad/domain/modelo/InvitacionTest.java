package mx.rutaluvianos.identidad.domain.modelo;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.error.AmbitoInvalido;
import mx.rutaluvianos.identidad.domain.error.InvitacionInvalida;
import mx.rutaluvianos.identidad.domain.error.RolInvalido;
import mx.rutaluvianos.identidad.domain.error.TransicionInvalida;
import mx.rutaluvianos.identidad.domain.estado.EstadoInvitacion;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.instantanea.EstadoDeLaInvitacion;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.InvitacionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/** El agregado {@link Invitacion} solo, sin casos de uso ni base (docs/83 I10 a I14). */
class InvitacionTest {

    private static final Instant AHORA = Instant.parse("2026-12-22T10:00:00Z");
    private static final Duration VIGENCIA = Duration.ofHours(48);
    private static final UUID NEGOCIO = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final String HUELLA = "a".repeat(64);

    private static Invitacion nueva(Rol rol, UUID negocio) {
        return Invitacion.invitar(InvitacionId.generar(), new Correo("Ana@Correo.com"), rol, negocio,
                UUID.randomUUID(), HUELLA, AHORA, VIGENCIA);
    }

    @Test
    @DisplayName("nace PENDIENTE, con el correo normalizado y vencimiento a las 48 h")
    void nacePendiente() {
        Invitacion invitacion = nueva(Rol.EMPLEADO, NEGOCIO);

        assertAll(
                () -> assertEquals(EstadoInvitacion.PENDIENTE, invitacion.estado()),
                () -> assertEquals("ana@correo.com", invitacion.correo().valor()),
                () -> assertEquals(AHORA.plus(VIGENCIA), invitacion.venceEn()),
                () -> assertTrue(invitacion.estaVigente(AHORA)));
    }

    @Test
    @DisplayName("I12: vigente hasta el último instante antes de vencer; en el instante exacto ya no")
    void elVencimientoEsExclusivo() {
        Invitacion invitacion = nueva(Rol.EMPLEADO, NEGOCIO);

        assertAll(
                () -> assertTrue(invitacion.estaVigente(AHORA.plus(VIGENCIA).minusMillis(1))),
                () -> assertFalse(invitacion.estaVigente(AHORA.plus(VIGENCIA))),
                () -> assertFalse(invitacion.estaVigente(AHORA.plus(VIGENCIA).plusSeconds(1))));
    }

    @Test
    @DisplayName("sólo se invita a operador, soporte, cobranza, encargado y empleado: admin, dueño y roles globales son RolInvalido")
    void elTechoDelCatalogo() {
        for (Rol rol : new Rol[] {Rol.ADMIN, Rol.DUENO, Rol.REPARTIDOR, Rol.TRANSPORTISTA, Rol.CLIENTE}) {
            UUID negocio = rol.esDeNegocio() ? NEGOCIO : null;
            assertThrows(RolInvalido.class, () -> nueva(rol, negocio), rol.codigo());
        }
        for (Rol rol : new Rol[] {Rol.OPERADOR, Rol.SOPORTE, Rol.COBRANZA}) {
            assertFalse(nueva(rol, null).rol().esDeNegocio());
        }
    }

    @Test
    @DisplayName("regla 5: un rol de negocio exige negocio y uno de plataforma no lo admite")
    void elAmbitoCuadra() {
        assertThrows(AmbitoInvalido.class, () -> nueva(Rol.EMPLEADO, null));
        assertThrows(AmbitoInvalido.class, () -> nueva(Rol.ENCARGADO, null));
        assertThrows(AmbitoInvalido.class, () -> nueva(Rol.SOPORTE, NEGOCIO));
    }

    @Test
    @DisplayName("I11: aceptar la gasta: queda ACEPTADA con quién y cuándo; aceptarla otra vez es InvitacionInvalida")
    void aceptarGasta() {
        Invitacion invitacion = nueva(Rol.EMPLEADO, NEGOCIO);
        UsuarioId quien = UsuarioId.generar();

        invitacion.aceptar(quien, AHORA.plusSeconds(5));

        assertAll(
                () -> assertEquals(EstadoInvitacion.ACEPTADA, invitacion.estado()),
                () -> assertEquals(quien.valor(), invitacion.usuarioId().orElseThrow()),
                () -> assertEquals(AHORA.plusSeconds(5), invitacion.aceptadaEn().orElseThrow()),
                () -> assertThrows(InvitacionInvalida.class, () -> invitacion.aceptar(quien, AHORA.plusSeconds(6))));
    }

    @Test
    @DisplayName("I12: una vencida no se acepta")
    void unaVencidaNoSeAcepta() {
        Invitacion invitacion = nueva(Rol.EMPLEADO, NEGOCIO);

        assertThrows(InvitacionInvalida.class, () -> invitacion.aceptar(UsuarioId.generar(), AHORA.plus(VIGENCIA)));
        assertEquals(EstadoInvitacion.PENDIENTE, invitacion.estado(), "un intento fallido no cambia nada");
    }

    @Test
    @DisplayName("I14: anular deja ANULADA, es idempotente y una aceptada ya no se anula")
    void anular() {
        Invitacion invitacion = nueva(Rol.EMPLEADO, NEGOCIO);

        invitacion.anular(AHORA);
        invitacion.anular(AHORA.plusSeconds(1));
        assertAll(
                () -> assertEquals(EstadoInvitacion.ANULADA, invitacion.estado()),
                () -> assertThrows(InvitacionInvalida.class, () -> invitacion.aceptar(UsuarioId.generar(), AHORA)));

        Invitacion aceptada = nueva(Rol.EMPLEADO, NEGOCIO);
        aceptada.aceptar(UsuarioId.generar(), AHORA);
        assertThrows(TransicionInvalida.class, () -> aceptada.anular(AHORA));
    }

    @Test
    @DisplayName("I10: la comparación de la huella es exacta (una letra distinta no coincide) y null no coincide")
    void laHuellaSeComparaExacta() {
        Invitacion invitacion = nueva(Rol.EMPLEADO, NEGOCIO);

        assertAll(
                () -> assertTrue(invitacion.coincideConHuella(HUELLA)),
                () -> assertFalse(invitacion.coincideConHuella("a".repeat(63) + "b")),
                () -> assertFalse(invitacion.coincideConHuella("a".repeat(63))),
                () -> assertFalse(invitacion.coincideConHuella("")),
                () -> assertFalse(invitacion.coincideConHuella(null)));
    }

    @Test
    @DisplayName("I19: esPara compara el correo normalizado")
    void esParaElCorreo() {
        Invitacion invitacion = nueva(Rol.EMPLEADO, NEGOCIO);

        assertAll(
                () -> assertTrue(invitacion.esPara(new Correo("ANA@correo.com"))),
                () -> assertFalse(invitacion.esPara(new Correo("otra@correo.com"))),
                () -> assertFalse(invitacion.esPara(null)));
    }

    @Test
    @DisplayName("I15: toString no trae ni el correo ni la huella")
    void toStringSinDatos() {
        String texto = nueva(Rol.EMPLEADO, NEGOCIO).toString();

        assertAll(
                () -> assertFalse(texto.contains("ana@correo.com")),
                () -> assertFalse(texto.contains(HUELLA)));
    }

    @Test
    @DisplayName("sin huella, sin vigencia positiva o sin quién invita no hay invitación")
    void datosObligatorios() {
        assertThrows(TransicionInvalida.class, () -> Invitacion.invitar(InvitacionId.generar(),
                new Correo("a@b.com"), Rol.EMPLEADO, NEGOCIO, UUID.randomUUID(), " ", AHORA, VIGENCIA));
        assertThrows(TransicionInvalida.class, () -> Invitacion.invitar(InvitacionId.generar(),
                new Correo("a@b.com"), Rol.EMPLEADO, NEGOCIO, UUID.randomUUID(), HUELLA, AHORA, Duration.ZERO));
        assertThrows(TransicionInvalida.class, () -> Invitacion.invitar(InvitacionId.generar(),
                new Correo("a@b.com"), Rol.EMPLEADO, NEGOCIO, null, HUELLA, AHORA, VIGENCIA));
    }

    @Test
    @DisplayName("reconstruir rechaza un estado incoherente: aceptada sin quién, o con quién sin estar aceptada")
    void reconstruirEsCoherente() {
        var base = nueva(Rol.EMPLEADO, NEGOCIO);
        assertThrows(TransicionInvalida.class, () -> Invitacion.reconstruir(new EstadoDeLaInvitacion(
                base.id(), base.correo(), base.rol(), NEGOCIO, base.invitadoPor(), HUELLA, AHORA,
                AHORA.plus(VIGENCIA), EstadoInvitacion.ACEPTADA, null, null, AHORA)));
        assertThrows(TransicionInvalida.class, () -> Invitacion.reconstruir(new EstadoDeLaInvitacion(
                base.id(), base.correo(), base.rol(), NEGOCIO, base.invitadoPor(), HUELLA, AHORA,
                AHORA.plus(VIGENCIA), EstadoInvitacion.PENDIENTE, AHORA, UUID.randomUUID(), AHORA)));
    }
}
