package mx.rutaluvianos.identidad.domain.politica;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.estado.Accion;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.valor.AsignacionDeRolId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * La matriz rol → acciones de docs/43 §6, fila por fila (docs/69 §5).
 *
 * <p>Se comprueba contra las filas escritas del documento, no contra la implementación: si mañana alguien
 * «arregla» la matriz moviendo una acción de sitio, esta prueba lo dice. Y comprueba lo que el documento
 * deja en una frase y es lo más fácil de romper: que el dueño <strong>no</strong> herede las acciones de
 * la plataforma.</p>
 */
class PermisosPorRolTest {

    private static final Instant AHORA = Instant.parse("2026-03-01T10:00:00Z");
    private static final UUID NEGOCIO = UUID.fromString("11111111-2222-3333-4444-555555555555");

    @Test
    @DisplayName("los diez roles tienen fila en la matriz: ninguno se queda sin permisos por olvido")
    void losDiezRolesEstanCubiertos() {
        assertAll(
                () -> assertEquals(Set.of(Rol.values()), PermisosPorRol.rolesCubiertos()),
                () -> assertEquals(10, PermisosPorRol.rolesCubiertos().size()));
    }

    @Test
    @DisplayName("admin: las 55 acciones del catálogo (docs/43 §6: «todo, con llave para lo sensible»)")
    void adminLoTieneTodo() {
        assertAll(
                () -> assertEquals(55, PermisosPorRol.de(Rol.ADMIN).size()),
                () -> assertEquals(Set.of(Accion.values()), PermisosPorRol.de(Rol.ADMIN)),
                () -> assertTrue(PermisosPorRol.permite(Rol.ADMIN, Accion.NODO_MIGRAR)),
                () -> assertTrue(PermisosPorRol.permite(Rol.ADMIN, Accion.AUDITORIA_VER)));
    }

    @Test
    @DisplayName("dueno: las 31 del negocio y NINGUNA de plataforma (no es un admin encubierto)")
    void elDuenoTieneLoSuyoYNoLoDeLaPlataforma() {
        Set<Accion> delDueno = PermisosPorRol.de(Rol.DUENO);

        assertAll(
                () -> assertEquals(31, delDueno.size()),
                () -> assertTrue(delDueno.containsAll(Accion.delGrupo(Accion.Grupo.PEDIDOS))),
                () -> assertTrue(delDueno.containsAll(Accion.delGrupo(Accion.Grupo.CATALOGO))),
                () -> assertTrue(delDueno.containsAll(Accion.delGrupo(Accion.Grupo.OPERACION))),
                () -> assertTrue(delDueno.containsAll(Accion.delGrupo(Accion.Grupo.CLIENTES))),
                () -> assertTrue(delDueno.containsAll(Accion.delGrupo(Accion.Grupo.PERSONAL))),
                () -> assertTrue(delDueno.containsAll(Accion.delGrupo(Accion.Grupo.DINERO))),
                () -> assertFalse(delDueno.contains(Accion.NODO_MIGRAR),
                        "un nodo no es de nadie más que de la plataforma"),
                () -> assertFalse(delDueno.contains(Accion.AUDITORIA_VER)),
                () -> assertFalse(delDueno.contains(Accion.ACCESO_CANJEAR)),
                () -> assertFalse(delDueno.contains(Accion.PLAN_DEFINIR)),
                () -> assertFalse(delDueno.contains(Accion.NEGOCIO_APROBAR)),
                () -> assertFalse(delDueno.contains(Accion.CALIFICAR),
                        "calificar es del cliente, no del dueño"),
                () -> assertFalse(delDueno.contains(Accion.ENTREGA_ENTREGAR),
                        "entregar es del reparto, no del dueño"),
                () -> assertFalse(delDueno.contains(Accion.PERFIL_EDITAR)));
    }

    @Test
    @DisplayName("encargado: pedido.* (8) + producto.editar + articulo.stock + precio.editar + cliente.ver")
    void elEncargadoTieneDoce() {
        assertEquals(Set.of(
                Accion.PEDIDO_VER, Accion.PEDIDO_ACEPTAR, Accion.PEDIDO_PREPARAR,
                Accion.PEDIDO_ASIGNAR_REPARTO, Accion.PEDIDO_CANCELAR, Accion.PEDIDO_DEVOLVER,
                Accion.PEDIDO_MOSTRADOR, Accion.PEDIDO_COBRAR,
                Accion.PRODUCTO_EDITAR, Accion.ARTICULO_STOCK, Accion.PRECIO_EDITAR,
                Accion.CLIENTE_VER),
                PermisosPorRol.de(Rol.ENCARGADO));
    }

