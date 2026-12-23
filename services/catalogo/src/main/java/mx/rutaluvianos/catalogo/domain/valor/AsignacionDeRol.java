package mx.rutaluvianos.catalogo.domain.valor;

import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.estado.RolDeNegocio;

/** Un rol de negocio concreto: «es {@code rol} del negocio {@code negocioId}». */
public record AsignacionDeRol(RolDeNegocio rol, UUID negocioId) {

    public AsignacionDeRol {
        Objects.requireNonNull(rol, "El rol es obligatorio");
        Objects.requireNonNull(negocioId, "El negocio es obligatorio");
    }

    /** El texto que viajó en el token ({@code dueno:<negocioId>}); sirve para la auditoría. */
    public String comoTexto() {
        return "%s:%s".formatted(rol.codigo(), negocioId);
    }
}
