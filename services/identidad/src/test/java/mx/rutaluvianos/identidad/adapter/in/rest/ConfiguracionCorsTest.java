package mx.rutaluvianos.identidad.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.PropertyPlaceholderAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * El guardia de CORS no admite {@code *} (docs/59 §4).
 *
 * <p>Hasta la 6a-bis nadie lo cubría: si alguien borraba la comprobación, la suite seguía verde.
 * Esta prueba arranca un contexto real con {@code rutaluvianos.cors.origenes=*} y exige que el
 * arranque muera con {@link IllegalStateException} en vez de abrir el servicio a cualquiera.</p>
 */
class ConfiguracionCorsTest {

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(PropertyPlaceholderAutoConfiguration.class))
            .withUserConfiguration(ConfiguracionCors.class);

    @Test
    @DisplayName("con origenes=* el contexto NO arranca: el servicio se niega a abrirse a todos")
    void elComodinAsteriscoRompeElArranque() {
        contexto.withPropertyValues("rutaluvianos.cors.origenes=*")
                .run(arranque -> {
                    assertThat(arranque).hasFailed();
                    assertThat(arranque.getStartupFailure())
                            .rootCause()
                            .isInstanceOf(IllegalStateException.class)
                            .hasMessageContaining("no admite '*'");
                });
    }

    @Test
    @DisplayName("con una lista explícita de orígenes el contexto arranca")
    void unaListaExplicitaArranca() {
        contexto.withPropertyValues(
                        "rutaluvianos.cors.origenes=http://localhost:4200,http://localhost:3000")
                .run(arranque -> {
                    assertThat(arranque).hasNotFailed();
                    assertThat(arranque).hasSingleBean(ConfiguracionCors.class);
                });
    }

    @Test
    @DisplayName("con la lista vacía tampoco arranca: sin orígenes no hay CORS")
    void unaListaVaciaRompeElArranque() {
        contexto.withPropertyValues("rutaluvianos.cors.origenes= , ")
                .run(arranque -> {
                    assertThat(arranque).hasFailed();
                    assertThat(arranque.getStartupFailure())
                            .rootCause()
                            .isInstanceOf(IllegalStateException.class)
                            .hasMessageContaining("no puede quedar vacío");
                });
    }
}
