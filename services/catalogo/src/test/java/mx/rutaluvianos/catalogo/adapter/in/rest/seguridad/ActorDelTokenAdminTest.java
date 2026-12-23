package mx.rutaluvianos.catalogo.adapter.in.rest.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import mx.rutaluvianos.catalogo.domain.valor.Actor;

/** docs/86 K5 y K6 en el token: {@code admin} exacto dentro de la lista {@code rol} y {@code mfa} exacto dentro de la lista {@code amr}. */
class ActorDelTokenAdminTest {

    private static Jwt token(Consumer<Jwt.Builder> ajuste) {
        Jwt.Builder b = Jwt.withTokenValue("t").header("alg", "RS256").subject(UUID.randomUUID().toString())
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(600));
        ajuste.accept(b);
        return b.build();
    }

    private static Actor actor(Object rol, Object amr) {
        return ActorDelToken.de(token(b -> {
            if (rol != null) {
                b.claim("rol", rol);
            }
            if (amr != null) {
                b.claim("amr", amr);
            }
            b.claim("est", "ACTIVO");
        }));
    }

    @Test
    void un_token_con_admin_y_mfa_en_sus_listas_es_admin_con_segundo_paso() {
        Actor actor = actor(List.of("admin"), List.of("pwd", "mfa", "app"));
        assertThat(actor.esAdmin()).isTrue();
        assertThat(actor.conSegundoPaso()).isTrue();
    }

    @Test
    void admin_sin_amr_es_admin_pero_no_tiene_segundo_paso() {
        assertThat(actor(List.of("admin"), null).esAdmin()).isTrue();
        assertThat(actor(List.of("admin"), null).conSegundoPaso()).isFalse();
        assertThat(actor(List.of("admin"), List.of("pwd")).conSegundoPaso()).isFalse();
    }

    @Test
    void mfa_sin_ser_admin_no_hace_admin() {
        Actor actor = actor(List.of("dueno:%s".formatted(UUID.randomUUID())), List.of("pwd", "mfa"));
        assertThat(actor.esAdmin()).isFalse();
        assertThat(actor.conSegundoPaso()).isTrue();
    }

    @Test
    void solo_vale_el_valor_exacto_dentro_de_una_lista() {
        for (Object noAdmin : List.of(List.of("ADMIN"), List.of("Admin"), List.of("admin "), List.of(" admin"),
                List.of("administrador"), List.of("admin:%s".formatted(UUID.randomUUID())), List.of("operador"),
                List.of("soporte"), List.of("cobranza"), List.of(), "admin", "admin,dueno", Map.of("admin", true))) {
            assertThat(actor(noAdmin, null).esAdmin()).as("%s", noAdmin).isFalse();
        }
        for (Object sinMfa : List.of(List.of("MFA"), List.of("mfa "), List.of("otp"), List.of(), "mfa", "pwd,mfa",
                Map.of("mfa", true), List.of(1, 2), List.of(true))) {
            assertThat(actor(List.of("admin"), sinMfa).conSegundoPaso()).as("%s", sinMfa).isFalse();
        }
    }

    @Test
    void una_lista_mezclada_con_basura_conserva_solo_los_textos_validos() {
        assertThat(actor(List.of("admin", 5), List.of(7, "mfa")).esAdmin()).isTrue();
        assertThat(actor(List.of("admin", 5), List.of(7, "mfa")).conSegundoPaso()).isTrue();
    }

    @Test
    void ser_admin_no_da_acceso_a_ningun_negocio() {
        assertThat(actor(List.of("admin"), List.of("mfa")).roles()).isEmpty();
    }
}
