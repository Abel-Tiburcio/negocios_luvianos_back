package mx.rutaluvianos.identidad.domain.estado;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Catálogo <strong>cerrado</strong> de acciones: las de docs/43 §6, ni una más (docs/43 §10 y
 * docs/69 §5).
 *
 * <p>Son <strong>55</strong>, repartidas como las agrupa el documento. El documento las titula «las 40
 * acciones», pero al contarlas una por una son 55; manda la lista, no el título (se anotó en la
 * revisión de la entrega 7a-1).</p>
 *
 * <p>El nombre Java va en mayúsculas ({@code PEDIDO_VER}) y el código de negocio va con punto y en
 * minúsculas ({@code pedido.ver}), que es como lo escribe el documento y como se habla de él en una
 * revisión. {@link #codigo()} devuelve esa forma.</p>
 *
 * <p>Por qué es un enum y no una {@code List} de textos: el compilador verifica los nombres. Una
 * acción inventada no compila, y una que se renombre rompe el código en vez de fallar en silencio
 * contra un catálogo de datos (docs/69 §5).</p>
 */
public enum Accion {

    // --- Pedidos (docs/43 §6) ---
    PEDIDO_VER("pedido.ver", Grupo.PEDIDOS),
    PEDIDO_ACEPTAR("pedido.aceptar", Grupo.PEDIDOS),
    PEDIDO_PREPARAR("pedido.preparar", Grupo.PEDIDOS),
    PEDIDO_ASIGNAR_REPARTO("pedido.asignar_reparto", Grupo.PEDIDOS),
    PEDIDO_CANCELAR("pedido.cancelar", Grupo.PEDIDOS),
    PEDIDO_DEVOLVER("pedido.devolver", Grupo.PEDIDOS),
    PEDIDO_MOSTRADOR("pedido.mostrador", Grupo.PEDIDOS),
    PEDIDO_COBRAR("pedido.cobrar", Grupo.PEDIDOS),

    // --- Catálogo ---
    PRODUCTO_CREAR("producto.crear", Grupo.CATALOGO),
    PRODUCTO_EDITAR("producto.editar", Grupo.CATALOGO),
    PRODUCTO_DESACTIVAR("producto.desactivar", Grupo.CATALOGO),
    ARTICULO_STOCK("articulo.stock", Grupo.CATALOGO),
    PRECIO_EDITAR("precio.editar", Grupo.CATALOGO),
    PRECIO_EVENTO_CARGAR("precio_evento.cargar", Grupo.CATALOGO),
    IMAGEN_GESTIONAR("imagen.gestionar", Grupo.CATALOGO),

    // --- Operación del negocio ---
    HORARIO_EDITAR("horario.editar", Grupo.OPERACION),
    ZONA_EDITAR("zona.editar", Grupo.OPERACION),
    SUCURSAL_EDITAR("sucursal.editar", Grupo.OPERACION),
    CAMPANA_CREAR("campana.crear", Grupo.OPERACION),
    CUPON_CREAR("cupon.crear", Grupo.OPERACION),

    // --- Clientes del negocio ---
    CLIENTE_VER("cliente.ver", Grupo.CLIENTES),
    CLIENTE_VERIFICAR("cliente.verificar", Grupo.CLIENTES),
    CLIENTE_RESTRINGIR("cliente.restringir", Grupo.CLIENTES),
    CLIENTE_PERDONAR("cliente.perdonar", Grupo.CLIENTES),

    // --- Personal del negocio ---
    PERSONAL_INVITAR("personal.invitar", Grupo.PERSONAL),
    PERSONAL_REVOCAR("personal.revocar", Grupo.PERSONAL),
    PERSONAL_CAMBIAR_PERMISOS("personal.cambiar_permisos", Grupo.PERSONAL),

    // --- Dinero del negocio ---
    LIQUIDACION_VER("liquidacion.ver", Grupo.DINERO),
    REPORTE_DINERO("reporte.dinero", Grupo.DINERO),
    CLABE_EDITAR("clabe.editar", Grupo.DINERO),
    PLAN_CAMBIAR("plan.cambiar", Grupo.DINERO),

    // --- Reparto ---
    ENTREGA_VER_ASIGNADAS("entrega.ver_asignadas", Grupo.REPARTO),
    ENTREGA_RECOGER("entrega.recoger", Grupo.REPARTO),
    ENTREGA_ENTREGAR("entrega.entregar", Grupo.REPARTO),
    ENTREGA_FALLIDA("entrega.fallida", Grupo.REPARTO),
    EVIDENCIA_SUBIR("evidencia.subir", Grupo.REPARTO),

    // --- Plataforma (solo admin y su equipo) ---
    NEGOCIO_VER("negocio.ver", Grupo.PLATAFORMA),
    NEGOCIO_APROBAR("negocio.aprobar", Grupo.PLATAFORMA),
    NEGOCIO_SUSPENDER("negocio.suspender", Grupo.PLATAFORMA),
    PLAN_DEFINIR("plan.definir", Grupo.PLATAFORMA),
    CAMPANA_GLOBAL("campana.global", Grupo.PLATAFORMA),
    SOPORTE_RESPONDER("soporte.responder", Grupo.PLATAFORMA),
    AUDITORIA_VER("auditoria.ver", Grupo.PLATAFORMA),
    ACCESO_CANJEAR("acceso.canjear", Grupo.PLATAFORMA),
    ACCESO_ORDEN_AUTORIDAD("acceso.orden_autoridad", Grupo.PLATAFORMA),
    NODO_VER("nodo.ver", Grupo.PLATAFORMA),
    NODO_MIGRAR("nodo.migrar", Grupo.PLATAFORMA),
    CONFIG_EDITAR("config.editar", Grupo.PLATAFORMA),
    BOT_CONFIGURAR("bot.configurar", Grupo.PLATAFORMA),

    // --- El propio cliente ---
    PERFIL_EDITAR("perfil.editar", Grupo.CLIENTE),
    DIRECCION_GESTIONAR("direccion.gestionar", Grupo.CLIENTE),
    PEDIDO_CREAR("pedido.crear", Grupo.CLIENTE),
    PEDIDO_CANCELAR_PROPIO("pedido.cancelar_propio", Grupo.CLIENTE),
    CALIFICAR("calificar", Grupo.CLIENTE),
    ARCO_EJERCER("arco.ejercer", Grupo.CLIENTE);

    private final String codigo;
    private final Grupo grupo;

    Accion(String codigo, Grupo grupo) {
        this.codigo = codigo;
        this.grupo = grupo;
    }

    /** Forma del catálogo, con punto y en minúsculas: {@code pedido.ver}. */
    public String codigo() {
        return codigo;
    }

    public Grupo grupo() {
        return grupo;
    }

    /** Todas las acciones de un grupo, para armar el conjunto de un rol sin repetir listas. */
    public static Set<Accion> delGrupo(Grupo grupo) {
        EnumSet<Accion> acciones = EnumSet.noneOf(Accion.class);
        for (Accion accion : values()) {
            if (accion.grupo == grupo) {
                acciones.add(accion);
            }
        }
        return Collections.unmodifiableSet(acciones);
    }

    /**
     * Las secciones de docs/43 §6. {@link #esDelNegocio()} separa lo que un negocio puede hacer de
     * lo que solo la plataforma manda: es la frontera que impide que un dueño se quede con
     * {@code nodo.migrar} o {@code auditoria.ver} (docs/43 §3 y §4).
     */
    public enum Grupo {

        PEDIDOS(true),
        CATALOGO(true),
        OPERACION(true),
        CLIENTES(true),
        PERSONAL(true),
        DINERO(true),
        REPARTO(false),
        PLATAFORMA(false),
        CLIENTE(false);

        private final boolean delNegocio;

        Grupo(boolean delNegocio) {
            this.delNegocio = delNegocio;
        }

        /**
         * Dice si el grupo pertenece al día a día de un negocio (pedidos, catálogo, operación,
         * clientes, personal y dinero), que es exactamente lo que docs/43 §6 le da al {@code dueno}.
         */
        public boolean esDelNegocio() {
            return delNegocio;
        }
    }
}
