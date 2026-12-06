package mx.rutaluvianos.identidad.adapter.in.rest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import mx.rutaluvianos.identidad.application.dto.Enmascarador;
import mx.rutaluvianos.identidad.domain.TipoCodigo;

/**
 * Cuerpo de {@code POST /v1/codigos} (docs/59 §3.2).
 *
 * <p>{@code identificador} es el correo o el teléfono tal como lo escribió la persona; el caso
 * de uso decide cuál es y si existe. {@code tipo} es el enum del dominio: un valor desconocido lo
 * rechaza Jackson como cuerpo ilegible (400) antes de llegar aquí.</p>
 *
 * <p>El identificador es un dato personal: en un log va enmascarado (docs/50 §14).</p>
 */
public record SolicitudDeCodigo(
        @NotBlank(message = "Escribe tu correo o teléfono")
        @Size(max = 254, message = "El identificador es demasiado largo")
        String identificador,

        @NotNull(message = "Indica qué código necesitas")
        TipoCodigo tipo) {

    @Override
    public String toString() {
        return "SolicitudDeCodigo[identificador="
                + Enmascarador.identificador(identificador)
                + ", tipo=" + tipo + "]";
    }
}
