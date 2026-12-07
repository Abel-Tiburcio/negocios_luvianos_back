package mx.rutaluvianos.identidad.domain.modelo;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.estado.Ambito;
import mx.rutaluvianos.identidad.domain.estado.EstadoRol;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.error.AmbitoInvalido;
import mx.rutaluvianos.identidad.domain.error.RolInvalido;
import mx.rutaluvianos.identidad.domain.error.RolYaAsignado;
import mx.rutaluvianos.identidad.domain.error.TransicionInvalida;
import mx.rutaluvianos.identidad.domain.instantanea.EstadoDelRol;
import mx.rutaluvianos.identidad.domain.politica.PermisosPorRol;
import mx.rutaluvianos.identidad.domain.valor.AsignacionDeRolId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Reglas del agregado {@link AsignacionDeRol} (docs/69 §6, reglas 5, 6 y 7).
 *
 * <p>Y al final, la que cierra la decisión 139: {@code Usuario.puedeVender(boolean)} alimentado con la
 * matriz real, sin que nadie se invente el booleano por fuera.</p>
 */
class AsignacionDeRolTest {

    private static final Instant AHORA = Instant.parse("2026-03-01T10:00:00Z");
    private static final UUID NEGOCIO = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final UUID OTRO_NEGOCIO =
            UUID.fromString("99999999-8888-7777-6666-555555555555");
    private static final UUID ADMIN = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");

    // ------------------------------------------------------------------
    // Alta y ámbito (regla 5)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("asignar nace ACTIVO, sin versión escrita y con el rastro de creación en la fecha dada")
    void asignarNaceActiva() {
        AsignacionDeRol dueno = asignacion(Rol.DUENO, NEGOCIO);

        assertAll(
                () -> assertEquals(EstadoRol.ACTIVO, dueno.estado()),
                () -> assertEquals(Rol.DUENO, dueno.rol()),
                () -> assertEquals(Ambito.NEGOCIO, dueno.ambito()),
                () -> assertEquals(NEGOCIO, dueno.negocioId().orElseThrow()),
                () -> assertEquals(AHORA.minusSeconds(60), dueno.desde()),
                () -> assertTrue(dueno.hasta().isEmpty(), "sin hasta = indefinido"),
                () -> assertEquals(ADMIN, dueno.asignadoPor().orElseThrow()),
                () -> assertEquals(dueno.desde(), dueno.creadoEn()),
                () -> assertEquals(dueno.desde(), dueno.actualizadoEn()),
                () -> assertEquals(0L, dueno.version()));
    }

    @Test
    @DisplayName("regla 5: un rol de negocio sin negocio es AmbitoInvalido")
    void unRolDeNegocioSinNegocioEsInvalido() {
        for (Rol rol : List.of(Rol.DUENO, Rol.ENCARGADO, Rol.EMPLEADO)) {
            AmbitoInvalido error = assertThrows(AmbitoInvalido.class,
                    () -> asignacion(rol, null));
            assertTrue(error.getMessage().contains("necesita un negocio"), rol.codigo());
        }
    }

    @Test
    @DisplayName("regla 5: un rol que no es de negocio CON negocio también es AmbitoInvalido")
    void unRolSinNegocioNoSeAtaAUnNegocio() {
        for (Rol rol : List.of(Rol.ADMIN, Rol.OPERADOR, Rol.COBRANZA, Rol.SOPORTE,
                Rol.REPARTIDOR, Rol.TRANSPORTISTA, Rol.CLIENTE)) {
            AmbitoInvalido error = assertThrows(AmbitoInvalido.class,
                    () -> asignacion(rol, NEGOCIO));
            assertTrue(error.getMessage().contains("no se ata a un negocio"), rol.codigo());
        }
    }

    @Test
    @DisplayName("los roles globales (repartidor, transportista, cliente) se dan sin negocio")
    void losGlobalesVanSinNegocio() {
        assertAll(
                () -> assertDoesNotThrow(() -> asignacion(Rol.REPARTIDOR, null)),
                () -> assertDoesNotThrow(() -> asignacion(Rol.TRANSPORTISTA, null)),
                () -> assertDoesNotThrow(() -> asignacion(Rol.CLIENTE, null)),
                () -> assertDoesNotThrow(() -> asignacion(Rol.ADMIN, null)));
    }

