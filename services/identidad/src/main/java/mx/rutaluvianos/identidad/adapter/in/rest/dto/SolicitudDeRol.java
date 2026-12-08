package mx.rutaluvianos.identidad.adapter.in.rest.dto;

import java.util.UUID;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import mx.rutaluvianos.identidad.application.soporte.Enmascarador;

/**
 * Cuerpo de {@code POST /v1/roles} (docs/69 §7): a quién, qué rol y en qué negocio.
 *
 * <p>Valida solo el <strong>formato</strong>: que venga el correo, que tenga forma de correo y que el
 * rol no sea un texto enorme. Que el rol exista en el catálogo, que el ámbito cuadre y que quien pide
 * tenga permiso lo deciden el dominio y el caso de uso (docs/59 §1).</p>
 *
 * <p>{@code negocioId} es opcional: va para los roles de negocio ({@code dueno}, {@code encargado},
 * {@code empleado}) y se omite para los de plataforma. Mandarlo donde no toca no se corrige aquí: es
 * {@code AmbitoInvalido} (400), porque el borde no decide reglas de negocio.</p>
 *
 * <p>Si este DTO acaba en un log, el correo se enmascara (docs/50 §14).</p>
 */
public record SolicitudDeRol(
        @NotBlank(message = "Escribe el correo de la persona")
        @Email(message = "El correo no tiene un formato válido")
        @Size(max = 254, message = "El correo es demasiado largo")
        String correo,

        @NotBlank(message = "Escribe el rol")
        @Size(max = 30, message = "El rol no es válido")
        String rol,

        UUID negocioId) {

    /** Correo enmascarado y nada más: el resto no es un dato personal. */
    @Override
    public String toString() {
        return "SolicitudDeRol[correo=%s, rol=%s, negocioId=%s]"
                .formatted(Enmascarador.correo(correo), rol, negocioId);
    }
}
