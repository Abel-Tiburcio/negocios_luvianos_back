package mx.rutaluvianos.catalogo.application.dto;

import java.util.Objects;

import mx.rutaluvianos.catalogo.domain.estado.OrigenDeAuditoria;
import mx.rutaluvianos.catalogo.domain.valor.Actor;

/**
 * Quién llama y desde dónde, para autorizar y auditar. {@code ip} y {@code userAgent} pueden ser
 * {@code null}; el evento de auditoría valida su forma.
 */
public record ContextoDeLlamada(Actor actor, OrigenDeAuditoria origen, String ip, String userAgent) {

    public ContextoDeLlamada {
        Objects.requireNonNull(actor, "El actor es obligatorio");
        Objects.requireNonNull(origen, "El origen es obligatorio");
    }
}
