package mx.rutaluvianos.catalogo.adapter.in.rest.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

/** docs/87 N2: la cuenta verificada es {@code est} exactamente el texto {@code ACTIVO}; cualquier otra cosa, no. */
class ActorDelTokenCuentaActivaTest {

    private static boolean cuentaActiva(Consumer<Jwt.Builder> ajuste) {
        Jwt.Builder b = Jwt.withTokenValue("t").header("alg", "RS256").subject(UUID.randomUUID().toString())
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(600));
        ajuste.accept(b);
        return ActorDelToken.de(b.build()).cuentaActiva();
    }

    @Test
    void solo_est_activo_exacto_es_cuenta_activa() {
        assertThat(cuentaActiva(b -> b.claim("est", "ACTIVO"))).isTrue();
    }

    @Test
    void sin_est_o_con_otro_valor_o_con_otro_tipo_no_es_cuenta_activa() {
        assertThat(cuentaActiva(b -> { })).isFalse();
        assertThat(cuentaActiva(b -> b.claim("est", "PENDIENTE"))).isFalse();
        assertThat(cuentaActiva(b -> b.claim("est", "SUSPENDIDO"))).isFalse();
        assertThat(cuentaActiva(b -> b.claim("est", "activo"))).isFalse();
        assertThat(cuentaActiva(b -> b.claim("est", " ACTIVO"))).isFalse();
        assertThat(cuentaActiva(b -> b.claim("est", List.of("ACTIVO")))).isFalse();
        assertThat(cuentaActiva(b -> b.claim("est", true))).isFalse();
        assertThat(cuentaActiva(b -> b.claim("est", 1))).isFalse();
    }
}
