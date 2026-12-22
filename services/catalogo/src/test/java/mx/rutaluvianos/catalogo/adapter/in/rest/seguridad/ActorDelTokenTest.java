package mx.rutaluvianos.catalogo.adapter.in.rest.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import mx.rutaluvianos.catalogo.domain.estado.RolDeNegocio;
import mx.rutaluvianos.catalogo.domain.valor.Actor;

/** Cómo se leen los roles `dueno:<id>`, `encargado:<id>` y `empleado:<id>` del token (docs/70 §0). */
class ActorDelTokenTest {

    private static Jwt token(UUID usuario, Object roles) {
        return Jwt.withTokenValue("t").header("alg", "RS256").subject(usuario.toString()).claim("rol", roles)
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
    }

    @Test
    void lee_los_tres_roles_de_negocio() {
        UUID u = UUID.randomUUID();
        UUID n1 = UUID.randomUUID();
        UUID n2 = UUID.randomUUID();
        UUID n3 = UUID.randomUUID();
        Actor actor = ActorDelToken.de(token(u, List.of("dueno:%s".formatted(n1), "encargado:%s".formatted(n2), "empleado:%s".formatted(n3))));
        assertThat(actor.usuarioId()).isEqualTo(u);
        assertThat(actor.roles()).extracting("rol").containsExactly(RolDeNegocio.DUENO, RolDeNegocio.ENCARGADO, RolDeNegocio.EMPLEADO);
        assertThat(actor.roles()).extracting("negocioId").containsExactly(n1, n2, n3);
    }

    @Test
    void ignora_roles_de_plataforma_y_entradas_mal_formadas() {
        UUID n = UUID.randomUUID();
        Actor actor = ActorDelToken.de(token(UUID.randomUUID(), List.of("admin", "operador", "dueno", "dueno:", ":%s".formatted(n),
                "dueno:no-uuid", "dueno:%s".formatted("1-1-1-1-1"), "Dueno:%s".formatted(n), "dueno:%sx".formatted(n),
                " dueno:%s".formatted(n), "propietario:%s".formatted(n), "dueno:%s:%s".formatted(n, n))));
        assertThat(actor.roles()).isEmpty();
    }

    @Test
    void sin_roles_o_con_claim_vacio_el_actor_no_tiene_ninguno() {
        assertThat(ActorDelToken.de(token(UUID.randomUUID(), List.of())).roles()).isEmpty();
    }

    @Test
    void un_uuid_en_mayusculas_es_el_mismo_negocio() {
        UUID n = UUID.randomUUID();
        Actor actor = ActorDelToken.de(token(UUID.randomUUID(), List.of("dueno:%s".formatted(n.toString().toUpperCase()))));
        assertThat(actor.roles()).hasSize(1);
        assertThat(actor.roles().getFirst().negocioId()).isEqualTo(n);
    }
}
