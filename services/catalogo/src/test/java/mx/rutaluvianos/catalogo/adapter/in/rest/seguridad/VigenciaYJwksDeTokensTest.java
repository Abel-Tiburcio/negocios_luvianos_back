package mx.rutaluvianos.catalogo.adapter.in.rest.seguridad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;

import mx.rutaluvianos.catalogo.soporte.RelojFijo;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba.Par;

/**
 * H-03, H-07 y H-12: la vigencia con reloj controlado (sin dormir ni depender de la hora real), la tolerancia de reloj,
 * el JWKS que se pasa de tamaño o repite un {@code kid}, y las URL del JWKS que no se aceptan en producción.
 */
class VigenciaYJwksDeTokensTest {

    private static final Instant T = Instant.parse("2026-12-22T10:00:00Z");
    private static final Duration TOLERANCIA = Duration.ofSeconds(30);
    private static final Duration SIN_ESPERA = Duration.ofMillis(20);

    private static ServidorDeJwks identidad;
    private static Par conocido;

    private final RelojFijo reloj = new RelojFijo(T);

    @BeforeAll
    static void levantar() {
        identidad = new ServidorDeJwks();
        conocido = TokensDePrueba.nuevoPar();
    }

    @AfterAll
    static void apagar() {
        identidad.close();
    }

    @BeforeEach
    void restablecer() {
        identidad.levantar();
        identidad.publicar(conocido);
    }

    private JwtDecoder decodificador(Duration tolerancia) {
        JWKSource<SecurityContext> fuente = new ConfiguracionDeValidacionDeTokens().fuenteDeClavesDeIdentidad(
                identidad.url(), Duration.ofMinutes(5), SIN_ESPERA, Duration.ofSeconds(2), Duration.ofSeconds(2), "desarrollo");
        return ConfiguracionDeValidacionDeTokens.decodificador(fuente, TokensDePrueba.EMISOR, "", tolerancia,
                reloj.comoClock(), Duration.ofMinutes(1));
    }

    /** Un acceso con {@code iat = exp - 900} (15 minutos de vida, como los de identidad) y ese {@code exp}. */
    private String conExpiracion(Instant exp) {
        return TokensDePrueba.firmar(conocido, TokensDePrueba.claimsDeAcceso(UUID.randomUUID(), List.of("dueno:%s".formatted(UUID.randomUUID())))
                .issueTime(Date.from(exp.minusSeconds(900))).expirationTime(Date.from(exp)).build());
    }

    private String conNbf(Instant nbf) {
        return TokensDePrueba.firmar(conocido, TokensDePrueba.claimsDeAcceso(UUID.randomUUID(), List.of())
                .issueTime(Date.from(T.minusSeconds(60))).notBeforeTime(Date.from(nbf)).expirationTime(Date.from(T.plusSeconds(900))).build());
    }

    // ------------------------------------------------------------------ H-03: vigencia -------------------------------

    @Test
    void expirado_hace_31_segundos_se_rechaza_y_hace_25_se_acepta_por_la_tolerancia_de_30() {
        JwtDecoder decodificador = decodificador(TOLERANCIA);
        assertThatThrownBy(() -> decodificador.decode(conExpiracion(T.minusSeconds(31)))).isInstanceOf(JwtException.class);
        assertThatCode(() -> decodificador.decode(conExpiracion(T.minusSeconds(25)))).doesNotThrowAnyException();
    }

    @Test
    void un_token_vencido_hace_minutos_u_horas_se_rechaza_con_la_tolerancia_por_defecto() {
        JwtDecoder decodificador = decodificador(TOLERANCIA);
        for (long segundos : new long[] {60, 300, 3000, 3600, 86400}) {
            assertThatThrownBy(() -> decodificador.decode(conExpiracion(T.minusSeconds(segundos))))
                    .as("vencido hace %d s", segundos).isInstanceOf(JwtException.class);
        }
        assertThatCode(() -> decodificador.decode(conExpiracion(T.plusSeconds(1)))).doesNotThrowAnyException();
    }

    @Test
    void la_tolerancia_configurada_es_la_que_se_aplica_y_no_otra() {
        JwtDecoder estricta = decodificador(Duration.ofSeconds(5));
        assertThatThrownBy(() -> estricta.decode(conExpiracion(T.minusSeconds(25)))).isInstanceOf(JwtException.class);
        assertThatCode(() -> estricta.decode(conExpiracion(T.minusSeconds(3)))).doesNotThrowAnyException();
    }

    @Test
    void un_token_que_empieza_a_valer_en_el_futuro_se_rechaza_pasada_la_tolerancia() {
        JwtDecoder decodificador = decodificador(TOLERANCIA);
        assertThatThrownBy(() -> decodificador.decode(conNbf(T.plusSeconds(31)))).isInstanceOf(JwtException.class);
        assertThatCode(() -> decodificador.decode(conNbf(T.plusSeconds(25)))).doesNotThrowAnyException();
    }

