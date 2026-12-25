package mx.rutaluvianos.catalogo.adapter.in.rest.reservas;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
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

import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.catalogo.soporte.ClienteInterno;
import mx.rutaluvianos.catalogo.soporte.DatosDeBusqueda;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;

/**
 * RV23: la marca {@code app.servicio} vive solo dentro de la transacción ({@code set_config(..., true)}). Con un pool de 3 conexiones
 * y varias llamadas internas, las 3 conexiones del pool tienen que quedar sin la marca; una marca «pegada» a la conexión dejaría el
 * modo servicio abierto para la siguiente petición que la reciba.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ReservasPoolTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final TokensDePrueba.Par PAR = TokensDePrueba.nuevoPar();
    private static final DatosDeBusqueda DATOS = new DatosDeBusqueda(BASE);

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        IDENTIDAD.publicar(PAR);
        registro.add("rutaluvianos.jwt.jwks-url", IDENTIDAD::url);
        registro.add("spring.datasource.hikari.maximum-pool-size", () -> "3");
    }

    @AfterAll
    static void apagar() {
        IDENTIDAD.close();
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @Autowired
    DataSource pool;

    @Test
    void rv23_la_marca_de_servicio_no_sobrevive_a_la_transaccion_en_ninguna_conexion_del_pool() throws Exception {
        ClienteInterno cliente = new ClienteInterno(mvc, json, PAR);
        UUID negocio = DATOS.negocioActivo("Pool %s".formatted(UUID.randomUUID()));
        UUID producto = DATOS.producto(negocio, "Producto", null, "ACTIVO", DATOS.categoriaSembrada(), Instant.now());
        UUID articulo = DATOS.articulo(negocio, producto, "Pieza", "5.00", 10, 0);
        for (int i = 0; i < 6; i++) {
            assertThat(cliente.reservar(UUID.randomUUID(), articulo, 1).getResponse().getStatus()).isEqualTo(201);
        }
        List<Connection> conexiones = new ArrayList<>();
        try {
            for (int i = 0; i < 3; i++) {
                conexiones.add(pool.getConnection());
            }
            for (Connection conexion : conexiones) {
                try (Statement s = conexion.createStatement();
                        ResultSet r = s.executeQuery("SELECT coalesce(current_setting('app.servicio', true), '')")) {
                    r.next();
                    assertThat(r.getString(1)).as("app.servicio en una conexion del pool").isEmpty();
                }
            }
        } finally {
            for (Connection conexion : conexiones) {
                conexion.close();
            }
        }
    }
}
