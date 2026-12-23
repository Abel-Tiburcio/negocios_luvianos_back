package mx.rutaluvianos.catalogo.application.caso;

import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.FichaPublicaDeNegocio;
import mx.rutaluvianos.catalogo.application.port.entrada.ConsultarFichaDeNegocio;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioCategorias;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioNegocios;
import mx.rutaluvianos.catalogo.application.port.salida.Transaccion;
import mx.rutaluvianos.catalogo.domain.error.NegocioNoEncontrado;
import mx.rutaluvianos.catalogo.domain.modelo.Categoria;

/**
 * La ficha pública: sin sesión y sin negocio activo. La base solo deja leer los negocios {@code ACTIVO}
 * ({@code lectura_publica}); uno que no existe y uno que no está aprobado dan el MISMO 404. Solo se leen las columnas
 * públicas y el nombre de la categoría (2 consultas).
 */
public final class ServicioConsultarFichaDeNegocio implements ConsultarFichaDeNegocio {

    private final Transaccion transaccion;
    private final RepositorioNegocios negocios;
    private final RepositorioCategorias categorias;

    public ServicioConsultarFichaDeNegocio(Transaccion transaccion, RepositorioNegocios negocios,
            RepositorioCategorias categorias) {
        this.transaccion = Objects.requireNonNull(transaccion);
        this.negocios = Objects.requireNonNull(negocios);
        this.categorias = Objects.requireNonNull(categorias);
    }

    @Override
    public FichaPublicaDeNegocio ejecutar(UUID negocioId) {
        return transaccion.ejecutar(() -> {
            FichaPublicaDeNegocio ficha = negocios.buscarFichaPublica(negocioId).orElseThrow(NegocioNoEncontrado::new);
            if (ficha.categoriaId() == null) {
                return ficha;
            }
            return ficha.conCategoria(categorias.buscar(ficha.categoriaId()).map(Categoria::nombre)
                    .map(n -> n.texto()).orElse(null));
        });
    }
}