    @Test
    void la_vigencia_se_mide_con_el_reloj_del_decodificador_y_avanzarlo_vence_el_token() {
        JwtDecoder decodificador = decodificador(TOLERANCIA);
        String token = conExpiracion(T.plusSeconds(100));
        assertThatCode(() -> decodificador.decode(token)).doesNotThrowAnyException();
        reloj.avanzar(Duration.ofSeconds(125));
        assertThatCode(() -> decodificador.decode(token)).as("exp + 25 s de tolerancia: aun entra").doesNotThrowAnyException();
        reloj.avanzar(Duration.ofSeconds(10));
        assertThatThrownBy(() -> decodificador.decode(token)).isInstanceOf(JwtException.class);
    }

    // ------------------------------------------------------------------ H-12: JWKS -----------------------------------

    @Test
    void un_jwks_que_pasa_de_64_kb_no_se_acepta_y_nadie_entra_con_el() {
        String jwksValido = new JWKSet(conocido.publica()).toString();
        String relleno = "a".repeat(100 * 1024);
        identidad.publicarCrudo("%s,\"relleno\":\"%s\"}".formatted(jwksValido.substring(0, jwksValido.length() - 1), relleno));
        JwtDecoder decodificador = decodificador(TOLERANCIA);
        assertThatThrownBy(() -> decodificador.decode(TokensDePrueba.acceso(conocido, "dueno:%s".formatted(UUID.randomUUID()))))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void un_jwks_normal_de_pocos_cientos_de_bytes_si_se_acepta() {
        assertThatCode(() -> decodificador(TOLERANCIA).decode(TokensDePrueba.acceso(conocido))).doesNotThrowAnyException();
    }

    @Test
    void un_kid_repetido_en_el_jwks_es_ambiguo_y_se_rechazan_los_tokens_de_las_dos_claves() {
        Par gemela = new Par(conocido.kid(), TokensDePrueba.nuevoPar().claves());
        identidad.publicar(conocido, gemela);
        JwtDecoder decodificador = decodificador(TOLERANCIA);
        assertThatThrownBy(() -> decodificador.decode(TokensDePrueba.acceso(conocido))).isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> decodificador.decode(TokensDePrueba.acceso(gemela))).isInstanceOf(JwtException.class);
        identidad.publicar(conocido);
    }

    @Test
    void un_kid_repetido_entre_claves_de_distinto_tipo_tambien_es_ambiguo() {
        String jwks = """
                {"keys":[%s,{"kty":"oct","kid":"%s","k":"c2VjcmV0by1zZWNyZXRvLXNlY3JldG8tMTIzNDU2"}]}"""
                .formatted(conocido.publica().toJSONString(), conocido.kid());
        identidad.publicarCrudo(jwks);
        assertThatThrownBy(() -> decodificador(TOLERANCIA).decode(TokensDePrueba.acceso(conocido))).isInstanceOf(JwtException.class);
    }

    // ------------------------------------------------------------------ H-07: https en produccion --------------------

    private static void fuente(String url, String entorno) {
        new ConfiguracionDeValidacionDeTokens().fuenteDeClavesDeIdentidad(url, Duration.ofMinutes(5), SIN_ESPERA,
                Duration.ofSeconds(2), Duration.ofSeconds(2), entorno);
    }

    @Test
    void en_produccion_el_jwks_exige_https_salvo_en_el_propio_equipo() {
        for (String mala : new String[] {"http://identidad.rutaluvianos.com/.well-known/jwks.json", "http://10.0.0.5:8070/jwks",
                "http://127.0.0.1.evil.com/jwks", "http://localhost.evil.com/jwks", "http://evil.com/localhost", "http://localhost@evil.com/jwks",
                "http://127.0.0.1@evil.com/jwks", "http://0.0.0.0:8070/jwks", "http://[::2]:8070/jwks", "http://128.0.0.1/jwks",
                "ftp://localhost/jwks", "file:///etc/jwks.json"}) {
            assertThatThrownBy(() -> fuente(mala, "produccion")).as(mala).isInstanceOf(IllegalStateException.class);
        }
        for (String buena : new String[] {"https://identidad.rutaluvianos.com/.well-known/jwks.json", "HTTPS://identidad.rutaluvianos.com/jwks",
                "http://localhost:8070/.well-known/jwks.json", "http://127.0.0.1:8070/jwks", "http://127.1.2.3/jwks", "http://[::1]:8070/jwks"}) {
            assertThatCode(() -> fuente(buena, "produccion")).as(buena).doesNotThrowAnyException();
        }
    }

    @Test
    void fuera_de_produccion_http_es_aceptable_pero_el_entorno_debe_ser_uno_conocido() {
        assertThatCode(() -> fuente("http://identidad.interna:8070/jwks", "desarrollo")).doesNotThrowAnyException();
        assertThatCode(() -> fuente("http://identidad.interna:8070/jwks", "qa")).doesNotThrowAnyException();
        for (String raro : new String[] {"Produccion", "PRODUCCION", "prod", "production", "", " produccion", "produccion ", "dev"}) {
            assertThatThrownBy(() -> fuente("http://identidad.interna:8070/jwks", raro)).as("[%s]", raro).isInstanceOf(IllegalStateException.class);
        }
    }

    @Test
    void la_url_de_ejemplo_del_repositorio_es_valida_como_uri() {
        assertThat(URI.create("http://localhost:8070/.well-known/jwks.json").getHost()).isEqualTo("localhost");
    }
}
