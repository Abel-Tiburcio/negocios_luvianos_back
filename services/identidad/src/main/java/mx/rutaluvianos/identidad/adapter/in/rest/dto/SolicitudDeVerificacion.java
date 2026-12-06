package mx.rutaluvianos.identidad.adapter.in.rest.dto;

import com.fasterxml.jackson.annotation.JsonAlias;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import mx.rutaluvianos.identidad.application.dto.Enmascarador;

/**
 * Cuerpo de {@code POST /v1/usuarios/correo/verificacion} y de
 * {@code POST /v1/usuarios/telefono/verificacion} (docs/59 §3.3 y §3.4).
 *
 * <p>Los dos endpoints documentan un campo distinto —{@code correo} en uno, {@code telefono} en el
 * otro— y por debajo es el mismo dato: el identificador de la cuenta. {@link JsonAlias} acepta
 * ambos nombres tal como están escritos en el contrato, sin duplicar el DTO ni dejar campos
 * obligatorios que no aplican.</p>
 *
 * <p>Valida el <strong>formato</strong> en el borde: que venga el identificador y que el código
 * tenga exactamente seis dígitos. Que el código exista, siga vigente y corresponda a esa cuenta lo
 * decide el dominio (docs/59 §1).</p>
 *
 * <p><strong>El código nunca se imprime.</strong> {@link #toString()} lo sustituye por
 * {@code oculto} y enmascara el identificador, igual que los demás DTO (docs/50 §14).</p>
 */
public record SolicitudDeVerificacion(

        @JsonAlias({"correo", "telefono"})
        @NotBlank(message = "Escribe tu correo o teléfono")
        @Size(max = 254, message = "El correo o teléfono es demasiado largo")
        String identificador,

        @NotBlank(message = "Escribe el código de 6 dígitos")
        @Pattern(regexp = "\\d{6}", message = "El código son 6 dígitos")
        String codigo) {

    /** Identificador enmascarado y código oculto: nada útil para quien lea un registro. */
    @Override
    public String toString() {
        return "SolicitudDeVerificacion[identificador="
                + Enmascarador.identificador(identificador)
                + ", codigo oculto]";
    }
}
