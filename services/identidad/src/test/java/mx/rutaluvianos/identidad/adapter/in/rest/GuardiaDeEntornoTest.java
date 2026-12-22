package mx.rutaluvianos.identidad.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.PropertyPlaceholderAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import mx.rutaluvianos.identidad.bootstrap.GuardiaDeEntorno;

/**
 * §8 {@code elQaNoArrancaEnProduccion} (docs/70 §2).
 *
 * <p>El perfil {@code qa} alarga el token de acceso a 12 horas. En producción eso es exactamente lo
 * que la decisión 192 quiso evitar, así que el servicio se niega a arrancar cuando ve las dos cosas
 * juntas: perfil {@code qa} y {@code ENTORNO=produccion}. Igual que con CORS {@code *}, el fallo es
 * al arrancar y no en silencio.</p>
 *
 * <p>Se prueba con un contexto real ({@link ApplicationContextRunner}): se activa el perfil y se fija
 * la propiedad, y se exige que el arranque muera con un mensaje que diga qué quitar. Los otros dos
 * casos existen para que la guardia no se vuelva un estorbo: {@code qa} en desarrollo y producción
 * sin {@code qa} arrancan.</p>
 */
class GuardiaDeEntornoTest {

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(PropertyPlaceholderAutoConfiguration.class))
            .withUserConfiguration(GuardiaDeEntorno.class);

    @Test
    @DisplayName("§8 elQaNoArrancaEnProduccion: qa + ENTORNO=produccion mata el arranque")
    void elQaNoArrancaEnProduccion() {
        contexto.withInitializer(entorno -> entorno.getEnvironment().setActiveProfiles("qa"))
                .withPropertyValues("rutaluvianos.entorno=produccion")
                .run(arranque -> {
                    assertThat(arranque).hasFailed();
                    assertThat(arranque.getStartupFailure())
                            .rootCause()
                            .isInstanceOf(IllegalStateException.class)
                            .hasMessageContaining("'qa' no puede arrancar")
                            .hasMessageContaining("ENTORNO=produccion");
                });
    }

    @Test
    @DisplayName("qa en desarrollo sí arranca: es para lo que existe el perfil")
    void elQaEnDesarrolloArranca() {
        contexto.withInitializer(entorno -> entorno.getEnvironment().setActiveProfiles("qa"))
                .withPropertyValues("rutaluvianos.entorno=desarrollo")
                .run(arranque -> {
                    assertThat(arranque).hasNotFailed();
                    assertThat(arranque).hasSingleBean(GuardiaDeEntorno.class);
                });
    }

    @Test
    @DisplayName("producción sin el perfil qa arranca: la guardia no estorba")
    void produccionSinQaArranca() {
        contexto.withPropertyValues("rutaluvianos.entorno=produccion")
                .run(arranque -> {
                    assertThat(arranque).hasNotFailed();
                    assertThat(arranque).hasSingleBean(GuardiaDeEntorno.class);
                });
    }

    @Test
    @DisplayName("S1: el segundo paso no se puede apagar con ENTORNO=produccion")
    void elSegundoPasoNoSeApagaEnProduccion() {
        contexto.withPropertyValues("rutaluvianos.entorno=produccion", "rutaluvianos.segundo-paso.habilitado=false")
                .run(arranque -> {
                    assertThat(arranque).hasFailed();
                    assertThat(arranque.getStartupFailure())
                            .rootCause()
                            .isInstanceOf(IllegalStateException.class)
                            .hasMessageContaining("IDENTIDAD_SEGUNDO_PASO_HABILITADO=false")
                            .hasMessageContaining("produccion");
                });
        contexto.withPropertyValues("rutaluvianos.entorno=desarrollo", "rutaluvianos.segundo-paso.habilitado=false")
                .run(arranque -> assertThat(arranque).hasNotFailed());
    }
}
