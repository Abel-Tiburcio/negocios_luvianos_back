package mx.rutaluvianos.catalogo.domain.politica;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

import mx.rutaluvianos.catalogo.domain.error.CategoriaNoAutorizable;
import mx.rutaluvianos.catalogo.domain.error.CategoriaNoPermitida;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeApertura;
import mx.rutaluvianos.catalogo.domain.modelo.Categoria;

/**
 * Qué categoría puede elegir un negocio (docs/84 R2, C4, C5) y cuál puede autorizar el admin (docs/87 N20).
 *
 * <p>Se puede elegir una categoría si <strong>ella y su padre</strong> son {@code ABIERTA}, o {@code CERRADA} con una
 * autorización para ESE negocio. Una {@code PROHIBIDA} (ella o su padre) nunca. Una que no existe da el mismo
 * {@link CategoriaNoPermitida} que una cerrada: así no se averigua cuáles hay.</p>
 */
public final class PoliticaDeCategoriaDeNegocio {

    private PoliticaDeCategoriaDeNegocio() {
    }

    /**
     * @param buscar      cómo se lee una categoría por su id
     * @param autorizadas los ids de las categorías cerradas autorizadas a este negocio
     * @throws CategoriaNoPermitida si no se puede elegir
     */
    public static void exigirElegible(UUID categoriaId, Function<UUID, Optional<Categoria>> buscar, Set<UUID> autorizadas) {
        Categoria categoria = buscar.apply(categoriaId).orElseThrow(CategoriaNoPermitida::new);
        exigirAbiertaOAutorizada(categoria, autorizadas);
        if (categoria.padreId() != null) {
            exigirAbiertaOAutorizada(buscar.apply(categoria.padreId()).orElseThrow(CategoriaNoPermitida::new), autorizadas);
        }
    }

    private static void exigirAbiertaOAutorizada(Categoria categoria, Set<UUID> autorizadas) {
        switch (categoria.estado()) {
            case PROHIBIDA -> throw new CategoriaNoPermitida();
            case CERRADA -> {
                if (!autorizadas.contains(categoria.id())) {
                    throw new CategoriaNoPermitida();
                }
            }
            case ABIERTA -> { }
        }
    }

    /** Solo una categoría {@code CERRADA} se autoriza: una abierta no lo necesita y una prohibida nunca (409). */
    public static void exigirAutorizable(Categoria categoria) {
        if (categoria.estado() != EstadoDeApertura.CERRADA) {
            throw new CategoriaNoAutorizable();
        }
    }
}
