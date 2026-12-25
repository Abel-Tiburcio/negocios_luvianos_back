package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.UUID;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.ImagenesDePrueba;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;

/**
 * Revisión H1: la marca de lectura pública ({@code app.publico}) vive SOLO en la transacción de la ficha pública. Con un pool de UNA
 * conexión, después de pedir la ficha pública de un producto del negocio B, la misma conexión atiende una transacción del negocio A
 * y no ve ni artículos ni fotos de B.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ImagenesFugaPublicaApiTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final TokensDePrueba.Par PAR = TokensDePrueba.nuevoPar();
    private static final Path CARPETA = carpeta();

    private static Path carpeta() {
        try {
            return Files.createTempDirectory("fotos-fuga-");
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        IDENTIDAD.publicar(PAR);
        registro.add("rutaluvianos.jwt.jwks-url", IDENTIDAD::url);
        registro.add("rutaluvianos.imagenes.carpeta", CARPETA::toString);
        registro.add("spring.datasource.hikari.maximum-pool-size", () -> "1");
        registro.add("spring.datasource.hikari.minimum-idle", () -> "1");
    }

    @AfterAll
    static void apagar() {
        ImagenesDePrueba.borrarRecursivo(CARPETA);
        IDENTIDAD.close();
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    DataSource fuente;

    private static String insertarProductoPublicado(UUID negocio, UUID producto, UUID articulo, UUID foto) {
        EscenarioDeApi.ejecutar(BASE, "SET session_replication_role = replica", """
                INSERT INTO catalogo.producto (id, negocio_id, nombre, estado, peso_kg, alto_cm, ancho_cm, largo_cm, categoria_id, creado_en)
                VALUES ('%s', '%s', 'P', 'ACTIVO', 1, 1, 1, 1, (SELECT id FROM catalogo.categoria WHERE nombre = 'Abarrotes'), now())
                """.formatted(producto, negocio), """
                INSERT INTO catalogo.articulo (id, negocio_id, producto_id, sku, sku_clave, nombre_articulo, precio_lista, stock, stock_reservado, unidad_venta, creado_en, actualizado_en)
                VALUES ('%s', '%s', '%s', 'S-%s', 's-%s', 'A', 10, 5, 0, 'pieza', now(), now())
                """.formatted(articulo, negocio, producto, articulo.toString().substring(0, 6), articulo.toString().substring(0, 6)), """
                INSERT INTO catalogo.imagen_producto (id, negocio_id, producto_id, orden, principal, ruta_200, ruta_600, ruta_1200, bytes_200, bytes_600, bytes_1200, creado_en, actualizado_en)
                VALUES ('%1$s', '%2$s', '%3$s', 1, true, '%2$s/%1$s_200.webp', '%2$s/%1$s_600.webp', '%2$s/%1$s_1200.webp', 1, 1, 1, now(), now())
                """.formatted(foto, negocio, producto));
        return producto.toString();
    }

    @Test
    void h1_tras_la_ficha_publica_la_misma_conexion_no_deja_ver_articulos_ni_fotos_de_otro_negocio() throws Exception {
        UUID a = EscenarioDeApi.crearNegocioActivo(BASE, "Negocio A");
        UUID b = EscenarioDeApi.crearNegocioActivo(BASE, "Negocio B");
        UUID productoB = UUID.randomUUID();
        insertarProductoPublicado(b, productoB, UUID.randomUUID(), UUID.randomUUID());
        // La ficha pública de B funciona (y por tanto SÍ puso la marca dentro de su transacción).
        assertThat(mvc.perform(get("/v1/catalogo/productos/%s".formatted(productoB))).andReturn().getResponse().getStatus()).isEqualTo(200);
        // La MISMA conexión (pool de 1) atiende ahora una transacción del negocio A.
        try (Connection c = fuente.getConnection()) {
            c.setAutoCommit(false);
            try (Statement s = c.createStatement()) {
                s.execute("SELECT set_config('app.negocio_id', '%s', true)".formatted(a));
                assertThat(valor(s, "SELECT coalesce(current_setting('app.publico', true), '')")).as("la marca no se quedó pegada").isEmpty();
                assertThat(valor(s, "SELECT count(*) FROM catalogo.articulo WHERE negocio_id = '%s'".formatted(b))).isEqualTo("0");
                assertThat(valor(s, "SELECT count(*) FROM catalogo.imagen_producto WHERE negocio_id = '%s'".formatted(b))).isEqualTo("0");
                assertThat(valor(s, "SELECT count(*) FROM catalogo.producto WHERE negocio_id = '%s'".formatted(b))).isEqualTo("0");
                assertThat(valor(s, "SELECT count(*) FROM catalogo.articulo")).isEqualTo("0");
                assertThat(valor(s, "SELECT count(*) FROM catalogo.imagen_producto")).isEqualTo("0");
            }
            c.rollback();
        }
        // Y sin ninguna transacción de negocio (conexión recién devuelta al pool) tampoco se ve nada.
        try (Connection c = fuente.getConnection(); Statement s = c.createStatement()) {
            assertThat(valor(s, "SELECT count(*) FROM catalogo.imagen_producto")).isEqualTo("0");
            assertThat(valor(s, "SELECT count(*) FROM catalogo.articulo")).isEqualTo("0");
        }
    }

    private static String valor(Statement s, String sql) throws java.sql.SQLException {
        try (ResultSet r = s.executeQuery(sql)) {
            r.next();
            return r.getString(1);
        }
    }
}