    @Test
    @DisplayName("encargado no puede crear productos, cargar precios de evento ni invitar personal")
    void elEncargadoNoSePasaDelDiaADia() {
        assertAll(
                () -> assertFalse(PermisosPorRol.permite(Rol.ENCARGADO, Accion.PRODUCTO_CREAR)),
                () -> assertFalse(PermisosPorRol.permite(Rol.ENCARGADO, Accion.PRECIO_EVENTO_CARGAR)),
                () -> assertFalse(PermisosPorRol.permite(Rol.ENCARGADO, Accion.PERSONAL_INVITAR)),
                () -> assertFalse(PermisosPorRol.permite(Rol.ENCARGADO, Accion.REPORTE_DINERO)),
                () -> assertFalse(PermisosPorRol.permite(Rol.ENCARGADO, Accion.PRODUCTO_DESACTIVAR)));
    }

    @Test
    @DisplayName("empleado: ver, preparar, cobrar y mostrador; nada más")
    void elEmpleadoTieneCuatro() {
        assertEquals(Set.of(
                Accion.PEDIDO_VER, Accion.PEDIDO_PREPARAR,
                Accion.PEDIDO_COBRAR, Accion.PEDIDO_MOSTRADOR),
                PermisosPorRol.de(Rol.EMPLEADO));
    }

    @Test
    @DisplayName("operador: nodo.ver (metadatos) · soporte.responder · acceso.canjear")
    void elOperadorTieneTres() {
        assertEquals(Set.of(Accion.NODO_VER, Accion.SOPORTE_RESPONDER, Accion.ACCESO_CANJEAR),
                PermisosPorRol.de(Rol.OPERADOR));
    }

    @Test
    @DisplayName("cobranza: reporte.dinero (solo lectura) · negocio.suspender · acceso.orden_autoridad")
    void laCobranzaTieneTres() {
        assertEquals(Set.of(Accion.REPORTE_DINERO, Accion.NEGOCIO_SUSPENDER,
                Accion.ACCESO_ORDEN_AUTORIDAD),
                PermisosPorRol.de(Rol.COBRANZA));
    }

    @Test
    @DisplayName("soporte: soporte.responder · negocio.ver (metadatos)")
    void soporteTieneDos() {
        assertEquals(Set.of(Accion.SOPORTE_RESPONDER, Accion.NEGOCIO_VER),
                PermisosPorRol.de(Rol.SOPORTE));
    }

    @Test
    @DisplayName("repartidor: las cinco del reparto; ni dinero ni datos del negocio")
    void elRepartidorTieneCinco() {
        assertAll(
                () -> assertEquals(Set.of(
                        Accion.ENTREGA_VER_ASIGNADAS, Accion.ENTREGA_RECOGER,
                        Accion.ENTREGA_ENTREGAR, Accion.ENTREGA_FALLIDA, Accion.EVIDENCIA_SUBIR),
                        PermisosPorRol.de(Rol.REPARTIDOR)),
                () -> assertFalse(PermisosPorRol.permite(Rol.REPARTIDOR, Accion.REPORTE_DINERO)),
                () -> assertFalse(PermisosPorRol.permite(Rol.REPARTIDOR, Accion.CLIENTE_VER)));
    }

    @Test
    @DisplayName("transportista: sin fila propia en docs/43 §6, mismos verbos de reparto sobre un flete")
    void elTransportistaReparteIgualQueElRepartidor() {
        assertEquals(PermisosPorRol.de(Rol.REPARTIDOR), PermisosPorRol.de(Rol.TRANSPORTISTA));
    }

    @Test
    @DisplayName("cliente: sus seis acciones, ninguna sobre el negocio ni sobre otro cliente")
    void elClienteTieneSeis() {
        assertEquals(Set.of(
                Accion.PERFIL_EDITAR, Accion.DIRECCION_GESTIONAR, Accion.PEDIDO_CREAR,
                Accion.PEDIDO_CANCELAR_PROPIO, Accion.CALIFICAR, Accion.ARCO_EJERCER),
                PermisosPorRol.de(Rol.CLIENTE));
    }

