package mx.rutaluvianos.identidad.domain.politica;

import java.time.Instant;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import mx.rutaluvianos.identidad.domain.estado.Accion;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;

/**
 * La matriz <strong>rol → acciones</strong> de docs/43 §6, traducida a código (docs/69 §5).
 *
 * <p>Es una política del dominio, no un dato configurable: el compilador verifica los nombres y el
 * panel no puede cambiarla. Lo que sí es configurable por negocio son las plantillas, y eso es 7b
 * (docs/44).</p>
 *
 * <p><strong>La jerarquía no es un nivel numérico:</strong> se implementa como conjunto de acciones
 * (docs/69 §6). Un encargado no ve lo del dueño porque su conjunto <strong>no incluye</strong> esas
 * acciones, no porque su número sea menor; así no se «sube de nivel» sumando uno.</p>
 *
 * <p><strong>Dos decisiones que la matriz deja abiertas y aquí se cierran:</strong></p>
 * <ul>
 *   <li>{@code dueno} recibe <strong>todas las acciones de negocio</strong> (pedidos, catálogo,
 *       operación, clientes, personal y dinero: 31) y <strong>ninguna de plataforma</strong>. El
 *       documento dice «todas las del negocio»; darle {@code nodo.migrar} o {@code auditoria.ver}
 *       lo convertiría en admin, que es justo lo que prohíben docs/43 §3 y §4 y la regla 3 del
 *       §6 de docs/69.</li>
 *   <li>{@code transportista} no tiene fila propia en docs/43 §6 (es fase 2, docs/22). Se le dan las
 *       cinco acciones de reparto porque son exactamente los mismos verbos sobre un flete; si
 *       docs/22 dice otra cosa, se corrige aquí con el documento delante.</li>
 * </ul>
 */
public final class PermisosPorRol {

    /** La matriz completa: cada rol con su conjunto inmutable de acciones. */
    private static final Map<Rol, Set<Accion>> PERMISOS = construirMatriz();

    private PermisosPorRol() {
    }

    /**
     * Acciones que concede un rol. Nunca devuelve {@code null}: un rol sin fila en la matriz
     * significa «no puede nada», que es la respuesta segura.
     */
    public static Set<Accion> de(Rol rol) {
        if (rol == null) {
            return Set.of();
        }
        return PERMISOS.getOrDefault(rol, Set.of());
    }

    /** Atajo booleano de {@link #de(Rol)} para autorizar una acción concreta. */
    public static boolean permite(Rol rol, Accion accion) {
        return accion != null && de(rol).contains(accion);
    }

    /** Los diez roles tienen entrada; se expone para que una prueba pueda exigirlo sin repetir la lista. */
    public static Set<Rol> rolesCubiertos() {
        return PERMISOS.keySet();
    }

