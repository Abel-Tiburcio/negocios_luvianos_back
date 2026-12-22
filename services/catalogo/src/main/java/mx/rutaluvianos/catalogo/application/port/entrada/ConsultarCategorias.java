package mx.rutaluvianos.catalogo.application.port.entrada;

import java.util.List;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.domain.valor.NodoDelArbol;

/** Lee el árbol de categorías: el público (solo las abiertas) y el del administrador (todas). */
public interface ConsultarCategorias {

    /** Lo que ve cualquier persona, sin sesión: solo categorías abiertas, con sus atributos. */
    List<NodoDelArbol> publico();

    /**
     * Todo el árbol, de cualquier estado.
     *
     * @throws mx.rutaluvianos.catalogo.domain.error.SinPermisoDeAdministracion si no es admin
     * @throws mx.rutaluvianos.catalogo.domain.error.SegundoPasoRequerido        si no pasó el segundo paso
     */
    List<NodoDelArbol> completo(ContextoDeLlamada contexto);

    /**
     * Una categoría con sus atributos (propios y heredados) y sus hijas.
     *
     * @throws mx.rutaluvianos.catalogo.domain.error.CategoriaNoEncontrada si no existe
     */
    NodoDelArbol una(ContextoDeLlamada contexto, UUID categoriaId);
}
