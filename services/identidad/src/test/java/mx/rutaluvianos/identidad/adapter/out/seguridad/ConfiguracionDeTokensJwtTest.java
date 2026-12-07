package mx.rutaluvianos.identidad.adapter.out.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.PropertyPlaceholderAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import mx.rutaluvianos.identidad.application.dobles.RelojFijo;
import mx.rutaluvianos.identidad.application.dobles.SesionesRevocadasFalsas;
import mx.rutaluvianos.identidad.application.port.salida.SesionesRevocadas;

/**
 * H-05b: el arranque se niega a levantar con un secreto de firma ausente o demasiado corto
 * (docs/70 §2, entrega 7b-2).
 *
 * <p>Hasta 7b-2 esto solo se había comprobado a mano. Ahora se prueba con un contexto real
 * ({@link ApplicationContextRunner}): configurar {@code rutaluvianos.jwt.secreto} mal debe matar el
 * arranque con un mensaje que diga qué arreglar, no dejar un servicio firmando con una clave
 * débil.</p>
 *
 * <p>Se registra un doble de {@link SesionesRevocadas} porque el decodificador lo pide; el fallo que
 * se mide ocurre antes, en el constructor de {@link ConfiguracionDeTokensJwt}.</p>
 */
class ConfiguracionDeTokensJwtTest {

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(PropertyPlaceholderAutoConfiguration.class))
            .withUserConfiguration(ConfiguracionDeTokensJwt.class)
            .withBean(SesionesRevocadas.class,
                    () -> new SesionesRevocadasFalsas(new RelojFijo(Instant.now())))
            .withPropertyValues("rutaluvianos.jwt.emisor=rutaluvianos-identidad");

    @Test
    @DisplayName("H-05b: sin secreto, el arranque falla y dice dónde definirlo")
    void sinSecretoNoArranca() {
        contexto.run(arranque -> {
            assertThat(arranque).hasFailed();
            assertThat(arranque.getStartupFailure())
                    .rootCause()
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Falta rutaluvianos.jwt.secreto")
                    .hasMessageContaining("IDENTIDAD_JWT_SECRETO");
        });
    }

    @Test
    @DisplayName("H-05b: un secreto de 5 bytes no es HS256 y el arranque falla")
    void secretoCortoCortoNoArranca() {
        contexto.withPropertyValues("rutaluvianos.jwt.secreto=12345")
                .run(arranque -> {
                    assertThat(arranque).hasFailed();
                    assertThat(arranque.getStartupFailure())
                            .rootCause()
                            .isInstanceOf(IllegalStateException.class)
                            .hasMessageContaining("demasiado corto")
                            .hasMessageContaining("5 bytes")
                            .hasMessageContaining("32");
                });
    }
}