    /**
     * Dice si entre las asignaciones vigentes hay al menos una de <strong>negocio</strong>. Es el
     * dato que cierra la decisión 139: {@code Usuario.puedeVender(boolean)} recibe esto y deja de
     * necesitar que alguien se lo invente por fuera.
     *
     * <p>Solo cuentan las que están {@code ACTIVO} y dentro de su vigencia: al revocar un rol,
     * {@code puedeVender} vuelve a {@code false} sin que nadie tenga que limpiar nada (docs/69 §8).</p>
     */
    public static boolean hayRolDeNegocioVigente(Collection<AsignacionDeRol> asignaciones, Instant ahora) {
        if (asignaciones == null || ahora == null) {
            return false;
        }
        for (AsignacionDeRol asignacion : asignaciones) {
            if (asignacion.rol().esDeNegocio() && asignacion.estaVigente(ahora)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // La matriz, fila por fila (docs/43 §6)
    // ------------------------------------------------------------------

    private static Map<Rol, Set<Accion>> construirMatriz() {
        return Map.ofEntries(
                // «Todo, con llave para lo sensible»: las 55 (docs/43 §6).
                Map.entry(Rol.ADMIN, inmutable(EnumSet.allOf(Accion.class))),

                // nodo.ver (metadatos) · soporte.responder · acceso.canjear.
                Map.entry(Rol.OPERADOR, inmutable(EnumSet.of(
                        Accion.NODO_VER,
                        Accion.SOPORTE_RESPONDER,
                        Accion.ACCESO_CANJEAR))),

                // reporte.dinero (solo lectura) · negocio.suspender (por impago) · acceso.orden_autoridad.
                Map.entry(Rol.COBRANZA, inmutable(EnumSet.of(
                        Accion.REPORTE_DINERO,
                        Accion.NEGOCIO_SUSPENDER,
                        Accion.ACCESO_ORDEN_AUTORIDAD))),

                // soporte.responder · negocio.ver (metadatos).
                Map.entry(Rol.SOPORTE, inmutable(EnumSet.of(
                        Accion.SOPORTE_RESPONDER,
                        Accion.NEGOCIO_VER))),

                // pedidos + catálogo + operación + clientes + personal + dinero (31), nada de plataforma.
                Map.entry(Rol.DUENO, inmutable(accionesDelNegocio())),

                // pedido.* (8) + producto.editar + articulo.stock + precio.editar + cliente.ver.
                Map.entry(Rol.ENCARGADO, inmutable(EnumSet.of(
                        Accion.PEDIDO_VER,
                        Accion.PEDIDO_ACEPTAR,
                        Accion.PEDIDO_PREPARAR,
                        Accion.PEDIDO_ASIGNAR_REPARTO,
                        Accion.PEDIDO_CANCELAR,
                        Accion.PEDIDO_DEVOLVER,
                        Accion.PEDIDO_MOSTRADOR,
                        Accion.PEDIDO_COBRAR,
                        Accion.PRODUCTO_EDITAR,
                        Accion.ARTICULO_STOCK,
                        Accion.PRECIO_EDITAR,
                        Accion.CLIENTE_VER))),

                // pedido.ver · pedido.preparar · pedido.cobrar · pedido.mostrador.
                Map.entry(Rol.EMPLEADO, inmutable(EnumSet.of(
                        Accion.PEDIDO_VER,
                        Accion.PEDIDO_PREPARAR,
                        Accion.PEDIDO_COBRAR,
                        Accion.PEDIDO_MOSTRADOR))),

                // Las cinco del reparto.
                Map.entry(Rol.REPARTIDOR, inmutable(Accion.delGrupo(Accion.Grupo.REPARTO))),

                // Sin fila propia en docs/43 §6 (fase 2): los mismos verbos de reparto sobre un flete.
                Map.entry(Rol.TRANSPORTISTA, inmutable(Accion.delGrupo(Accion.Grupo.REPARTO))),

                // perfil.editar · direccion.gestionar · pedido.crear · pedido.cancelar_propio ·
                // calificar · arco.ejercer.
                Map.entry(Rol.CLIENTE, inmutable(Accion.delGrupo(Accion.Grupo.CLIENTE))));
    }

    /** Las 31 acciones que docs/43 §6 le da al dueño: los seis grupos del día a día del negocio. */
    private static Set<Accion> accionesDelNegocio() {
        EnumSet<Accion> acciones = EnumSet.noneOf(Accion.class);
        for (Accion.Grupo grupo : Accion.Grupo.values()) {
            if (grupo.esDelNegocio()) {
                acciones.addAll(Accion.delGrupo(grupo));
            }
        }
        return acciones;
    }

    /**
     * Copia inmutable. Sin esto, cualquiera que recibiera el conjunto podría añadirle acciones al
     * rol en tiempo de ejecución y la matriz dejaría de ser la del documento.
     */
    private static Set<Accion> inmutable(Set<Accion> acciones) {
        return Collections.unmodifiableSet(EnumSet.copyOf(acciones));
    }
}
