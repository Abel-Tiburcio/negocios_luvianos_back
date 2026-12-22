package mx.rutaluvianos.identidad.adapter.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

/**
 * R13 (docs/85 §5): los topes salen de la configuración y los valores por defecto son los de docs/85. Se lee el
 * {@code application.yml} real, sin ninguna variable de entorno puesta.
 */
class ConfiguracionDeLimitesPorDefectoTest {

    private static Object valor(String llave) throws IOException {
        List<PropertySource<?>> fuentes = new YamlPropertySourceLoader()
                .load("application", new ClassPathResource("application.yml"));
        for (PropertySource<?> fuente : fuentes) {
            Object v = fuente.getProperty(llave);
            if (v != null) {
                return v;
            }
        }
        throw new AssertionError("falta " + llave);
    }

    @Test
    @DisplayName("R13: por defecto 30 por minuto por IP, 20 invitaciones por hora, 10 restablecimientos por hora y proxy NO confiable; temporal 7 días")
    void r13_valoresPorDefecto() throws IOException {
        assertEquals("${IDENTIDAD_LIMITE_IP_MAXIMO:30}", valor("rutaluvianos.limite-de-tasa.por-ip.maximo"));
        assertEquals("${IDENTIDAD_LIMITE_IP_VENTANA:PT1M}", valor("rutaluvianos.limite-de-tasa.por-ip.ventana"));
        assertEquals("${IDENTIDAD_LIMITE_INVITACIONES_MAXIMO:20}",
                valor("rutaluvianos.limite-de-tasa.invitaciones.maximo"));
        assertEquals("${IDENTIDAD_LIMITE_INVITACIONES_VENTANA:PT1H}",
                valor("rutaluvianos.limite-de-tasa.invitaciones.ventana"));
        assertEquals("${IDENTIDAD_LIMITE_RESTABLECIMIENTOS_MAXIMO:10}",
                valor("rutaluvianos.limite-de-tasa.restablecimientos.maximo"));
        assertEquals("${IDENTIDAD_LIMITE_RESTABLECIMIENTOS_VENTANA:PT1H}",
                valor("rutaluvianos.limite-de-tasa.restablecimientos.ventana"));
        assertEquals("${IDENTIDAD_PROXY_CONFIABLE:false}", valor("rutaluvianos.limite-de-tasa.proxy-confiable"));
        assertEquals("${IDENTIDAD_CONTRASENA_TEMPORAL_VIGENCIA:P7D}",
                valor("rutaluvianos.contrasena-temporal.vigencia"));
    }
}