    @Test
    @DisplayName("una vigencia que termina antes de empezar (o justo al empezar) es RolInvalido")
    void laVigenciaTieneQueAvanzar() {
        assertAll(
                () -> assertThrows(RolInvalido.class, () -> AsignacionDeRol.asignar(
                        AsignacionDeRolId.generar(), UsuarioId.generar(), NEGOCIO, Rol.ENCARGADO,
                        null, AHORA, AHORA.minusSeconds(1))),
                () -> assertThrows(RolInvalido.class, () -> AsignacionDeRol.asignar(
                        AsignacionDeRolId.generar(), UsuarioId.generar(), NEGOCIO, Rol.ENCARGADO,
                        null, AHORA, AHORA)),
                () -> assertDoesNotThrow(() -> AsignacionDeRol.asignar(
                        AsignacionDeRolId.generar(), UsuarioId.generar(), NEGOCIO, Rol.ENCARGADO,
                        null, AHORA, AHORA.plusSeconds(1))));
    }

    @Test
    @DisplayName("los datos obligatorios se exigen con error de dominio, no con NullPointerException")
    void losObligatoriosSeExigen() {
        assertAll(
                () -> assertThrows(TransicionInvalida.class, () -> AsignacionDeRol.asignar(
                        null, UsuarioId.generar(), NEGOCIO, Rol.DUENO, null, AHORA, null)),
                () -> assertThrows(TransicionInvalida.class, () -> AsignacionDeRol.asignar(
                        AsignacionDeRolId.generar(), null, NEGOCIO, Rol.DUENO, null, AHORA, null)),
                () -> assertThrows(TransicionInvalida.class, () -> AsignacionDeRol.asignar(
                        AsignacionDeRolId.generar(), UsuarioId.generar(), NEGOCIO, null, null,
                        AHORA, null)),
                () -> assertThrows(TransicionInvalida.class, () -> AsignacionDeRol.asignar(
                        AsignacionDeRolId.generar(), UsuarioId.generar(), NEGOCIO, Rol.DUENO, null,
                        null, null)));
    }

    // ------------------------------------------------------------------
    // Revocar (regla 7)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("regla 7: revocar deja REVOCADO y la fecha de fin; la fila no se borra")
    void revocarDejaRevocadoConFecha() {
        AsignacionDeRol dueno = asignacion(Rol.DUENO, NEGOCIO);

        dueno.revocar(AHORA.plusSeconds(300));

        assertAll(
                () -> assertEquals(EstadoRol.REVOCADO, dueno.estado()),
                () -> assertEquals(AHORA.plusSeconds(300), dueno.hasta().orElseThrow()),
                () -> assertEquals(AHORA.plusSeconds(300), dueno.actualizadoEn()),
                () -> assertEquals(NEGOCIO, dueno.negocioId().orElseThrow(),
                        "el rastro del ámbito se conserva"),
                () -> assertEquals(AHORA.minusSeconds(60), dueno.desde(),
                        "el inicio no se toca: es historia"));
    }

    @Test
    @DisplayName("revocar es idempotente: la segunda vez no cambia la fecha ni falla")
    void revocarDosVecesNoCambiaNada() {
        AsignacionDeRol dueno = asignacion(Rol.DUENO, NEGOCIO);

        dueno.revocar(AHORA);
        dueno.revocar(AHORA.plusSeconds(3600));

        assertAll(
                () -> assertEquals(EstadoRol.REVOCADO, dueno.estado()),
                () -> assertEquals(AHORA, dueno.hasta().orElseThrow()),
                () -> assertEquals(AHORA, dueno.actualizadoEn()));
    }

