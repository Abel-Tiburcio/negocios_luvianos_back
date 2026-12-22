package mx.rutaluvianos.catalogo.adapter.in.rest.seguridad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.nimbusds.jose.KeySourceException;
import com.nimbusds.jose.jwk.JWKMatcher;
import com.nimbusds.jose.jwk.JWKSelector;
import com.nimbusds.jose.jwk.JWKSet;

import mx.rutaluvianos.catalogo.soporte.RelojFijo;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba.Par;

/** El caché del JWKS con reloj controlado: vigencia, rotación por kid, espera mínima y falla cerrada. */
class FuenteDeClavesConCacheTest {

    private final RelojFijo reloj = new RelojFijo(Instant.parse("2026-12-22T10:00:00Z"));
    private final AtomicInteger descargas = new AtomicInteger();
    private final Par vieja = TokensDePrueba.nuevoPar();
    private final Par nueva = TokensDePrueba.nuevoPar();
    private volatile JWKSet publicado = new JWKSet(vieja.publica());
    private volatile boolean caido;

    private FuenteDeClavesConCache fuente(Duration vigencia, Duration espera) {
        return new FuenteDeClavesConCache(() -> {
            descargas.incrementAndGet();
            if (caido) {
                throw new IOException("caido");
            }
            return publicado;
        }, reloj.comoClock(), vigencia, espera);
    }

    private static JWKSelector kid(String kid) {
        return new JWKSelector(new JWKMatcher.Builder().keyID(kid).build());
    }

    @Test
    void con_el_cache_vigente_no_se_vuelve_a_descargar() throws Exception {
        FuenteDeClavesConCache fuente = fuente(Duration.ofMinutes(5), Duration.ofSeconds(10));
        for (int i = 0; i < 50; i++) {
            assertThat(fuente.get(kid(vieja.kid()), null)).hasSize(1);
            reloj.avanzar(Duration.ofSeconds(1));
        }
        assertThat(descargas).hasValue(1);
    }

    @Test
    void vencido_el_cache_se_vuelve_a_descargar_y_una_clave_retirada_deja_de_servir() throws Exception {
        FuenteDeClavesConCache fuente = fuente(Duration.ofMinutes(5), Duration.ofSeconds(10));
        assertThat(fuente.get(kid(vieja.kid()), null)).hasSize(1);
        publicado = new JWKSet(nueva.publica());
        reloj.avanzar(Duration.ofMinutes(4));
        assertThat(fuente.get(kid(vieja.kid()), null)).as("aun en cache").hasSize(1);
        reloj.avanzar(Duration.ofMinutes(2));
        assertThat(fuente.get(kid(vieja.kid()), null)).isEmpty();
        assertThat(fuente.get(kid(nueva.kid()), null)).hasSize(1);
        assertThat(descargas).hasValue(2);
    }

    @Test
    void un_kid_nuevo_provoca_una_descarga_pasada_la_espera_minima_y_no_antes() throws Exception {
        FuenteDeClavesConCache fuente = fuente(Duration.ofHours(1), Duration.ofSeconds(10));
        fuente.get(kid(vieja.kid()), null);
        publicado = new JWKSet(java.util.List.<com.nimbusds.jose.jwk.JWK>of(vieja.publica(), nueva.publica()));
        assertThat(fuente.get(kid(nueva.kid()), null)).as("demasiado pronto: sin descarga").isEmpty();
        assertThat(descargas).hasValue(1);
        reloj.avanzar(Duration.ofSeconds(10));
        assertThat(fuente.get(kid(nueva.kid()), null)).hasSize(1);
        assertThat(descargas).hasValue(2);
    }

    @Test
    void mil_kids_inventados_en_la_misma_ventana_no_provocan_mas_de_una_descarga() throws Exception {
        FuenteDeClavesConCache fuente = fuente(Duration.ofHours(1), Duration.ofSeconds(10));
        fuente.get(kid(vieja.kid()), null);
        reloj.avanzar(Duration.ofSeconds(10));
        for (int i = 0; i < 1000; i++) {
            fuente.get(kid("inventado-%d".formatted(i)), null);
        }
        assertThat(descargas).as("la primera + una por kid desconocido de la ventana").hasValue(2);
    }

    @Test
    void sin_jwks_no_hay_acceso_ni_con_una_copia_vieja_y_cuando_vuelve_se_recupera() throws Exception {
        FuenteDeClavesConCache fuente = fuente(Duration.ofMinutes(5), Duration.ofSeconds(10));
        caido = true;
        assertThatThrownBy(() -> fuente.get(kid(vieja.kid()), null)).isInstanceOf(KeySourceException.class);
        caido = false;
        reloj.avanzar(Duration.ofSeconds(11));
        assertThat(fuente.get(kid(vieja.kid()), null)).hasSize(1);

        caido = true;
        reloj.avanzar(Duration.ofMinutes(6));
        assertThatThrownBy(() -> fuente.get(kid(vieja.kid()), null)).as("vencio y no se puede leer: falla cerrada")
                .isInstanceOf(KeySourceException.class);
        assertThatThrownBy(() -> fuente.get(kid(vieja.kid()), null)).as("y no martilla: dentro de la espera ni lo intenta")
                .isInstanceOf(KeySourceException.class);
        assertThat(descargas).hasValue(3);
    }

    @Test
    void un_jwks_que_no_se_puede_leer_o_un_fallo_inesperado_tambien_cierran() {
        FuenteDeClavesConCache conBasura = new FuenteDeClavesConCache(() -> JWKSet.parse("esto no es json"),
                reloj.comoClock(), Duration.ofMinutes(5), Duration.ofSeconds(10));
        assertThatThrownBy(() -> conBasura.get(kid("x"), null)).isInstanceOf(KeySourceException.class);
        FuenteDeClavesConCache conExplosion = new FuenteDeClavesConCache(() -> {
            throw new IllegalStateException("boom");
        }, reloj.comoClock(), Duration.ofMinutes(5), Duration.ofSeconds(10));
        assertThatThrownBy(() -> conExplosion.get(kid("x"), null)).isInstanceOf(KeySourceException.class);
    }

    @Test
    void los_parametros_sin_sentido_se_rechazan() {
        assertThatThrownBy(() -> fuente(Duration.ZERO, Duration.ofSeconds(1))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> fuente(Duration.ofMinutes(1), Duration.ofSeconds(-1))).isInstanceOf(IllegalArgumentException.class);
    }
}
