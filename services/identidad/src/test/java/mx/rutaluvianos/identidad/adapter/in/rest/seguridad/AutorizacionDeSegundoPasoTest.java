package mx.rutaluvianos.identidad.adapter.in.rest.seguridad;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

/** S22: lo que cuenta como «pasó el segundo paso» es el valor {@code mfa} de {@code amr}, no cualquier amr. */
class AutorizacionDeSegundoPasoTest {

    private static Jwt token(Map<String, Object> extra) {
        Jwt.Builder construccion = Jwt.withTokenValue("t").header("alg", "RS256").subject("u")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60));
        extra.forEach(construccion::claim);
        return construccion.build();
    }

    private static boolean permite(boolean siempre, Jwt jwt) {
        MockHttpServletRequest peticion = new MockHttpServletRequest();
        var gestor = siempre ? AutorizacionDeSegundoPaso.exigirSiempre()
                : AutorizacionDeSegundoPaso.exigirSiTraeRolDePlataforma();
        return gestor.authorize(() -> new JwtAuthenticationToken(jwt, List.of()), new RequestAuthorizationContext(peticion))
                .isGranted();
    }

    @Test
    @DisplayName("M08: amr=[pwd] sin mfa NO pasa la ruta de administración; con mfa sí")
    void soloMfaCuenta() {
        assertFalse(permite(true, token(Map.of("amr", List.of("pwd")))));
        assertFalse(permite(true, token(Map.of("amr", List.of("pwd", "app")))));
        assertFalse(permite(true, token(Map.of("amr", List.of()))));
        assertFalse(permite(true, token(Map.of())));
        assertTrue(permite(true, token(Map.of("amr", List.of("pwd", "mfa", "app")))));
    }

    @Test
    @DisplayName("Con rol de plataforma en el token se exige mfa; sin ese rol no")
    void reglaGlobal() {
        assertFalse(permite(false, token(Map.of("rol", List.of("admin")))));
        assertFalse(permite(false, token(Map.of("rol", List.of("soporte"), "amr", List.of("pwd")))));
        assertTrue(permite(false, token(Map.of("rol", List.of("admin"), "amr", List.of("pwd", "mfa", "correo")))));
        assertTrue(permite(false, token(Map.of("rol", List.of("dueno:11111111-1111-1111-1111-111111111111")))));
        assertTrue(permite(false, token(Map.of("rol", List.of()))));
        assertEquals(true, AutorizacionDeSegundoPaso.traeRolDePlataforma(token(Map.of("rol", List.of("cobranza")))));
    }
}
