package mx.rutaluvianos.catalogo.adapter.in.rest.seguridad;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.security.oauth2.jwt.Jwt;

import mx.rutaluvianos.catalogo.domain.estado.RolDeNegocio;
import mx.rutaluvianos.catalogo.domain.valor.Actor;
import mx.rutaluvianos.catalogo.domain.valor.AsignacionDeRol;

/**
 * Del token ya validado al {@link Actor} del dominio (docs/70 §0): lee {@code sub} y el claim
 * {@code rol}, cuyas entradas son {@code dueno:<negocioId>}, {@code encargado:<negocioId>} y
 * {@code empleado:<negocioId>}.
 *
 * <p><strong>Falla cerrada:</strong> toda entrada que no tenga exactamente esa forma (otro rol, código
 * en mayúsculas, sin negocio, negocio que no es un UUID) se descarta y no da ningún acceso. Los roles de
 * plataforma ({@code admin}, ...) tampoco dan acceso a un negocio.</p>
 */
public final class ActorDelToken {

    private static final String CLAIM_ROLES = "rol";

    private static final Pattern UUID_CANONICO = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    private ActorDelToken() {
    }

    /** El actor del token; si {@code sub} no es un UUID lanza {@link IllegalArgumentException} (el decodificador ya lo rechaza). */
    public static Actor de(Jwt token) {
        UUID usuario = uuidEstricto(token.getSubject())
                .orElseThrow(() -> new IllegalArgumentException("El token no trae un sub valido"));
        List<AsignacionDeRol> roles = new ArrayList<>();
        List<String> reclamos = token.getClaimAsStringList(CLAIM_ROLES);
        if (reclamos != null) {
            for (String reclamo : reclamos) {
                asignacionDe(reclamo).ifPresent(roles::add);
            }
        }
        return new Actor(usuario, roles);
    }

    /** {@code dueno:<uuid>} y compañía; vacío si no es un rol de negocio bien formado. */
    static Optional<AsignacionDeRol> asignacionDe(String reclamo) {
        if (reclamo == null) {
            return Optional.empty();
        }
        int separador = reclamo.indexOf(':');
        if (separador <= 0) {
            return Optional.empty();
        }
        Optional<RolDeNegocio> rol = RolDeNegocio.deCodigo(reclamo.substring(0, separador));
        Optional<UUID> negocio = uuidEstricto(reclamo.substring(separador + 1));
        if (rol.isEmpty() || negocio.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new AsignacionDeRol(rol.get(), negocio.get()));
    }

    /** Un UUID en su forma canónica de 36 caracteres; {@code UUID.fromString} acepta formas raras. */
    static Optional<UUID> uuidEstricto(String texto) {
        if (texto == null || !UUID_CANONICO.matcher(texto).matches()) {
            return Optional.empty();
        }
        return Optional.of(UUID.fromString(texto));
    }
}
