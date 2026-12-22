package mx.rutaluvianos.identidad.domain.politica;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.error.NoPuedesAsignarteEseRol;
import mx.rutaluvianos.identidad.domain.error.SinPermisoParaAsignar;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.valor.AsignacionDeRolId;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/** Quién puede invitar a qué (docs/83 I2 a I7), con todos los roles del catálogo. */
class ReglasDeInvitacionTest {

    private static final Instant AHORA = Instant.parse("2026-12-22T10:00:00Z");
    private static final UUID X = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID Y = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UsuarioId QUIEN = UsuarioId.generar();

    private static List<AsignacionDeRol> con(Rol rol, UUID negocio) {
        return List.of(AsignacionDeRol.asignar(AsignacionDeRolId.generar(), QUIEN, negocio, rol, null,
                AHORA.minusSeconds(60), null));
    }

    @Test
    @DisplayName("I1, I4, I5: el dueño de X solo puede invitar encargado y empleado de X")
    void elDuenoSoloInvitaEncargadoYEmpleado() {
        List<AsignacionDeRol> dueno = con(Rol.DUENO, X);

        assertAll(
                () -> assertTrue(ReglasDeInvitacion.puedeInvitar(dueno, Rol.EMPLEADO, X, AHORA)),
                () -> assertTrue(ReglasDeInvitacion.puedeInvitar(dueno, Rol.ENCARGADO, X, AHORA)),
                () -> assertFalse(ReglasDeInvitacion.puedeInvitar(dueno, Rol.DUENO, X, AHORA)),
                () -> assertFalse(ReglasDeInvitacion.puedeInvitar(dueno, Rol.ADMIN, X, AHORA)),
                () -> assertFalse(ReglasDeInvitacion.puedeInvitar(dueno, Rol.OPERADOR, X, AHORA)));
    }

    @Test
    @DisplayName("I3: el dueño de X no invita a Y; con rol de plataforma (sin negocio) tampoco")
    void elDuenoNoInvitaFueraDeSuNegocio() {
        List<AsignacionDeRol> dueno = con(Rol.DUENO, X);

        assertAll(
                () -> assertFalse(ReglasDeInvitacion.puedeInvitar(dueno, Rol.EMPLEADO, Y, AHORA)),
                () -> assertFalse(ReglasDeInvitacion.puedeInvitar(dueno, Rol.SOPORTE, null, AHORA)),
                () -> assertThrows(SinPermisoParaAsignar.class,
                        () -> ReglasDeInvitacion.exigirPuedeInvitar(QUIEN, dueno, Rol.EMPLEADO, Y, AHORA)),
                () -> assertThrows(SinPermisoParaAsignar.class,
                        () -> ReglasDeInvitacion.exigirPuedeInvitar(QUIEN, dueno, Rol.ADMIN, null, AHORA)));
    }

    @Test
    @DisplayName("I6, I7: el admin invita operador, soporte y cobranza; nunca admin ni roles de negocio ni globales")
    void elAdminSoloInvitaPersonal() {
        List<AsignacionDeRol> admin = con(Rol.ADMIN, null);

        for (Rol rol : Rol.values()) {
            boolean debe = rol == Rol.OPERADOR || rol == Rol.SOPORTE || rol == Rol.COBRANZA;
            assertTrue(ReglasDeInvitacion.puedeInvitar(admin, rol, null, AHORA) == debe, rol.codigo());
        }
        assertFalse(ReglasDeInvitacion.puedeInvitar(admin, Rol.EMPLEADO, X, AHORA),
                "el admin no es dueño de X: no invita a su equipo");
    }

    @Test
    @DisplayName("I2: encargado, empleado, operador, soporte, cobranza y repartidor no invitan a nadie")
    void losDemasRolesNoInvitan() {
        for (Rol rol : new Rol[] {Rol.ENCARGADO, Rol.EMPLEADO, Rol.OPERADOR, Rol.SOPORTE, Rol.COBRANZA,
                Rol.REPARTIDOR, Rol.TRANSPORTISTA, Rol.CLIENTE}) {
            UUID negocio = rol.esDeNegocio() ? X : null;
            List<AsignacionDeRol> roles = con(rol, negocio);
            assertFalse(ReglasDeInvitacion.puedeInvitar(roles, Rol.EMPLEADO, X, AHORA), rol.codigo());
            assertFalse(ReglasDeInvitacion.puedeInvitar(roles, Rol.SOPORTE, null, AHORA), rol.codigo());
        }
    }

    @Test
    @DisplayName("un rol vencido o revocado no autoriza")
    void unRolVencidoNoAutoriza() {
        AsignacionDeRol vencido = AsignacionDeRol.asignar(AsignacionDeRolId.generar(), QUIEN, X, Rol.DUENO, null,
                AHORA.minusSeconds(3600), AHORA.minusSeconds(60));
        AsignacionDeRol revocado = AsignacionDeRol.asignar(AsignacionDeRolId.generar(), QUIEN, X, Rol.DUENO, null,
                AHORA.minusSeconds(3600), null);
        revocado.revocar(AHORA.minusSeconds(30));

        assertFalse(ReglasDeInvitacion.puedeInvitar(List.of(vencido), Rol.EMPLEADO, X, AHORA));
        assertFalse(ReglasDeInvitacion.puedeInvitar(List.of(revocado), Rol.EMPLEADO, X, AHORA));
    }

    @Test
    @DisplayName("entradas nulas no autorizan nada (deny-by-default)")
    void nuloNoAutoriza() {
        assertAll(
                () -> assertFalse(ReglasDeInvitacion.puedeInvitar(null, Rol.EMPLEADO, X, AHORA)),
                () -> assertFalse(ReglasDeInvitacion.puedeInvitar(con(Rol.DUENO, X), null, X, AHORA)),
                () -> assertFalse(ReglasDeInvitacion.puedeInvitar(con(Rol.DUENO, X), Rol.EMPLEADO, X, null)),
                () -> assertThrows(SinPermisoParaAsignar.class,
                        () -> ReglasDeInvitacion.exigirPuedeInvitar(null, con(Rol.DUENO, X), Rol.EMPLEADO, X, AHORA)));
    }

    @Test
    @DisplayName("exigirPuedeInvitar deja pasar al dueño de ese negocio y al admin en su ámbito")
    void exigirDejaPasar() {
        assertDoesNotThrow(() -> ReglasDeInvitacion.exigirPuedeInvitar(QUIEN, con(Rol.DUENO, X), Rol.EMPLEADO, X, AHORA));
        assertDoesNotThrow(() -> ReglasDeInvitacion.exigirPuedeInvitar(QUIEN, con(Rol.ADMIN, null), Rol.COBRANZA, null, AHORA));
    }

    @Test
    @DisplayName("nadie se invita a sí mismo: mismo correo (aunque cambien mayúsculas) es NoPuedesAsignarteEseRol")
    void nadieSeInvitaASiMismo() {
        assertThrows(NoPuedesAsignarteEseRol.class, () -> ReglasDeInvitacion
                .exigirQueNoSeInviteASiMismo(new Correo("a@b.com"), new Correo("A@B.com")));
        assertDoesNotThrow(() -> ReglasDeInvitacion
                .exigirQueNoSeInviteASiMismo(new Correo("a@b.com"), new Correo("c@b.com")));
    }
}
