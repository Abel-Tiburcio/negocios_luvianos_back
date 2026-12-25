package mx.rutaluvianos.catalogo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.PropertySourcesPropertyResolver;
import org.springframework.core.io.ClassPathResource;

/**
 * Los valores por defecto de seguridad de {@code application.yml}, con las variables de entorno AUSENTES: si alguien
 * los afloja (tolerancia de reloj de 50 minutos, caché de un año, {@code ddl-auto: update}...) la prueba falla. Se lee el
 * archivo real, sin arrancar Spring, y solo con él como fuente: el entorno de la máquina no lo altera.
 */
class ConfiguracionPorDefectoTest {

    private static PropertySourcesPropertyResolver valores;

    @BeforeAll
    static void cargar() throws IOException {
        List<PropertySource<?>> fuentes = new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yml"));
        MutablePropertySources todas = new MutablePropertySources();
        fuentes.forEach(todas::addLast);
        valores = new PropertySourcesPropertyResolver(todas);
    }

    private static String v(String clave) {
        return valores.getProperty(clave);
    }

    @Test
    void tokens_la_tolerancia_de_reloj_es_de_30_segundos_y_el_emisor_el_de_identidad() {
        assertThat(v("rutaluvianos.jwt.tolerancia-de-reloj")).isEqualTo("PT30S");
        assertThat(v("rutaluvianos.jwt.emisor")).isEqualTo("rutaluvianos-identidad");
        assertThat(v("rutaluvianos.jwt.audiencia")).isEmpty();
    }

    @Test
    void jwks_cache_de_5_minutos_espera_minima_de_10_segundos_y_tiempos_cortos() {
        assertThat(v("rutaluvianos.jwt.jwks-cache-ttl")).isEqualTo("PT5M");
        assertThat(v("rutaluvianos.jwt.jwks-espera-minima")).isEqualTo("PT10S");
        assertThat(v("rutaluvianos.jwt.jwks-tiempo-de-conexion")).isEqualTo("PT2S");
        assertThat(v("rutaluvianos.jwt.jwks-tiempo-de-lectura")).isEqualTo("PT2S");
        assertThat(v("rutaluvianos.jwt.jwks-url")).isEqualTo("http://localhost:8070/.well-known/jwks.json");
    }

    @Test
    void hibernate_solo_valida_nunca_crea_ni_actualiza_el_esquema_y_open_in_view_esta_apagado() {
        assertThat(v("spring.jpa.hibernate.ddl-auto")).isEqualTo("validate");
        assertThat(v("spring.jpa.open-in-view")).isEqualTo("false");
    }

    @Test
    void los_errores_nunca_traen_mensaje_ni_pila() {
        assertThat(v("server.error.include-message")).isEqualTo("never");
        assertThat(v("server.error.include-stacktrace")).isEqualTo("never");
        assertThat(v("server.error.include-binding-errors")).isNull();
    }

    @Test
    void la_contrasena_de_migracion_no_tiene_valor_por_defecto_y_el_usuario_de_la_app_no_es_el_que_migra() {
        assertThatThrownBy(() -> v("spring.flyway.password")).isInstanceOf(IllegalArgumentException.class);
        assertThat(v("spring.datasource.username")).isEqualTo("catalogo_app").isNotEqualTo(v("spring.flyway.user"));
        assertThat(v("spring.flyway.password.x")).isNull();
    }

    @Test
    void el_limite_de_tasa_y_la_auditoria_de_rechazos_vienen_encendidos_y_el_proxy_apagado() {
        assertThat(v("rutaluvianos.limite-de-tasa.por-ip.maximo")).isEqualTo("120");
        assertThat(v("rutaluvianos.limite-de-tasa.por-ip.ventana")).isEqualTo("PT1M");
        assertThat(v("rutaluvianos.limite-de-tasa.por-usuario.maximo")).isEqualTo("60");
        assertThat(v("rutaluvianos.limite-de-tasa.por-usuario.ventana")).isEqualTo("PT1M");
        assertThat(v("rutaluvianos.limite-de-tasa.max-llaves")).isEqualTo("100000");
        assertThat(v("rutaluvianos.limite-de-tasa.proxy-confiable")).isEqualTo("false");
        assertThat(v("rutaluvianos.auditoria.rechazo-repetido.ventana")).isEqualTo("PT10M");
        assertThat(v("rutaluvianos.auditoria.rechazos-por-usuario.maximo")).isEqualTo("20");
        assertThat(v("rutaluvianos.auditoria.rechazos-por-usuario.ventana")).isEqualTo("PT1H");
    }

    @Test
    void topes_de_cuerpo_de_cabecera_y_de_listado_y_entorno_por_defecto() {
        assertThat(v("rutaluvianos.peticion.cuerpo-maximo-bytes")).isEqualTo("32768");
        assertThat(v("server.max-http-request-header-size")).isEqualTo("16KB");
        assertThat(v("rutaluvianos.listado.maximo")).isEqualTo("100");
        assertThat(v("rutaluvianos.entorno")).isEqualTo("desarrollo");
        assertThat(v("rutaluvianos.registro.fallos-de-token-ventana")).isEqualTo("PT1M");
        assertThat(v("server.port")).isEqualTo("8071");
    }

    @Test
    void el_registro_del_driver_con_las_filas_de_auditoria_esta_apagado() {
        assertThat(v("logging.level.org.hibernate.engine.jdbc.spi.SqlExceptionHelper")).isEqualTo("OFF");
    }

    @Test
    void reservas_la_tarea_de_caducidad_va_encendida_cada_minuto_y_los_topes_y_servicios_son_los_documentados() {
        assertThat(v("rutaluvianos.reservas.caducidad.habilitada")).isEqualTo("true");
        assertThat(v("rutaluvianos.reservas.caducidad.intervalo")).isEqualTo("PT1M");
        assertThat(v("rutaluvianos.reservas.caducidad.lote")).isEqualTo("100");
        assertThat(v("rutaluvianos.reservas.vigencia-por-defecto")).isEqualTo("PT15M");
        assertThat(v("rutaluvianos.reservas.vigencia-maxima")).isEqualTo("PT30M");
        assertThat(v("rutaluvianos.reservas.max-renglones")).isEqualTo("50");
        assertThat(v("rutaluvianos.reservas.max-cantidad")).isEqualTo("10000");
        assertThat(v("rutaluvianos.servicios.reservas")).isEqualTo("pedidos");
        assertThat(v("rutaluvianos.servicios.lectura-de-articulos")).isEqualTo("pedidos");
        assertThat(v("rutaluvianos.jwt.audiencia-de-servicio")).isEqualTo("catalogo");
        assertThat(v("rutaluvianos.limite-de-tasa.por-servicio.maximo")).isEqualTo("600");
        assertThat(v("rutaluvianos.limite-de-tasa.por-servicio.ventana")).isEqualTo("PT1M");
    }
}
