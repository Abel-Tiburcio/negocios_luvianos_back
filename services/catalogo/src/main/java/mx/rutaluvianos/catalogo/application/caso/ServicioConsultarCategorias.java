package mx.rutaluvianos.catalogo.application.caso;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.port.entrada.ConsultarCategorias;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioAtributosDeCategoria;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioCategorias;
import mx.rutaluvianos.catalogo.application.port.salida.Transaccion;
import mx.rutaluvianos.catalogo.domain.error.CategoriaNoEncontrada;
import mx.rutaluvianos.catalogo.domain.politica.ArmadorDelArbol;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeAdministracion;
import mx.rutaluvianos.catalogo.domain.valor.NodoDelArbol;

/**
 * Lee el árbol con dos consultas (categorías y atributos), sin una consulta por categoría. El filtro de «solo las
 * abiertas» del público vive en {@link ArmadorDelArbol#publico}.
 */
public final class ServicioConsultarCategorias implements ConsultarCategorias {

    private final Transaccion transaccion;
    private final RepositorioCategorias categorias;
    private final RepositorioAtributosDeCategoria atributos;

    public ServicioConsultarCategorias(Transaccion transaccion, RepositorioCategorias categorias,
            RepositorioAtributosDeCategoria atributos) {
        this.transaccion = Objects.requireNonNull(transaccion);
        this.categorias = Objects.requireNonNull(categorias);
        this.atributos = Objects.requireNonNull(atributos);
    }

    @Override
    public List<NodoDelArbol> publico() {
        return transaccion.ejecutar(() -> ArmadorDelArbol.publico(categorias.listarTodas(), atributos.listarTodos()));
    }

    @Override
    public List<NodoDelArbol> completo(ContextoDeLlamada contexto) {
        PoliticaDeAdministracion.exigirAdmin(contexto.actor());
        return transaccion.ejecutar(() -> ArmadorDelArbol.completo(categorias.listarTodas(), atributos.listarTodos()));
    }

    @Override
    public NodoDelArbol una(ContextoDeLlamada contexto, UUID categoriaId) {
        PoliticaDeAdministracion.exigirAdmin(contexto.actor());
        return transaccion.ejecutar(() -> {
            List<NodoDelArbol> arbol = ArmadorDelArbol.completo(categorias.listarTodas(), atributos.listarTodos());
            for (NodoDelArbol raiz : arbol) {
                if (raiz.categoria().id().equals(categoriaId)) {
                    return raiz;
                }
                for (NodoDelArbol hija : raiz.hijas()) {
                    if (hija.categoria().id().equals(categoriaId)) {
                        return hija;
                    }
                }
            }
            throw new CategoriaNoEncontrada();
        });
    }
}
