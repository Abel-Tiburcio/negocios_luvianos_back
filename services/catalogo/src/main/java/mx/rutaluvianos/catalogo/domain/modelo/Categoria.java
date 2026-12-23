package mx.rutaluvianos.catalogo.domain.modelo;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.error.AperturaNoPermitida;
import mx.rutaluvianos.catalogo.domain.error.CategoriaDemasiadoProfunda;
import mx.rutaluvianos.catalogo.domain.error.CategoriaProhibidaNoCambia;
import mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeApertura;
import mx.rutaluvianos.catalogo.domain.valor.NombreDeCatalogo;

/**
 * Una categoría del árbol (docs/05 §4 bis, docs/84 §3). Es global: no es de ningún negocio.
 *
 * <p>Reglas que vive aquí: máximo 2 niveles (una hija tiene un padre de nivel 1), una prohibida no cambia nunca ni
 * lleva hijas, una existente no pasa a prohibida, y un cambio con una {@code version} que ya no es la vigente se
 * rechaza (dos administradores a la vez). Es inmutable: {@link #cambiar} devuelve otra categoría.</p>
 *
 * @param padreId {@code null} si es de nivel 1
 * @param version la que se leyó; la sube el almacenamiento al guardar un cambio
 */
public record Categoria(UUID id, UUID padreId, NombreDeCatalogo nombre, EstadoDeApertura estado, long version,
        Instant creadoEn, Instant actualizadoEn) {

    public Categoria {
        Objects.requireNonNull(id, "El identificador es obligatorio");
        Objects.requireNonNull(nombre, "El nombre es obligatorio");
        Objects.requireNonNull(estado, "El estado de apertura es obligatorio");
        Objects.requireNonNull(creadoEn, "La fecha de creación es obligatoria");
        Objects.requireNonNull(actualizadoEn, "La fecha de cambio es obligatoria");
    }

    /**
     * Una categoría nueva bajo {@code padre} ({@code null} = de nivel 1).
     *
     * @throws CategoriaDemasiadoProfunda si el padre ya es hijo de otra
     * @throws CategoriaProhibidaNoCambia si el padre es prohibida
     * @throws AperturaNoPermitida        si se pide crearla PROHIBIDA: las prohibidas nuevas entran por migración
     */
    public static Categoria nueva(UUID id, Categoria padre, NombreDeCatalogo nombre, EstadoDeApertura estado,
            Instant ahora) {
        Objects.requireNonNull(estado, "El estado de apertura es obligatorio");
        if (estado == EstadoDeApertura.PROHIBIDA) {
            throw new AperturaNoPermitida();
        }
        if (padre != null) {
            if (padre.estado() == EstadoDeApertura.PROHIBIDA) {
                throw new CategoriaProhibidaNoCambia();
            }
            if (padre.padreId() != null) {
                throw new CategoriaDemasiadoProfunda();
            }
        }
        return new Categoria(id, padre == null ? null : padre.id(), nombre, estado, 0L, ahora, ahora);
    }

    /** {@code true} si es de nivel 1. */
    public boolean esRaiz() {
        return padreId == null;
    }

    /**
     * Cambia el nombre y/o el estado de apertura.
     *
     * @param versionEsperada la versión que la persona vio al cargar
     * @throws CategoriaProhibidaNoCambia si esta categoría es prohibida (sea cual sea el cambio)
     * @throws VersionDesactualizada      si {@code versionEsperada} ya no es la vigente
     * @throws AperturaNoPermitida        si se quiere pasar a prohibida
     */
    public Categoria cambiar(NombreDeCatalogo nuevoNombre, EstadoDeApertura nuevoEstado, long versionEsperada,
            Instant ahora) {
        if (estado == EstadoDeApertura.PROHIBIDA) {
            throw new CategoriaProhibidaNoCambia();
        }
        if (versionEsperada != version) {
            throw new VersionDesactualizada();
        }
        if (nuevoEstado == EstadoDeApertura.PROHIBIDA) {
            throw new AperturaNoPermitida();
        }
        return new Categoria(id, padreId, nuevoNombre, nuevoEstado, version, creadoEn, ahora);
    }
}