    @Test
    @DisplayName("regla 7: revocar cierra la vigencia en ese momento, aunque hubiera un fin más lejano")
    void revocarCierraLaVigenciaAhora() {
        AsignacionDeRol temporal = AsignacionDeRol.asignar(
                AsignacionDeRolId.generar(), UsuarioId.generar(), NEGOCIO, Rol.EMPLEADO, null,
                AHORA, AHORA.plusSeconds(3600));

        temporal.revocar(AHORA.plusSeconds(60));

        assertEquals(AHORA.plusSeconds(60), temporal.hasta().orElseThrow(),
                "el rol dejó de valer cuando se revocó, no cuando iba a vencer");
    }

    @Test
    @DisplayName("un fin anterior a la revocación no se alarga: el rol ya no valía")
    void revocarNoAlargaLoYaVencido() {
        AsignacionDeRol vencido = AsignacionDeRol.asignar(
                AsignacionDeRolId.generar(), UsuarioId.generar(), NEGOCIO, Rol.EMPLEADO, null,
                AHORA.minusSeconds(7200), AHORA.minusSeconds(3600));

        vencido.revocar(AHORA);

        assertEquals(AHORA.minusSeconds(3600), vencido.hasta().orElseThrow(),
                "revocar no puede devolverle una hora de vigencia a un rol que ya había terminado");
    }

    @Test
    @DisplayName("un rol revocado ya no concede permisos, pero sigue leyéndose como revocado")
    void elRevocadoNoDaPermisos() {
        AsignacionDeRol dueno = asignacion(Rol.DUENO, NEGOCIO);
        dueno.revocar(AHORA);

        assertAll(
                () -> assertFalse(dueno.estaVigente(AHORA)),
                () -> assertFalse(dueno.estaVigente(AHORA.minusSeconds(1))),
                () -> assertTrue(dueno.estado().esTerminal()),
                () -> assertFalse(dueno.estado().concedePermisos()));
    }

    // ------------------------------------------------------------------
    // Suspender / reactivar
    // ------------------------------------------------------------------

    @Test
    @DisplayName("suspender quita los permisos sin cerrar el rol; reactivar los devuelve")
    void suspenderYReactivar() {
        AsignacionDeRol encargado = asignacion(Rol.ENCARGADO, NEGOCIO);

        encargado.suspender(AHORA.plusSeconds(60));
        boolean duranteSuspension = encargado.estaVigente(AHORA.plusSeconds(120));

        encargado.reactivar(AHORA.plusSeconds(180));

        assertAll(
                () -> assertFalse(duranteSuspension),
                () -> assertTrue(encargado.estaVigente(AHORA.plusSeconds(240))),
                () -> assertEquals(EstadoRol.ACTIVO, encargado.estado()),
                () -> assertTrue(encargado.hasta().isEmpty(), "suspender no cierra la vigencia"));
    }

    @Test
    @DisplayName("un rol revocado no se suspende ni se reactiva: se asigna otro")
    void elRevocadoEsFinal() {
        AsignacionDeRol empleado = asignacion(Rol.EMPLEADO, NEGOCIO);
        empleado.revocar(AHORA);

        assertAll(
                () -> assertThrows(TransicionInvalida.class,
                        () -> empleado.suspender(AHORA.plusSeconds(1))),
                () -> assertThrows(TransicionInvalida.class,
                        () -> empleado.reactivar(AHORA.plusSeconds(1))),
                () -> assertEquals(EstadoRol.REVOCADO, empleado.estado()));
    }

    // ------------------------------------------------------------------
    // Vigencia
    // ------------------------------------------------------------------

    @Test
    @DisplayName("estaVigente respeta desde y hasta: antes no, en el borde final tampoco")
    void laVigenciaTieneBordesClaros() {
        AsignacionDeRol temporal = AsignacionDeRol.asignar(
                AsignacionDeRolId.generar(), UsuarioId.generar(), NEGOCIO, Rol.ENCARGADO, null,
                AHORA, AHORA.plusSeconds(3600));

        assertAll(
                () -> assertFalse(temporal.estaVigente(AHORA.minusSeconds(1)), "todavía no empieza"),
                () -> assertTrue(temporal.estaVigente(AHORA), "empieza justo ahora"),
                () -> assertTrue(temporal.estaVigente(AHORA.plusSeconds(3599))),
                () -> assertFalse(temporal.estaVigente(AHORA.plusSeconds(3600)),
                        "en el instante del vencimiento ya no hay permiso"),
                () -> assertTrue(asignacion(Rol.DUENO, NEGOCIO).estaVigente(
                        AHORA.plusSeconds(60L * 60 * 24 * 365)),
                        "sin hasta, sigue vigente años después"));
    }

