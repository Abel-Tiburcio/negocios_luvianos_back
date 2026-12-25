package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.util.UUID;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import mx.rutaluvianos.catalogo.soporte.DatosDeBusqueda;
import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;

/**
 * B20, B21 y B23 (docs/93) con un pool de UNA conexión: si la base falla, la API responde 503 de texto fijo; ni el texto buscado
 * ni la IP completa llegan a los registros; la búsqueda no escribe auditoría; y la marca de lectura pública no sobrevive en la
 * conexión, ni tras una búsqueda buena ni tras una que falló.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class BusquedaFallosYFugasApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final DatosDeBusqueda DATOS = new DatosDeBusqueda(BASE);
    private static final String IP = "203.0.113.77";

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        registro.add("rutaluvianos.limite-de-tasa.busqueda-por-ip.maximo", () -> "1000000");
        registro.add("rutaluvianos.jwt.jwks-url", () -> "http://127.0.0.1:1/jwks.json");
        registro.add("spring.datasource.hikari.maximum-pool-size", () -> "1");
        registro.add("spring.datasource.hikari.minimum-idle", () -> "1");
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    DataSource fuente;

    private MvcResult buscar(String q) throws Exception {
        return mvc.perform(get(URI.create("/v1/catalogo/productos?q=%s".formatted(URLEncoder.encode(q, StandardCharsets.UTF_8))))
                .with(p -> {
                    p.setRemoteAddr(IP);
                    return p;
                })).andReturn();
    }

    private static String valor(Statement s, String sql) throws java.sql.SQLException {
        try (ResultSet r = s.executeQuery(sql)) {
            r.next();
            return r.getString(1);
        }
    }

    private static void romperLaLectura() {
        EscenarioDeApi.ejecutar(BASE, "REVOKE SELECT ON catalogo.articulo FROM catalogo_aplicacion");
    }

    private static void repararLaLectura() {
        EscenarioDeApi.ejecutar(BASE, "GRANT SELECT ON catalogo.articulo TO catalogo_aplicacion");
    }

    @Test
    void b20_si_la_base_falla_la_respuesta_es_503_de_texto_fijo_sin_datos_internos() throws Exception {
        UUID negocio = DATOS.negocioActivo("Falla");
        UUID categoria = DATOS.categoria("Falla %s".formatted(UUID.randomUUID()), null);
        UUID p = DATOS.producto(negocio, "Algo", null, "ACTIVO", categoria, Instant.now());
        DATOS.articulo(negocio, p, "Pieza", "5.00", 1, 0);
        String buscado = "zzsecretoq%s".formatted(UUID.randomUUID().toString().substring(0, 8));
        romperLaLectura();
        MvcResult r;
        try {
            r = buscar(buscado);
        } finally {
            repararLaLectura();
        }
        String cuerpo = r.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(r.getResponse().getStatus()).isEqualTo(503);
        assertThat(r.getResponse().getHeader("Retry-After")).isNotBlank();
        assertThat(cuerpo).contains("SERVICIO_NO_DISPONIBLE").contains("No se pudo hacer la búsqueda en este momento");
        assertThat(cuerpo).doesNotContainIgnoringCase("articulo").doesNotContainIgnoringCase("permission")
                .doesNotContainIgnoringCase("denied").doesNotContainIgnoringCase("postgres").doesNotContainIgnoringCase("select")
                .doesNotContainIgnoringCase("sql").doesNotContain("catalogo.").doesNotContain("Exception").doesNotContain(buscado)
                .doesNotContain(IP).doesNotContain("at mx.").doesNotContain("\\n\\tat");
        assertThat(buscar("algo").getResponse().getStatus()).as("la base repuesta vuelve a servir").isEqualTo(200);
    }

    @Test
    void b21_ni_el_texto_buscado_ni_la_ip_completa_llegan_a_los_registros_y_la_busqueda_no_audita(CapturedOutput salida) throws Exception {
        long auditoriasAntes = EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.auditoria");
        String bueno = "zzbuscadobueno%s".formatted(UUID.randomUUID().toString().substring(0, 8));
        String malo = "zzbuscadomalo%s".formatted(UUID.randomUUID().toString().substring(0, 8));
        String invalido = "zzinvalido%s\u0000".formatted(UUID.randomUUID().toString().substring(0, 8));
        assertThat(buscar(bueno).getResponse().getStatus()).isEqualTo(200);
        assertThat(buscar(invalido).getResponse().getStatus()).isEqualTo(400);
        romperLaLectura();
        try {
            assertThat(buscar(malo).getResponse().getStatus()).isEqualTo(503);
        } finally {
            repararLaLectura();
        }
        String registro = salida.getAll();
        assertThat(registro).as("el 503 sí queda registrado (con su SQLSTATE)").contains("sqlstate=");
        assertThat(registro).doesNotContain(bueno).doesNotContain(malo).doesNotContain(invalido.substring(0, 18));
        assertThat(registro).as("ni la IP completa").doesNotContain(IP);
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.auditoria")).as("buscar no audita").isEqualTo(auditoriasAntes);
    }

    @Test
    void b23_la_marca_publica_no_queda_pegada_en_la_conexion_tras_buscar_bien_ni_tras_fallar() throws Exception {
        UUID a = EscenarioDeApi.crearNegocioActivo(BASE, "Negocio A");
        UUID b = DATOS.negocioActivo("Negocio B");
        UUID categoria = DATOS.categoria("Fuga %s".formatted(UUID.randomUUID()), null);
        UUID producto = DATOS.producto(b, "De B", null, "ACTIVO", categoria, Instant.now());
        DATOS.articulo(b, producto, "Pieza", "5.00", 1, 0);
        assertThat(buscar("de b").getResponse().getStatus()).isEqualTo(200);
        comprobarSinMarca(a, b);
        romperLaLectura();
        try {
            assertThat(buscar("de b").getResponse().getStatus()).isEqualTo(503);
        } finally {
            repararLaLectura();
        }
        comprobarSinMarca(a, b);
        assertThat(buscar("zz").getResponse().getStatus()).isEqualTo(200);
        assertThat(buscar("a".repeat(81)).getResponse().getStatus()).as("un 400 tampoco deja marca").isEqualTo(400);
        comprobarSinMarca(a, b);
    }

    private void comprobarSinMarca(UUID negocioA, UUID negocioB) throws Exception {
        try (Connection c = fuente.getConnection()) {
            c.setAutoCommit(false);
            try (Statement s = c.createStatement()) {
                s.execute("SELECT set_config('app.negocio_id', '%s', true)".formatted(negocioA));
                assertThat(valor(s, "SELECT coalesce(current_setting('app.publico', true), '')")).as("sin marca pegada").isEmpty();
                for (String tabla : new String[] {"producto", "articulo", "imagen_producto", "valor_atributo", "sucursal"}) {
                    assertThat(valor(s, "SELECT count(*) FROM catalogo.%s WHERE negocio_id = '%s'".formatted(tabla, negocioB)))
                            .as("filas de B en %s", tabla).isEqualTo("0");
                }
            }
            c.rollback();
        }
        try (Connection c = fuente.getConnection(); Statement s = c.createStatement()) {
            for (String tabla : new String[] {"producto", "articulo", "imagen_producto", "valor_atributo", "sucursal"}) {
                assertThat(valor(s, "SELECT count(*) FROM catalogo.%s".formatted(tabla))).as("sin ninguna marca, %s", tabla).isEqualTo("0");
            }
        }
    }
}
