package mx.rutaluvianos.catalogo.adapter.in.rest.seguridad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import mx.rutaluvianos.catalogo.soporte.RelojFijo;

/** H-11 (d): una ráfaga de tokens que no se pueden verificar deja un solo WARN por ventana, sin datos del token. */
class DecodificadorQueFallaCerradoTest {

    private static final String SECRETO = "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJzZWNyZXRvIn0.firma-secreta";

    private final RelojFijo reloj = new RelojFijo(Instant.parse("2026-12-22T10:00:00Z"));
    private final ListAppender<ILoggingEvent> captura = new ListAppender<>();
    private final Logger registro = (Logger) org.slf4j.LoggerFactory.getLogger(DecodificadorQueFallaCerrado.class);

    @BeforeEach
    void capturar() {
        captura.start();
        registro.addAppender(captura);
    }

    @AfterEach
    void soltar() {
        registro.detachAppender(captura);
    }

    private static JwtDecoder que(RuntimeException fallo) {
        return token -> {
            throw fallo;
        };
    }

    private List<ILoggingEvent> avisos() {
        return captura.list.stream().filter(e -> e.getLevel() == Level.WARN).toList();
    }

    @Test
    void mil_fallos_en_la_misma_ventana_dejan_un_solo_warn_y_todos_son_401() {
        JwtDecoder decodificador = new DecodificadorQueFallaCerrado(que(new IllegalStateException("kid falso " + SECRETO)),
                reloj.comoClock(), Duration.ofMinutes(1));
        for (int i = 0; i < 1000; i++) {
            assertThatThrownBy(() -> decodificador.decode(SECRETO)).isInstanceOf(BadJwtException.class);
        }
        assertThat(avisos()).hasSize(1);
    }

    @Test
    void al_abrirse_otra_ventana_hay_un_resumen_con_el_conteo_y_un_nuevo_aviso() {
        JwtDecoder decodificador = new DecodificadorQueFallaCerrado(que(new IllegalStateException("x")), reloj.comoClock(), Duration.ofMinutes(1));
        for (int i = 0; i < 100; i++) {
            assertThatThrownBy(() -> decodificador.decode("t")).isInstanceOf(JwtException.class);
        }
        reloj.avanzar(Duration.ofSeconds(59));
        assertThatThrownBy(() -> decodificador.decode("t")).isInstanceOf(JwtException.class);
        assertThat(avisos()).hasSize(1);
        reloj.avanzar(Duration.ofSeconds(2));
        assertThatThrownBy(() -> decodificador.decode("t")).isInstanceOf(JwtException.class);
        assertThat(avisos()).hasSize(3);
        assertThat(avisos().get(1).getFormattedMessage()).contains("100");
    }

    @Test
    void el_registro_no_trae_el_token_ni_el_mensaje_de_la_excepcion() {
        JwtDecoder decodificador = new DecodificadorQueFallaCerrado(
                que(new IllegalStateException("no se pudo con " + SECRETO)), reloj.comoClock(), Duration.ofMinutes(1));
        assertThatThrownBy(() -> decodificador.decode(SECRETO)).isInstanceOf(JwtException.class);
        String todo = captura.list.stream().map(ILoggingEvent::getFormattedMessage).reduce("", String::concat);
        assertThat(todo).doesNotContain(SECRETO).doesNotContain("secreto").contains("IllegalStateException");
        assertThat(captura.list).allMatch(e -> e.getThrowableProxy() == null);
    }

    @Test
    void un_token_malo_normal_pasa_tal_cual_sin_warn_y_uno_bueno_se_devuelve() {
        JwtDecoder malo = new DecodificadorQueFallaCerrado(que(new BadJwtException("firma")), reloj.comoClock(), Duration.ofMinutes(1));
        assertThatThrownBy(() -> malo.decode("t")).isInstanceOf(BadJwtException.class).hasMessage("firma");
        assertThat(avisos()).isEmpty();
        Jwt bueno = Jwt.withTokenValue("t").header("alg", "RS256").subject("s").build();
        assertThat(new DecodificadorQueFallaCerrado(token -> bueno, reloj.comoClock(), Duration.ofMinutes(1)).decode("t")).isSameAs(bueno);
    }

    @Test
    void la_ventana_debe_tener_sentido() {
        assertThatThrownBy(() -> new DecodificadorQueFallaCerrado(que(new RuntimeException()), reloj.comoClock(), Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