    // ------------------------------------------------------------------
    // Regla 6: no dos veces el mismo rol en el mismo ámbito
    // ------------------------------------------------------------------

    @Test
    @DisplayName("regla 6: el mismo rol ACTIVO en el mismo negocio choca")
    void elMismoRolEnElMismoAmbitoChoca() {
        AsignacionDeRol primera = asignacion(Rol.ENCARGADO, NEGOCIO);
        AsignacionDeRol segunda = asignacion(Rol.ENCARGADO, NEGOCIO);

        RolYaAsignado error = assertThrows(RolYaAsignado.class,
                () -> segunda.exigirQueNoChoqueCon(List.of(primera)));

        assertTrue(error.getMessage().contains("Encargado"));
    }

    @Test
    @DisplayName("regla 6: el mismo rol en OTRO negocio no choca (una persona, dos tiendas)")
    void elMismoRolEnOtroNegocioEsValido() {
        AsignacionDeRol enUno = asignacion(Rol.DUENO, NEGOCIO);
        AsignacionDeRol enOtro = asignacion(Rol.DUENO, OTRO_NEGOCIO);

        assertDoesNotThrow(() -> enOtro.exigirQueNoChoqueCon(List.of(enUno)));
    }

    @Test
    @DisplayName("regla 6: un rol revocado no impide volver a asignarlo")
    void elRevocadoNoEstorba() {
        AsignacionDeRol vieja = asignacion(Rol.REPARTIDOR, null);
        vieja.revocar(AHORA);

        assertDoesNotThrow(() -> asignacion(Rol.REPARTIDOR, null)
                .exigirQueNoChoqueCon(List.of(vieja)));
    }

    @Test
    @DisplayName("regla 6: el choque con un rol de plataforma también cuenta (admin dos veces)")
    void tambienChocaSinNegocio() {
        AsignacionDeRol primero = asignacion(Rol.ADMIN, null);
        AsignacionDeRol segundo = asignacion(Rol.ADMIN, null);

        assertThrows(RolYaAsignado.class, () -> segundo.exigirQueNoChoqueCon(List.of(primero)));
    }

    @Test
    @DisplayName("roles distintos de la misma persona conviven: dueño y repartidor a la vez")
    void rolesDistintosConvivien() {
        AsignacionDeRol dueno = asignacion(Rol.DUENO, NEGOCIO);
        AsignacionDeRol repartidor = asignacion(Rol.REPARTIDOR, null);

        assertDoesNotThrow(() -> repartidor.exigirQueNoChoqueCon(List.of(dueno)));
    }

    // ------------------------------------------------------------------
    // Reconstrucción desde lo guardado
    // ------------------------------------------------------------------

    @Test
    @DisplayName("reconstruir conserva el estado y la versión; no resucita un revocado")
    void reconstruirConservaElEstado() {
        AsignacionDeRol original = asignacion(Rol.DUENO, NEGOCIO);
        original.revocar(AHORA.plusSeconds(600));

        AsignacionDeRol leida = AsignacionDeRol.reconstruir(estado(original, 3));

        assertAll(
                () -> assertEquals(EstadoRol.REVOCADO, leida.estado()),
                () -> assertEquals(AHORA.plusSeconds(600), leida.hasta().orElseThrow()),
                () -> assertEquals(3L, leida.version()),
                () -> assertEquals(original.id(), leida.id()),
                () -> assertEquals(original.usuarioId(), leida.usuarioId()),
                () -> assertFalse(leida.estaVigente(AHORA.plusSeconds(660))));
    }

