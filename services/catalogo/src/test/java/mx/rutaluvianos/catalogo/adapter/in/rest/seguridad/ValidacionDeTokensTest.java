package mx.rutaluvianos.catalogo.adapter.in.rest.seguridad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.JWTClaimsSet;

import mx.rutaluvianos.catalogo.soporte.RelojFijo;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba.Par;

/**
 * Validación de los accesos de `identidad` por su JWKS (docs/70, decisión 241), con un servidor HTTP real que hace de
 * `identidad`. Cada caso de abuso debe rechazarse con {@link JwtException} (el 401 sale de ahí); si se afloja una
 * regla del decodificador, la prueba correspondiente deja pasar el token y falla.
 */
class ValidacionDeTokensTest {

    private static final Duration SIN_ESPERA = Duration.ofMillis(20);

    private static ServidorDeJwks identidad;
    private static Par conocido;

    private JwtDecoder decodificador;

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
        decodificador = decodificador(Duration.ofMinutes(5), SIN_ESPERA, "");
    }

    private JwtDecoder decodificador(Duration ttl, Duration espera, String audiencia) {
        return decodificador(identidad.url(), ttl, espera, audiencia);
    }

    /** Reloj de la prueba: avanza solo cuando la prueba lo manda (nada de dormir esperando a que venza un caché). */
    private final RelojFijo reloj = new RelojFijo(Instant.now());

    private JwtDecoder decodificador(String url, Duration ttl, Duration espera, String audiencia) {
        JWKSource<SecurityContext> fuente;
        try {
            fuente = ConfiguracionDeValidacionDeTokens.fuente(java.net.URI.create(url).toURL(), ttl, espera,
                    Duration.ofSeconds(2), Duration.ofSeconds(2), reloj.comoClock());
        } catch (java.net.MalformedURLException e) {
            throw new IllegalStateException(e);
        }
        return ConfiguracionDeValidacionDeTokens.decodificador(fuente, TokensDePrueba.EMISOR, audiencia,
                Duration.ofSeconds(30), reloj.comoClock(), Duration.ofMinutes(1));
    }

    private void rechaza(String token) {
        assertThatThrownBy(() -> decodificador.decode(token)).isInstanceOf(JwtException.class);
    }

    private static String dueno() {
        return "dueno:%s".formatted(UUID.randomUUID());
    }

    private static JWTClaimsSet.Builder claims(String... roles) {
        return TokensDePrueba.claimsDeAcceso(UUID.randomUUID(), List.of(roles));
    }

    @Test
    void un_acceso_bueno_de_identidad_se_acepta_y_trae_sus_roles() {
        String rol = dueno();
        Jwt jwt = decodificador.decode(TokensDePrueba.acceso(conocido, rol, "admin"));
        assertThat(jwt.getClaimAsStringList("rol")).containsExactly(rol, "admin");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo(TokensDePrueba.EMISOR);
    }

    @Test
    void un_acceso_sin_roles_es_valido_pero_no_trae_ninguno() {
        Jwt jwt = decodificador.decode(TokensDePrueba.acceso(conocido));
        assertThat(jwt.getClaimAsStringList("rol")).isEmpty();
    }

    @Test
    void firma_de_otra_clave_con_el_kid_conocido_se_rechaza() {
        Par atacante = TokensDePrueba.nuevoPar();
        rechaza(TokensDePrueba.firmarConKid(atacante, conocido.kid(), claims(dueno()).build()));
    }

    @Test
    void un_token_con_el_contenido_cambiado_se_rechaza() {
        String bueno = TokensDePrueba.acceso(conocido, "empleado:%s".formatted(UUID.randomUUID()));
        String[] partes = bueno.split("\\.");
        String otroContenido = TokensDePrueba.acceso(conocido, dueno()).split("\\.")[1];
        rechaza("%s.%s.%s".formatted(partes[0], otroContenido, partes[2]));
    }

    @Test
    void hs256_firmado_con_la_clave_publica_como_secreto_se_rechaza() {
        byte[] publica = conocido.claves().getPublic().getEncoded();
        rechaza(TokensDePrueba.hs256(publica, conocido.kid(), claims(dueno()).build()));
    }

    @Test
    void hs256_con_cualquier_secreto_se_rechaza() {
        rechaza(TokensDePrueba.hs256("un-secreto-de-mas-de-32-bytes-cualquiera".getBytes(), conocido.kid(),
                claims(dueno()).build()));
    }

    @Test
    void algoritmo_none_se_rechaza() {
        rechaza(TokensDePrueba.sinFirma(conocido.kid(), claims(dueno()).build()));
    }

    @Test
    void kid_desconocido_se_rechaza() {
        Par desconocido = TokensDePrueba.nuevoPar();
        rechaza(TokensDePrueba.acceso(desconocido, dueno()));
    }

    @Test
    void sin_kid_se_rechaza_aunque_la_firma_sea_buena() {
        rechaza(TokensDePrueba.firmarConKid(conocido, null, claims(dueno()).build()));
    }

    @Test
    void un_kid_que_no_es_el_de_la_clave_se_rechaza_aunque_la_firma_sea_buena() {
        rechaza(TokensDePrueba.firmarConKid(conocido, "kid-que-el-jwks-no-conoce", claims(dueno()).build()));
        rechaza(TokensDePrueba.firmarConKid(conocido, "", claims(dueno()).build()));
    }

    @Test
    void un_token_expirado_se_rechaza() {
        rechaza(TokensDePrueba.firmar(conocido, c -> c.expirationTime(new Date(System.currentTimeMillis() - 3_600_000)),
                UUID.randomUUID(), dueno()));
    }

    @Test
    void un_token_que_aun_no_es_valido_se_rechaza() {
        rechaza(TokensDePrueba.firmar(conocido, c -> c.notBeforeTime(new Date(System.currentTimeMillis() + 3_600_000)),
                UUID.randomUUID(), dueno()));
    }

    @Test
    void emisor_distinto_o_ausente_se_rechaza() {
        rechaza(TokensDePrueba.firmar(conocido, c -> c.issuer("otro-emisor"), UUID.randomUUID()));
        rechaza(TokensDePrueba.firmar(conocido, c -> c.issuer(null), UUID.randomUUID()));
    }

    @Test
    void sin_expiracion_se_rechaza() {
        rechaza(TokensDePrueba.firmar(conocido, c -> c.expirationTime(null), UUID.randomUUID(), dueno()));
    }

    @Test
    void sin_el_claim_de_roles_o_con_roles_que_no_son_texto_se_rechaza() {
        rechaza(TokensDePrueba.firmar(conocido, TokensDePrueba.claimsDeAcceso(UUID.randomUUID(), List.of()).claim("rol", null).build()));
        rechaza(TokensDePrueba.firmar(conocido, TokensDePrueba.claimsDeAcceso(UUID.randomUUID(), List.of()).claim("rol", "dueno:x").build()));
        rechaza(TokensDePrueba.firmar(conocido, TokensDePrueba.claimsDeAcceso(UUID.randomUUID(), List.of()).claim("rol", List.of(1, 2)).build()));
    }

    @Test
    void el_acceso_intermedio_con_prp_no_es_un_acceso() {
        rechaza(TokensDePrueba.firmar(conocido, c -> c.claim("prp", "segundo-paso"), UUID.randomUUID()));
    }

    @Test
    void un_sub_que_no_es_uuid_se_rechaza() {
        rechaza(TokensDePrueba.firmar(conocido, c -> c.subject("no-es-uuid"), UUID.randomUUID()));
        rechaza(TokensDePrueba.firmar(conocido, c -> c.subject(null), UUID.randomUUID()));
    }

    @Test
    void con_audiencia_configurada_se_exige_y_sin_ella_no() {
        JwtDecoder exigente = decodificador(Duration.ofMinutes(5), SIN_ESPERA, "catalogo");
        String sinAud = TokensDePrueba.acceso(conocido, dueno());
        assertThatThrownBy(() -> exigente.decode(sinAud)).isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> exigente.decode(TokensDePrueba.firmar(conocido, c -> c.audience("otro-servicio"), UUID.randomUUID())))
                .isInstanceOf(JwtException.class);
        assertThat(exigente.decode(TokensDePrueba.firmar(conocido, c -> c.audience("catalogo"), UUID.randomUUID()))).isNotNull();
        // Sin audiencia configurada, la que traiga el token no importa (identidad aún no emite `aud`).
        assertThat(decodificador.decode(sinAud)).isNotNull();
    }

    @Test
    void jwks_caido_antes_de_conocer_las_claves_no_abre_acceso() {
        identidad.caer();
        rechaza(TokensDePrueba.acceso(conocido, dueno()));
        // Cuando identidad vuelve, el servicio se recupera solo.
        identidad.levantar();
        reloj.avanzar(SIN_ESPERA.plusMillis(1));
        assertThat(decodificador.decode(TokensDePrueba.acceso(conocido, dueno()))).isNotNull();
    }

    @Test
    void jwks_caido_despues_de_vencer_el_cache_no_deja_pasar_ni_a_un_token_bueno() {
        JwtDecoder corto = decodificador(Duration.ofMinutes(5), SIN_ESPERA, "");
        String token = TokensDePrueba.acceso(conocido, dueno());
        assertThat(corto.decode(token)).isNotNull();
        identidad.caer();
        reloj.avanzar(Duration.ofMinutes(4));
        assertThat(corto.decode(token)).as("con el cache vigente no hace falta el JWKS").isNotNull();
        reloj.avanzar(Duration.ofMinutes(2));
        assertThatThrownBy(() -> corto.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void un_puerto_cerrado_tampoco_abre_acceso() {
        JwtDecoder sinServidor = decodificador("http://127.0.0.1:1/.well-known/jwks.json", Duration.ofMinutes(5), SIN_ESPERA, "");
        assertThatThrownBy(() -> sinServidor.decode(TokensDePrueba.acceso(conocido, dueno())))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void un_jwks_con_basura_o_vacio_no_abre_acceso() {
        identidad.publicarCrudo("esto no es json");
        JwtDecoder basura = decodificador(Duration.ofMinutes(5), SIN_ESPERA, "");
        assertThatThrownBy(() -> basura.decode(TokensDePrueba.acceso(conocido, dueno())))
                .isInstanceOf(JwtException.class);
        identidad.publicarCrudo("{\"keys\":[]}");
        JwtDecoder vacio = decodificador(Duration.ofMinutes(5), SIN_ESPERA, "");
        assertThatThrownBy(() -> vacio.decode(TokensDePrueba.acceso(conocido, dueno())))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void rotacion_por_kid_una_clave_nueva_se_aprende_y_la_retirada_deja_de_servir() {
        JwtDecoder rotando = decodificador(Duration.ofMinutes(5), SIN_ESPERA, "");
        Par nueva = TokensDePrueba.nuevoPar();
        String conLaVieja = TokensDePrueba.acceso(conocido, dueno());
        assertThat(rotando.decode(conLaVieja)).isNotNull();

        // identidad publica la nueva junto a la vieja: el kid desconocido provoca recargar el JWKS.
        identidad.publicar(conocido, nueva);
        reloj.avanzar(SIN_ESPERA.plusMillis(1));
        assertThat(rotando.decode(TokensDePrueba.acceso(nueva, dueno()))).isNotNull();
        assertThat(rotando.decode(conLaVieja)).isNotNull();

        // identidad retira la vieja: en cuanto vence el caché deja de servir.
        identidad.publicar(nueva);
        reloj.avanzar(Duration.ofMinutes(6));
        assertThat(rotando.decode(TokensDePrueba.acceso(nueva, dueno()))).isNotNull();
        assertThatThrownBy(() -> rotando.decode(conLaVieja)).isInstanceOf(JwtException.class);
    }

    @Test
    void kids_inventados_no_martillan_a_identidad() {
        JwtDecoder limitado = decodificador(Duration.ofMinutes(5), Duration.ofSeconds(30), "");
        Par atacante = TokensDePrueba.nuevoPar();
        assertThat(limitado.decode(TokensDePrueba.acceso(conocido))).isNotNull();
        int antes = identidad.peticiones();
        for (int i = 0; i < 25; i++) {
            String token = TokensDePrueba.firmarConKid(atacante, "kid-inventado-%d".formatted(i), claims(dueno()).build());
            assertThatThrownBy(() -> limitado.decode(token)).isInstanceOf(JwtException.class);
        }
        assertThat(identidad.peticiones() - antes).as("descargas del JWKS provocadas por 25 kid inventados").isLessThanOrEqualTo(1);
        reloj.avanzar(Duration.ofSeconds(31));
        int antesDeOtraVentana = identidad.peticiones();
        for (int i = 0; i < 25; i++) {
            String token = TokensDePrueba.firmarConKid(atacante, "otro-kid-%d".formatted(i), claims(dueno()).build());
            assertThatThrownBy(() -> limitado.decode(token)).isInstanceOf(JwtException.class);
        }
        assertThat(identidad.peticiones() - antesDeOtraVentana).as("pasada la espera minima, una descarga mas y no 25").isEqualTo(1);
    }

    @Test
    void claves_de_menos_de_2048_bits_o_de_uso_cifrado_no_verifican() {
        Par debil = TokensDePrueba.nuevoPar(1024);
        identidad.publicar(debil);
        JwtDecoder conDebil = decodificador(Duration.ofMinutes(5), SIN_ESPERA, "");
        assertThatThrownBy(() -> conDebil.decode(TokensDePrueba.firmarSinLimites(debil, claims(dueno()).build())))
                .isInstanceOf(JwtException.class);

        Par paraCifrar = TokensDePrueba.nuevoPar();
        RSAKey cifrado = new RSAKey.Builder(paraCifrar.publica()).keyUse(KeyUse.ENCRYPTION).keyID(paraCifrar.kid()).build();
        identidad.publicarCrudo(new JWKSet(cifrado).toString());
        JwtDecoder conCifrado = decodificador(Duration.ofMinutes(5), SIN_ESPERA, "");
        assertThatThrownBy(() -> conCifrado.decode(TokensDePrueba.acceso(paraCifrar, dueno())))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void sin_url_de_jwks_o_sin_emisor_la_configuracion_no_arranca() {
        ConfiguracionDeValidacionDeTokens configuracion = new ConfiguracionDeValidacionDeTokens();
        assertThatThrownBy(() -> configuracion.fuenteDeClavesDeIdentidad(" ", Duration.ofMinutes(1), SIN_ESPERA, SIN_ESPERA, SIN_ESPERA, "desarrollo"))
                .isInstanceOf(IllegalStateException.class);
        JWKSource<SecurityContext> fuente = configuracion.fuenteDeClavesDeIdentidad(
                identidad.url(), Duration.ofMinutes(1), SIN_ESPERA, Duration.ofSeconds(1), Duration.ofSeconds(1), "desarrollo");
        assertThatThrownBy(() -> configuracion.decodificadorDeAcceso(fuente, " ", "", Duration.ofSeconds(30), Duration.ofMinutes(1)))
                .isInstanceOf(IllegalStateException.class);
    }
}
