package mx.rutaluvianos.identidad.application.dobles;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import mx.rutaluvianos.identidad.application.dto.DesafioDeSegundoPaso;
import mx.rutaluvianos.identidad.application.port.entrada.PrepararDesafioDeSegundoPaso;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;

/** Doble para las pruebas que no tratan del segundo paso: nadie lo exige, el inicio sigue como siempre. */
public final class SinSegundoPaso implements PrepararDesafioDeSegundoPaso {

    @Override
    public Optional<DesafioDeSegundoPaso> preparar(Usuario usuario, List<AsignacionDeRol> roles,
            boolean recordarme, String dispositivo, String ip, Instant ahora) {
        return Optional.empty();
    }
}
