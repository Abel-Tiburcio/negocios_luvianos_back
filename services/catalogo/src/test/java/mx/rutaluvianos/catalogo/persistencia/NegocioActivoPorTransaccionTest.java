package mx.rutaluvianos.catalogo.persistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.IllegalTransactionStateException;

import mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.ProductoFila;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioNegocios;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioProductos;
import mx.rutaluvianos.catalogo.application.port.salida.Transaccion;
import mx.rutaluvianos.catalogo.domain.modelo.Producto;
import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.ProductosDePrueba;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;

/**
 * El adaptador real ({@code TransaccionSpring} + JPA + Hikari con UNA sola conexión) fija el negocio activo solo durante
 * la transacción: dentro la base filtra aunque la consulta no lo haga, y fuera no queda nada pegado a la conexión.
 */
@SpringBootTest
class NegocioActivoPorTransaccionTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static UUID negocioA;
    private static UUID negocioB;

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        registro.add("spring.datasource.hikari.maximum-pool-size", () -> "1");
    }

    @BeforeAll
    static void negocios() {
        negocioA = EscenarioDeApi.crearNegocio(BASE, "A");
        negocioB = EscenarioDeApi.crearNegocio(BASE, "B");
        EscenarioDeApi.ejecutar(BASE, """
                INSERT INTO catalogo.producto (id, negocio_id, nombre, creado_en) VALUES
                (gen_random_uuid(), '%s', 'de A', now()), (gen_random_uuid(), '%s', 'de B', now())
                """.formatted(negocioA, negocioB));
    }

    @Autowired
    Transaccion transaccion;

    @Autowired
    RepositorioProductos productos;

    @Autowired
    RepositorioNegocios negocios;

    @Autowired
    JdbcTemplate jdbc;

    @PersistenceContext
    EntityManager em;

    private String negocioActivoVisto() {
        String valor = jdbc.queryForObject("SELECT coalesce(current_setting('app.negocio_id', true), '')", String.class);
        return valor;
    }

    @Test
    void dentro_de_la_transaccion_el_negocio_esta_fijado_y_la_consulta_sin_filtro_solo_ve_el_suyo() {
        List<String> vistos = transaccion.ejecutarEnNegocio(negocioA, () -> {
            assertThat(negocioActivoVisto()).isEqualTo(negocioA.toString());
            // Consulta de Hibernate SIN ningún filtro por negocio: la RLS lo hace.
            return em.createQuery("SELECT p FROM ProductoFila p", ProductoFila.class).getResultList()
                    .stream().map(ProductoFila::getNombre).toList();
        });
        assertThat(vistos).containsExactly("de A");
    }

    @Test
    void pedir_con_filtro_el_negocio_de_otro_dentro_de_la_transaccion_devuelve_vacio() {
        assertThat(transaccion.ejecutarEnNegocio(negocioA, () -> productos.listarDelNegocio(negocioB, 10))).isEmpty();
        assertThat(transaccion.ejecutarEnNegocio(negocioA, () -> negocios.existe(negocioB))).isFalse();
        assertThat(transaccion.ejecutarEnNegocio(negocioA, () -> negocios.existe(negocioA))).isTrue();
    }

    @Test
    void al_terminar_no_queda_negocio_pegado_a_la_conexion_del_pool_ni_con_exito_ni_con_error() {
        String antes = jdbc.queryForObject("SELECT pg_backend_pid()::text", String.class);
        transaccion.ejecutarEnNegocio(negocioA, () -> productos.listarDelNegocio(negocioA, 10));
        assertThat(jdbc.queryForObject("SELECT pg_backend_pid()::text", String.class)).as("misma conexion fisica").isEqualTo(antes);
        assertThat(negocioActivoVisto()).isEmpty();
        assertThat(productosDeVerdadVistosSinContexto()).isZero();

        assertThatThrownBy(() -> transaccion.ejecutarEnNegocio(negocioB, () -> {
            throw new IllegalStateException("falla a mitad");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject("SELECT pg_backend_pid()::text", String.class)).isEqualTo(antes);
        assertThat(negocioActivoVisto()).isEmpty();
        assertThat(productosDeVerdadVistosSinContexto()).isZero();
    }

    private Long productosDeVerdadVistosSinContexto() {
        return jdbc.queryForObject("SELECT count(*) FROM catalogo.producto", Long.class);
    }

    @Test
    void dos_peticiones_seguidas_de_negocios_distintos_en_la_misma_conexion_no_se_contaminan() {
        for (int i = 0; i < 20; i++) {
            UUID negocio = i % 2 == 0 ? negocioA : negocioB;
            String esperado = i % 2 == 0 ? "de A" : "de B";
            assertThat(transaccion.ejecutarEnNegocio(negocio, () -> productos.listarDelNegocio(negocio, 10).stream().map(Producto::nombre).toList()))
                    .containsExactly(esperado);
        }
    }

    @Test
    void no_se_puede_fijar_el_negocio_dentro_de_otra_transaccion() {
        assertThatThrownBy(() -> transaccion.ejecutar(() -> transaccion.ejecutarEnNegocio(negocioA, () -> "x")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void los_repositorios_se_niegan_a_consultar_sin_la_transaccion_de_negocio() {
        assertThatThrownBy(() -> productos.listarDelNegocio(negocioA, 10)).isInstanceOf(IllegalTransactionStateException.class);
        assertThatThrownBy(() -> negocios.existe(negocioA)).isInstanceOf(IllegalTransactionStateException.class);
        assertThatThrownBy(() -> productos.guardar(ProductosDePrueba.borrador(UUID.randomUUID(), negocioA, "Sin contexto", Instant.now())))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Autowired
    mx.rutaluvianos.catalogo.application.port.salida.RegistroDeAuditoria auditoria;

    @Test
    void la_auditoria_tambien_se_niega_a_escribir_fuera_de_una_transaccion_que_la_envuelva() {
        mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria evento = mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria
                .nuevo("ACCION", "entidad", mx.rutaluvianos.catalogo.domain.estado.ResultadoDeAuditoria.OK,
                        mx.rutaluvianos.catalogo.domain.estado.OrigenDeAuditoria.WEB, Instant.now());
        assertThatThrownBy(() -> auditoria.registrar(evento)).isInstanceOf(IllegalTransactionStateException.class);
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.auditoria WHERE accion = 'ACCION'")).isZero();
    }

    @Test
    void guardar_un_producto_de_otro_negocio_dentro_de_la_transaccion_lo_impide_la_base() {
        Producto colado = ProductosDePrueba.borrador(UUID.randomUUID(), negocioB, "Colado", Instant.now());
        assertThatThrownBy(() -> transaccion.ejecutarEnNegocio(negocioA, () -> {
            productos.guardar(colado);
            return null;
        })).isInstanceOf(RuntimeException.class);
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.producto WHERE nombre = 'Colado'")).isZero();
    }
}
