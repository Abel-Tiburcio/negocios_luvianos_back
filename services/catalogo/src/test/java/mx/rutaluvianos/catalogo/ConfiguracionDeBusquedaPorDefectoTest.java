package mx.rutaluvianos.catalogo;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;

/**
 * Revisión X10: los topes por defecto de la búsqueda (los del {@code application.yml}, sin variables de entorno ni propiedades de
 * pruebas) quedan fijados aquí: si alguien los cambia a la ligera, esta prueba falla. Se lee el archivo real.
 */
class ConfiguracionDeBusquedaPorDefectoTest {

    private static final Pattern CON_DEFECTO = Pattern.compile("^\\$\\{[A-Z0-9_]+:(.*)}$");

    private static String defecto(String clave) {
        YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new ClassPathResource("application.yml"));
        Properties propiedades = yaml.getObject();
        String crudo = propiedades.getProperty(clave);
        assertThat(crudo).as(clave).isNotNull();
        Matcher m = CON_DEFECTO.matcher(crudo);
        assertThat(m.matches()).as("%s trae variable con defecto: %s", clave, crudo).isTrue();
        return m.group(1);
    }

    @Test
    void el_limite_de_tasa_de_la_busqueda_es_60_por_minuto_por_ip() {
        assertThat(defecto("rutaluvianos.limite-de-tasa.busqueda-por-ip.maximo")).isEqualTo("60");
        assertThat(defecto("rutaluvianos.limite-de-tasa.busqueda-por-ip.ventana")).isEqualTo("PT1M");
    }

    @Test
    void los_topes_de_la_consulta_son_los_de_docs_93() {
        assertThat(defecto("rutaluvianos.busqueda.largo-maximo-del-texto")).isEqualTo("80");
        assertThat(defecto("rutaluvianos.busqueda.palabras-maximas")).isEqualTo("8");
        assertThat(defecto("rutaluvianos.busqueda.atributos-maximos")).isEqualTo("5");
        assertThat(defecto("rutaluvianos.busqueda.tamano-por-defecto")).isEqualTo("20");
        assertThat(defecto("rutaluvianos.busqueda.tamano-maximo")).isEqualTo("50");
        assertThat(defecto("rutaluvianos.busqueda.filas-alcanzables")).isEqualTo("10000");
    }

    @Test
    void el_tiempo_y_las_busquedas_simultaneas_por_defecto() {
        assertThat(defecto("rutaluvianos.busqueda.tiempo-maximo")).isEqualTo("PT5S");
        assertThat(defecto("rutaluvianos.busqueda.simultaneas-maximas")).isEqualTo("4");
        assertThat(defecto("rutaluvianos.busqueda.espera-maxima")).isEqualTo("PT1S");
    }
}