    @Test
    @DisplayName("reconstruir rechaza un revocado sin fecha de fin: es un dato corrupto")
    void reconstruirExigeCoherencia() {
        AsignacionDeRol valida = asignacion(Rol.DUENO, NEGOCIO);

        EstadoDelRol sinHasta = new EstadoDelRol(valida.id(), valida.usuarioId(), NEGOCIO,
                Rol.DUENO, EstadoRol.REVOCADO, valida.desde(), null, ADMIN, valida.creadoEn(),
                valida.actualizadoEn(), 0);

        assertThrows(RolInvalido.class, () -> AsignacionDeRol.reconstruir(sinHasta));
    }

    @Test
    @DisplayName("anotarVersion guarda lo que la persistencia escribió, sin validar nada")
    void anotarVersion() {
        AsignacionDeRol asignacion = asignacion(Rol.DUENO, NEGOCIO);

        asignacion.anotarVersion(7);

        assertEquals(7L, asignacion.version());
    }

    // ------------------------------------------------------------------
    // La decisión 139: puedeVender con la matriz real
    // ------------------------------------------------------------------

    @Test
    @DisplayName("puedeVender es true con un rol de negocio vigente (cierra la decisión 139)")
    void puedeVenderConRolDeNegocio() {
        Usuario activo = UsuarioDePrueba.activo();
        List<AsignacionDeRol> roles = List.of(
                asignacion(Rol.ADMIN, null),
                asignacion(Rol.DUENO, NEGOCIO));

        assertTrue(activo.puedeVender(PermisosPorRol.hayRolDeNegocioVigente(roles, AHORA)));
    }

    @Test
    @DisplayName("puedeVender es false sin rol de negocio: el de hoy sigue valiendo")
    void puedeVenderSinRolDeNegocio() {
        Usuario activo = UsuarioDePrueba.activo();

        assertAll(
                () -> assertFalse(activo.puedeVender(
                        PermisosPorRol.hayRolDeNegocioVigente(List.of(), AHORA))),
                () -> assertFalse(activo.puedeVender(PermisosPorRol.hayRolDeNegocioVigente(
                        List.of(asignacion(Rol.CLIENTE, null)), AHORA)),
                        "ser cliente no es operar un negocio"));
    }

    @Test
    @DisplayName("al revocar el rol, puedeVender vuelve a false sin limpiar nada más")
    void revocarDejaDeDarPermiso() {
        Usuario activo = UsuarioDePrueba.activo();
        AsignacionDeRol encargado = asignacion(Rol.ENCARGADO, NEGOCIO);
        List<AsignacionDeRol> roles = List.of(encargado);

        assertTrue(activo.puedeVender(PermisosPorRol.hayRolDeNegocioVigente(roles, AHORA)));

        encargado.revocar(AHORA.plusSeconds(1));

        assertFalse(activo.puedeVender(
                PermisosPorRol.hayRolDeNegocioVigente(roles, AHORA.plusSeconds(2))));
    }

    @Test
    @DisplayName("un empleado activo también habilita puedeVender: cualquiera de los tres, no solo el dueño")
    void cualquierRolDeNegocioHabilitaVender() {
        Usuario activo = UsuarioDePrueba.activo();

        assertAll(
                () -> assertTrue(activo.puedeVender(PermisosPorRol.hayRolDeNegocioVigente(
                        List.of(asignacion(Rol.EMPLEADO, NEGOCIO)), AHORA))),
                () -> assertTrue(activo.puedeVender(PermisosPorRol.hayRolDeNegocioVigente(
                        List.of(asignacion(Rol.DUENO, OTRO_NEGOCIO)), AHORA))));
    }

    // ------------------------------------------------------------------

    private static AsignacionDeRol asignacion(Rol rol, UUID negocioId) {
        return AsignacionDeRol.asignar(AsignacionDeRolId.generar(), UsuarioId.generar(),
                negocioId, rol, ADMIN, AHORA.minusSeconds(60), null);
    }

    /** El mismo estado guardado, con la versión que diga la prueba. */
    private static EstadoDelRol estado(AsignacionDeRol origen, long version) {
        return new EstadoDelRol(origen.id(), origen.usuarioId(),
                origen.negocioId().orElse(null), origen.rol(), origen.estado(), origen.desde(),
                origen.hasta().orElse(null), origen.asignadoPor().orElse(null),
                origen.creadoEn(), origen.actualizadoEn(), version);
    }
}
