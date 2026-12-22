package mx.rutaluvianos.catalogo.domain.modelo;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.error.CategoriaProhibidaNoCambia;
import mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeApertura;
import mx.rutaluvianos.catalogo.domain.estado.NivelDeAtributo;
import mx.rutaluvianos.catalogo.domain.valor.NombreDeCatalogo;

/**
 * Un atributo que pide una categoría (docs/84 §3, docs/86 K10): lleva su {@code nivel} (producto o artículo), si es
 * {@code obligatorio} para publicar y si sale como filtro. El nombre es único por categoría. Las hijas heredan los
 * atributos de su padre (eso se calcula al leer). El {@code nivel} no cambia una vez creado.
 */
public record AtributoDeCategoria(UUID id, UUID categoriaId, NombreDeCatalogo nombre, NivelDeAtributo nivel,
        boolean obligatorio, boolean visibleEnFiltro, long version, Instant creadoEn, Instant actualizadoEn) {

    public AtributoDeCategoria {
        Objects.requireNonNull(id, "El identificador es obligatorio");
        Objects.requireNonNull(categoriaId, "La categoría es obligatoria");
        Objects.requireNonNull(nombre, "El nombre es obligatorio");
        Objects.requireNonNull(nivel, "El nivel es obligatorio");
        Objects.requireNonNull(creadoEn, "La fecha de creación es obligatoria");
        Objects.requireNonNull(actualizadoEn, "La fecha de cambio es obligatoria");
    }

    /** Un atributo nuevo en {@code categoria}; una prohibida no lleva atributos. */
    public static AtributoDeCategoria nuevo(UUID id, Categoria categoria, NombreDeCatalogo nombre,
            NivelDeAtributo nivel, boolean obligatorio, boolean visibleEnFiltro, Instant ahora) {
        if (categoria.estado() == EstadoDeApertura.PROHIBIDA) {
            throw new CategoriaProhibidaNoCambia();
        }
        return new AtributoDeCategoria(id, categoria.id(), nombre, nivel, obligatorio, visibleEnFiltro, 0L, ahora, ahora);
    }

    /**
     * Cambia nombre, obligatoriedad y filtro (no el nivel).
     *
     * @throws VersionDesactualizada si {@code versionEsperada} ya no es la vigente
     */
    public AtributoDeCategoria cambiar(Categoria categoria, NombreDeCatalogo nuevoNombre, boolean nuevoObligatorio,
            boolean nuevoVisibleEnFiltro, long versionEsperada, Instant ahora) {
        if (categoria.estado() == EstadoDeApertura.PROHIBIDA) {
            throw new CategoriaProhibidaNoCambia();
        }
        if (versionEsperada != version) {
            throw new VersionDesactualizada();
        }
        return new AtributoDeCategoria(id, categoriaId, nuevoNombre, nivel, nuevoObligatorio, nuevoVisibleEnFiltro,
                version, creadoEn, ahora);
    }
}