    @Test
    @DisplayName("ningún rol de negocio (dueño, encargado, empleado) tiene una acción de plataforma")
    void ningunRolDeNegocioTocaLaPlataforma() {
        Set<Accion> plataforma = Accion.delGrupo(Accion.Grupo.PLATAFORMA);

        for (Rol rol : List.of(Rol.DUENO, Rol.ENCARGADO, Rol.EMPLEADO)) {
            for (Accion accion : plataforma) {
                assertFalse(PermisosPorRol.permite(rol, accion),
                        "el rol %s no puede tener %s".formatted(rol.codigo(), accion.codigo()));
            }
        }
    }

    @Test
    @DisplayName("la matriz es inmutable: no se le puede añadir una acción al rol en ejecución")
    void laMatrizNoSeModifica() {
        Set<Accion> empleado = PermisosPorRol.de(Rol.EMPLEADO);

        assertThrows(UnsupportedOperationException.class,
                () -> empleado.add(Accion.REPORTE_DINERO));
    }

    @Test
    @DisplayName("permite() no lanza con rol o acción nulos: niega, que es lo seguro")
    void niegaAnteDatosAusentes() {
        assertAll(
                () -> assertFalse(PermisosPorRol.permite(null, Accion.PEDIDO_VER)),
                () -> assertFalse(PermisosPorRol.permite(Rol.DUENO, null)),
                () -> assertTrue(PermisosPorRol.de(null).isEmpty()));
    }

    // ------------------------------------------------------------------
    // puedeVender (cierra la decisión 139)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("hayRolDeNegocioVigente: dueño, encargado o empleado activos cuentan; plataforma y global no")
    void soloLosRolesDeNegocioVigentesCuentan() {
        assertAll(
                () -> assertTrue(PermisosPorRol.hayRolDeNegocioVigente(
                        List.of(asignacion(Rol.DUENO, NEGOCIO)), AHORA)),
                () -> assertTrue(PermisosPorRol.hayRolDeNegocioVigente(
                        List.of(asignacion(Rol.ENCARGADO, NEGOCIO)), AHORA)),
                () -> assertTrue(PermisosPorRol.hayRolDeNegocioVigente(
                        List.of(asignacion(Rol.EMPLEADO, NEGOCIO)), AHORA)),
                () -> assertFalse(PermisosPorRol.hayRolDeNegocioVigente(
                        List.of(asignacion(Rol.ADMIN, null)), AHORA)),
                () -> assertFalse(PermisosPorRol.hayRolDeNegocioVigente(
                        List.of(asignacion(Rol.REPARTIDOR, null)), AHORA)),
                () -> assertFalse(PermisosPorRol.hayRolDeNegocioVigente(List.of(), AHORA)),
                () -> assertFalse(PermisosPorRol.hayRolDeNegocioVigente(null, AHORA)));
    }

    @Test
    @DisplayName("un rol revocado o vencido deja de contar para puedeVender")
    void revocarQuitaElRolDeNegocio() {
        AsignacionDeRol dueno = asignacion(Rol.DUENO, NEGOCIO);
        AsignacionDeRol vencido = AsignacionDeRol.asignar(
                AsignacionDeRolId.generar(), UsuarioId.generar(), NEGOCIO, Rol.ENCARGADO, null,
                AHORA.minusSeconds(7200), AHORA.minusSeconds(3600));

        assertTrue(PermisosPorRol.hayRolDeNegocioVigente(List.of(dueno), AHORA));
        boolean valiaAntes = dueno.estaVigente(AHORA.plusSeconds(30));
        dueno.revocar(AHORA.plusSeconds(60));

        assertAll(
                () -> assertTrue(valiaAntes, "antes de revocar seguía valiendo"),
                () -> assertFalse(PermisosPorRol.hayRolDeNegocioVigente(List.of(dueno), AHORA.plusSeconds(60))),
                () -> assertFalse(PermisosPorRol.hayRolDeNegocioVigente(List.of(vencido), AHORA)));
    }

    private static AsignacionDeRol asignacion(Rol rol, UUID negocioId) {
        return AsignacionDeRol.asignar(AsignacionDeRolId.generar(), UsuarioId.generar(),
                negocioId, rol, null, AHORA.minusSeconds(60), null);
    }
}
