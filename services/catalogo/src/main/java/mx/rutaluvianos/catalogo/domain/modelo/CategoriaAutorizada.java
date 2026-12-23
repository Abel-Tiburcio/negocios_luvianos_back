package mx.rutaluvianos.catalogo.domain.modelo;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.valor.MotivoDeDecision;

/**
 * Una categoría CERRADA que el admin activó para un negocio, con su evidencia (docs/84 §3; docs/87 N20). Inmutable y
 * sin forma de quitarse en este paso.
 */
public record CategoriaAutorizada(UUID id, UUID negocioId, UUID categoriaId, MotivoDeDecision evidencia,
        UUID autorizadoPor, Instant autorizadoEn) {

    public CategoriaAutorizada {
        Objects.requireNonNull(id, "La autorizacion necesita identificador");
        Objects.requireNonNull(negocioId, "La autorizacion necesita negocio");
        Objects.requireNonNull(categoriaId, "La autorizacion necesita categoria");
        Objects.requireNonNull(evidencia, "La autorizacion necesita evidencia");
        Objects.requireNonNull(autorizadoPor, "La autorizacion necesita quien la dio");
        Objects.requireNonNull(autorizadoEn, "La autorizacion necesita fecha");
    }
}
