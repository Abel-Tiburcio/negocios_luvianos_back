package mx.rutaluvianos.catalogo.persistencia;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import mx.rutaluvianos.catalogo.application.port.salida.RepositorioProductos;
import mx.rutaluvianos.catalogo.application.port.salida.Transaccion;
import mx.rutaluvianos.catalogo.bootstrap.GuardiaDeAislamiento;
import mx.rutaluvianos.catalogo.domain.modelo.Producto;
import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;

/**
 * Defensa en profundidad: el filtro por {@code negocio_id} de la consulta del repositorio aísla POR SÍ SOLO, aun si la
 * base dejara de hacerlo. Aquí la aplicación se conecta con un usuario con {@code BYPASSRLS} (la guardia de arranque,
 * que lo impediría, se sustituye por un doble solo en esta prueba) y se comprueba que (1) la RLS de verdad no actúa
 * (una consulta sin filtro ve los dos negocios) y (2) aun así el repositorio solo devuelve el negocio pedido.
 */
@SpringBootTest
class FiltroJpqlSinRlsTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final String SALTADOR = "catalogo_saltador_%s".formatted(UUID.randomUUID().toString().replace("-", "").substring(0, 10));

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        IDENTIDAD.publicar(TokensDePrueba.nuevoPar());
        PostgresDePrueba.propiedades(registro, BASE);
        EscenarioDeApi.ejecutar("postgres", "CREATE ROLE %s LOGIN BYPASSRLS PASSWORD '%s'".formatted(SALTADOR, PostgresDePrueba.CONTRASENA));
        EscenarioDeApi.ejecutar(BASE, "GRANT catalogo_aplicacion TO %s".formatted(SALTADOR));
        registro.add("spring.datasource.username", () -> SALTADOR);
        registro.add("rutaluvianos.jwt.jwks-url", IDENTIDAD::url);
    }

    @AfterAll
    static void limpiar() {
        IDENTIDAD.close();
        EscenarioDeApi.ejecutar(BASE, "REVOKE catalogo_aplicacion FROM %s".formatted(SALTADOR), "DROP OWNED BY %s".formatted(SALTADOR),
                "DROP ROLE %s".formatted(SALTADOR));
    }

    @MockitoBean
    GuardiaDeAislamiento guardia;

    @Autowired
    Transaccion transaccion;

    @Autowired
    RepositorioProductos productos;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void sin_rls_el_filtro_de_la_consulta_sigue_aislando_a_los_negocios() {
        UUID a = EscenarioDeApi.crearNegocio(BASE, "A");
        UUID b = EscenarioDeApi.crearNegocio(BASE, "B");
        transaccion.ejecutarEnNegocio(a, () -> {
            productos.guardar(Producto.borrador(UUID.randomUUID(), a, null, "De A", null, null, null, null, null, false, false, Instant.now()));
            return null;
        });
        transaccion.ejecutarEnNegocio(b, () -> {
            productos.guardar(Producto.borrador(UUID.randomUUID(), b, null, "De B", null, null, null, null, null, false, false, Instant.now()));
            return null;
        });

        Long vistosSinFiltro = transaccion.ejecutarEnNegocio(a,
                () -> jdbc.queryForObject("SELECT count(*) FROM catalogo.producto", Long.class));
        assertThat(vistosSinFiltro).as("control: con BYPASSRLS la base ya no filtra").isEqualTo(2L);

        List<String> deA = transaccion.ejecutarEnNegocio(a, () -> productos.listarDelNegocio(a, 10).stream().map(Producto::nombre).toList());
        List<String> deB = transaccion.ejecutarEnNegocio(b, () -> productos.listarDelNegocio(b, 10).stream().map(Producto::nombre).toList());
        assertThat(deA).containsExactly("De A");
        assertThat(deB).containsExactly("De B");
    }
}
