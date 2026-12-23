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
 *
 * <p>Además marca si el token es de {@code admin} y si trae la marca del segundo paso ({@code amr} con {@code mfa}).
 * Las dos marcas son estrictas: solo valen dentro de una lista y con el valor exacto.</p>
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
        return new Actor(usuario, roles, esAdmin(token), conSegundoPaso(token), cuentaActiva(token));
    }

    /** Claim con los métodos de autenticación; el segundo paso lo marca con {@code mfa} (docs/59, docs/83 S21). */
    static final String CLAIM_AMR = "amr";

    static final String ROL_ADMIN = "admin";

    static final String MARCA_DE_SEGUNDO_PASO = "mfa";

    /**
     * {@code true} si el claim {@code rol} es una lista que trae exactamente {@code admin}. Estricto: si el claim no
     * es una lista (por ejemplo un texto con comas) no hay admin; solo cuenta el valor exacto, en minúsculas.
     */
    static boolean esAdmin(Jwt token) {
        return listaDe(token, CLAIM_ROLES).contains(ROL_ADMIN);
    }

    static final String CLAIM_ESTADO = "est";

    static final String ESTADO_ACTIVO = "ACTIVO";

    static final String CLAIM_SESION = "sid";

    /**
     * {@code true} si el acceso es de una sesión activa: {@code est} es exactamente el texto {@code ACTIVO} y
     * {@code sid} es un texto que es un UUID canónico (mismo criterio que `identidad`).
     */
    static boolean esDeSesionActiva(Jwt token) {
        return token.getClaim(CLAIM_ESTADO) instanceof String estado && ESTADO_ACTIVO.equals(estado)
                && token.getClaim(CLAIM_SESION) instanceof String sesion && uuidEstricto(sesion).isPresent();
    }

    /**
     * {@code true} si {@code est} es exactamente {@code ACTIVO}: en `identidad` una cuenta solo pasa de PENDIENTE a ACTIVO con
     * el correo y el teléfono verificados. Cualquier otro valor (PENDIENTE, SUSPENDIDO...) o un {@code est} que no es texto, no.
     */
    static boolean cuentaActiva(Jwt token) {
        return token.getClaim(CLAIM_ESTADO) instanceof String estado && ESTADO_ACTIVO.equals(estado);
    }

    /** {@code true} si el claim {@code amr} es una lista que trae exactamente {@code mfa}. */
    static boolean conSegundoPaso(Jwt token) {
        return listaDe(token, CLAIM_AMR).contains(MARCA_DE_SEGUNDO_PASO);
    }

    private static List<String> listaDe(Jwt token, String claim) {
        if (!(token.getClaim(claim) instanceof java.util.Collection<?> valores)) {
            return List.of();
        }
        List<String> textos = new ArrayList<>();
        for (Object valor : valores) {
            if (valor instanceof String texto) {
                textos.add(texto);
            }
        }
        return textos;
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
