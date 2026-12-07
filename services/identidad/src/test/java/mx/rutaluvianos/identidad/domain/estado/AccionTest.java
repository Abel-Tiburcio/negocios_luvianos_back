package mx.rutaluvianos.identidad.domain.estado;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El catálogo cerrado de acciones de docs/43 §6, contado y clasificado.
 *
 * <p>El documento se titula «las 40 acciones», pero la lista tiene <strong>55</strong>. Esta prueba
 * fija el número real y el nombre de cada una: si alguien añade, borra o renombra una acción, aquí se
 * ve, y el §10 del documento prohíbe inventar acciones fuera del catálogo.</p>
 */
class AccionTest {

    /** Las 55 del §6, en el orden en que las agrupa el documento. */
    private static final List<String> CATALOGO = List.of(
            // Pedidos (8)
            "pedido.ver", "pedido.aceptar", "pedido.preparar", "pedido.asignar_reparto",
            "pedido.cancelar", "pedido.devolver", "pedido.mostrador", "pedido.cobrar",
            // Catálogo (7)
            "producto.crear", "producto.editar", "producto.desactivar", "articulo.stock",
            "precio.editar", "precio_evento.cargar", "imagen.gestionar",
            // Operación del negocio (5)
            "horario.editar", "zona.editar", "sucursal.editar", "campana.crear", "cupon.crear",
            // Clientes (4)
            "cliente.ver", "cliente.verificar", "cliente.restringir", "cliente.perdonar",
            // Personal (3)
            "personal.invitar", "personal.revocar", "personal.cambiar_permisos",
            // Dinero del negocio (4)
            "liquidacion.ver", "reporte.dinero", "clabe.editar", "plan.cambiar",
            // Reparto (5)
            "entrega.ver_asignadas", "entrega.recoger", "entrega.entregar", "entrega.fallida",
            "evidencia.subir",
            // Plataforma (13)
            "negocio.ver", "negocio.aprobar", "negocio.suspender", "plan.definir",
            "campana.global", "soporte.responder", "auditoria.ver", "acceso.canjear",
            "acceso.orden_autoridad", "nodo.ver", "nodo.migrar", "config.editar", "bot.configurar",
            // Cliente (6)
            "perfil.editar", "direccion.gestionar", "pedido.crear", "pedido.cancelar_propio",
            "calificar", "arco.ejercer");

    @Test
    @DisplayName("son 55 acciones y sus códigos son exactamente los de docs/43 §6")
    void cincuentaYCincoAcciones() {
        assertAll(
                () -> assertEquals(55, Accion.values().length,
                        "el documento dice «40», pero la lista del §6 tiene 55"),
                () -> assertEquals(CATALOGO, Arrays.stream(Accion.values()).map(Accion::codigo).toList()));
    }

    @Test
    @DisplayName("los grupos suman 55 y separan lo del negocio (31) de lo que no (24)")
    void losGruposSuman() {
        assertEquals(CATALOGO.size(),
                Arrays.stream(Accion.Grupo.values())
                        .mapToInt(grupo -> Accion.delGrupo(grupo).size())
                        .sum());

        assertAll(
                () -> assertEquals(8, Accion.delGrupo(Accion.Grupo.PEDIDOS).size()),
                () -> assertEquals(7, Accion.delGrupo(Accion.Grupo.CATALOGO).size()),
                () -> assertEquals(5, Accion.delGrupo(Accion.Grupo.OPERACION).size()),
                () -> assertEquals(4, Accion.delGrupo(Accion.Grupo.CLIENTES).size()),
                () -> assertEquals(3, Accion.delGrupo(Accion.Grupo.PERSONAL).size()),
                () -> assertEquals(4, Accion.delGrupo(Accion.Grupo.DINERO).size()),
                () -> assertEquals(5, Accion.delGrupo(Accion.Grupo.REPARTO).size()),
                () -> assertEquals(13, Accion.delGrupo(Accion.Grupo.PLATAFORMA).size()),
                () -> assertEquals(6, Accion.delGrupo(Accion.Grupo.CLIENTE).size()));
    }

    @Test
    @DisplayName("31 acciones son del negocio y 24 no (reparto, plataforma y el propio cliente)")
    void lasDelNegocioSonTreintaYUno() {
        long delNegocio = Arrays.stream(Accion.values())
                .filter(accion -> accion.grupo().esDelNegocio())
                .count();

        assertAll(
                () -> assertEquals(31, delNegocio),
                () -> assertTrue(Accion.Grupo.DINERO.esDelNegocio(), "reporte.dinero lo ve el dueño"),
                () -> assertTrue(!Accion.Grupo.PLATAFORMA.esDelNegocio(),
                        "nodo.migrar no es del negocio"),
                () -> assertTrue(!Accion.Grupo.REPARTO.esDelNegocio()),
                () -> assertTrue(!Accion.Grupo.CLIENTE.esDelNegocio()));
    }

    @Test
    @DisplayName("el nombre Java es el código en mayúsculas: pedido.ver -> PEDIDO_VER")
    void elNombreCoincideConElCodigo() {
        for (Accion accion : Accion.values()) {
            assertEquals(accion.codigo().toUpperCase().replace('.', '_'), accion.name(),
                    "el nombre y el código tienen que decir lo mismo: " + accion);
        }
    }

    @Test
    @DisplayName("no hay dos nombres ni dos códigos repetidos")
    void sinRepetidos() {
        Set<String> codigos = new HashSet<>();
        for (Accion accion : Accion.values()) {
            assertTrue(codigos.add(accion.codigo()), "código repetido: " + accion.codigo());
        }
        assertEquals(Accion.values().length, codigos.size());
    }

    @Test
    @DisplayName("delGrupo devuelve un conjunto inmutable: la matriz no se puede tocar en ejecución")
    void delGrupoEsInmutable() {
        Set<Accion> reparto = Accion.delGrupo(Accion.Grupo.REPARTO);

        assertThrows(UnsupportedOperationException.class,
                () -> reparto.add(Accion.NODO_MIGRAR));
    }
}
