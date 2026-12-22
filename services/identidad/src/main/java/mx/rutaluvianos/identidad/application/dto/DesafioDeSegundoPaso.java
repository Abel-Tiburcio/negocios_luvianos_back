package mx.rutaluvianos.identidad.application.dto;

import java.util.Objects;
import java.util.Optional;

import mx.rutaluvianos.identidad.domain.estado.MetodoDeSegundoPaso;

/**
 * Lo que recibe quien puso la contraseña correcta de una cuenta que exige segundo paso (docs/83 S1).
 *
 * <p>No es una sesión: el {@code accesoIntermedio} solo sirve en las rutas del segundo paso. Lleva qué
 * falta hacer y, si ya tiene método activo, cuál es (para mostrar «código de tu app» o «código por
 * correo»).</p>
 */
public record DesafioDeSegundoPaso(TokenDeAcceso accesoIntermedio,
                                   PasoPendiente pendiente,
                                   Optional<MetodoDeSegundoPaso> metodo) {

    public DesafioDeSegundoPaso {
        Objects.requireNonNull(accesoIntermedio, "El acceso intermedio es obligatorio");
        Objects.requireNonNull(pendiente, "Lo pendiente es obligatorio");
        Objects.requireNonNull(metodo, "El método es obligatorio (puede venir vacío)");
    }
}
