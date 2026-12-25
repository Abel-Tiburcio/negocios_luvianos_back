package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.SiembraDeVolumen;

/**
 * Revisión H1: con 10,000 productos, 30,000 artículos y 50,000 valores de atributo, y con el rol de la aplicación y la RLS reales,
 * la búsqueda responde a tiempo (por la API, o sea con la misma transacción, el mismo tope y el mismo ajuste de JIT que en
 * producción). Antes del rediseño: 8 palabras 66 s, 'zzz zzz zzz' 24 s, una palabra 8 s, atributo y precio 5 s. Los presupuestos son
 * unas 3 veces lo medido (ver el README) para no ser inestables, y siguen muy por debajo de lo de antes.
 */
@SpringBootTest
@AutoConfigureMockMvc
class BusquedaRendimientoApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ExecutorService HILOS = Executors.newFixedThreadPool(40);

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        registro.add("rutaluvianos.jwt.jwks-url", () -> "http://127.0.0.1:1/jwks.json");
        registro.add("rutaluvianos.limite-de-tasa.busqueda-por-ip.maximo", () -> "1000000");
        registro.add("rutaluvianos.limite-de-tasa.por-ip.maximo", () -> "1000000");
        registro.add("rutaluvianos.busqueda.simultaneas-maximas", () -> "4");
        registro.add("rutaluvianos.busqueda.espera-maxima", () -> "PT0.2S");
    }

    @BeforeAll
    static void sembrar() {
        SiembraDeVolumen.sembrar(BASE, 10_000);
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.producto")).isEqualTo(10_000);
    }

    @AfterAll
    static void apagar() {
        HILOS.shutdownNow();
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    private record Medida(long milisegundos, int estado, long total, String cuerpo) {
    }

    private Medida medir(String... pares) throws Exception {
        List<String> partes = new ArrayList<>();
        for (int i = 0; i < pares.length; i += 2) {
            partes.add("%s=%s".formatted(pares[i], URLEncoder.encode(pares[i + 1], StandardCharsets.UTF_8).replace("+", "%20")));
        }
        long t0 = System.nanoTime();
        MvcResult r = mvc.perform(get(URI.create("/v1/catalogo/productos?%s".formatted(String.join("&", partes))))).andReturn();
        long ms = (System.nanoTime() - t0) / 1_000_000;
        long total = r.getResponse().getStatus() == 200 ? json.readTree(r.getResponse().getContentAsString()).get("total").asLong() : -1;
        return new Medida(ms, r.getResponse().getStatus(), total, r.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private void dentroDe(String nombre, long presupuestoMs, long totalEsperado, String... pares) throws Exception {
        medir(pares); // calienta (planes, caché de la base)
        Medida m = medir(pares);
        System.out.printf("MEDIDA %s: %d ms (total %d, presupuesto %d ms)%n", nombre, m.milisegundos, m.total, presupuestoMs);
        assertThat(m.estado).as(nombre).isEqualTo(200);
        assertThat(m.total).as("%s: total", nombre).isEqualTo(totalEsperado);
        assertThat(m.milisegundos).as("%s tardó %d ms (presupuesto %d)", nombre, m.milisegundos, presupuestoMs).isLessThan(presupuestoMs);
    }

    @Test
    void una_palabra_con_10000_productos_responde_a_tiempo() throws Exception {
        dentroDe("1 palabra", 2_000, 9_000, "q", "producto");
    }

    @Test
    void ocho_palabras_con_10000_productos_responden_a_tiempo() throws Exception {
        dentroDe("8 palabras que coinciden", 3_000, 9_000, "q", "producto abarrotes numero descripcion presentacion color talla de");
        dentroDe("8 palabras de 80 caracteres sin coincidencia", 2_000, 0, "q", "zzzzzzzzz yyyyyyyyy xxxxxxxxx wwwwwwwww vvvvvvvvv uuuuuuuuu ttttttttt sssssssss");
    }

    @Test
    void zzz_zzz_zzz_y_80_caracteres_responden_a_tiempo() throws Exception {
        dentroDe("zzz zzz zzz", 2_000, 0, "q", "zzz zzz zzz");
        dentroDe("80 letras", 2_000, 0, "q", "a".repeat(80));
    }

    @Test
    void atributo_y_precio_y_categoria_responden_a_tiempo() throws Exception {
        long esperados = EscenarioDeApi.contar(BASE, """
                SELECT count(*) FROM catalogo.producto p WHERE p.estado = 'ACTIVO' AND (
                    EXISTS (SELECT 1 FROM catalogo.valor_atributo v WHERE v.producto_id = p.id AND v.atributo_id = '%1$s' AND v.valor = 'Color 3')
                    OR EXISTS (SELECT 1 FROM catalogo.valor_atributo v JOIN catalogo.articulo a ON a.id = v.articulo_id
                               WHERE a.producto_id = p.id AND v.atributo_id = '%1$s' AND v.valor = 'Color 3' AND a.stock > a.stock_reservado))
                  AND EXISTS (SELECT 1 FROM catalogo.articulo a WHERE a.producto_id = p.id AND a.stock > a.stock_reservado
                              AND a.precio_lista BETWEEN 10 AND 500)
                """.formatted(SiembraDeVolumen.ATRIBUTO));
        assertThat(esperados).as("la siembra tiene productos con ese atributo").isPositive();
        dentroDe("atributo+precio", 2_500, esperados, "atr", "%s:Color 3".formatted(SiembraDeVolumen.ATRIBUTO), "precio_min", "10", "precio_max", "500", "orden", "precio_asc");
        dentroDe("sin texto", 1_500, 9_000);
    }

    @Test
    void con_el_doble_de_peticiones_que_turnos_las_que_no_caben_dan_503_y_el_resto_del_catalogo_sigue_vivo() throws Exception {
        List<Callable<Medida>> busquedas = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            busquedas.add(() -> medir("q", "zzzzzzzzz yyyyyyyyy xxxxxxxxx wwwwwwwww vvvvvvvvv uuuuuuuuu ttttttttt sssssssss"));
        }
        List<Future<Medida>> futuros = new ArrayList<>();
        for (Callable<Medida> b : busquedas) {
            futuros.add(HILOS.submit(b));
        }
        // Mientras las búsquedas corren, una ruta que usa la base tiene que seguir contestando rápido: el pool no se agotó.
        long peorEspera = 0;
        int sinRespuestaBuena = 0;
        for (int i = 0; i < 6; i++) {
            long t0 = System.nanoTime();
            MvcResult r = mvc.perform(get("/v1/catalogo/categorias")).andReturn();
            peorEspera = Math.max(peorEspera, (System.nanoTime() - t0) / 1_000_000);
            if (r.getResponse().getStatus() != 200) {
                sinRespuestaBuena++;
            }
            Thread.sleep(100);
        }
        int buenas = 0;
        int ocupadas = 0;
        for (Future<Medida> f : futuros) {
            Medida m = f.get();
            assertThat(m.estado).isIn(200, 503);
            if (m.estado == 200) {
                buenas++;
            } else {
                ocupadas++;
                assertThat(m.cuerpo).contains("SERVICIO_NO_DISPONIBLE").contains("Hay muchas búsquedas en este momento").doesNotContain("foto");
            }
        }
        System.out.printf("MEDIDA concurrencia: %d buenas, %d con 503, peor espera del catalogo %d ms%n", buenas, ocupadas, peorEspera);
        assertThat(buenas).as("algunas búsquedas sí se atienden").isPositive();
        assertThat(ocupadas).as("las que no caben en los 4 turnos reciben 503").isPositive();
        assertThat(sinRespuestaBuena).as("el catálogo no se quedó sin conexiones").isZero();
        assertThat(peorEspera).as("ninguna lectura del catálogo esperó por una conexión").isLessThan(5_000);
    }
}
