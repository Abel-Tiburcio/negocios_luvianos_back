package mx.rutaluvianos.catalogo.persistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.soporte.DatosDeBusqueda;
import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;

/**
 * B22 (docs/93): con el rol de la aplicación y SQL directo (sin pasar por código de la aplicación), la marca de lectura pública
 * deja ver solo lo publicado de producto, artículo, foto, valor de atributo y sucursal; sin la marca, o con la de OTRO negocio,
 * no se ve ninguna fila ajena; y la marca no sirve para escribir.
 */
class BusquedaRlsTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final DatosDeBusqueda DATOS = new DatosDeBusqueda(BASE);
    private static final String[] TABLAS = {"producto", "articulo", "imagen_producto", "valor_atributo", "sucursal"};

    private record Mundo(UUID visible, UUID otroNegocio, UUID suspendido, UUID productoVisible, UUID productoBorrador, UUID productoDeSuspendido,
            UUID articuloVisible) {
    }

    private static Mundo mundo() {
        UUID categoria = DATOS.categoria("Rls %s".formatted(UUID.randomUUID()), null);
        UUID atributo = DATOS.atributo(categoria, "Color", "PRODUCTO", true);
        UUID visible = DATOS.negocioActivo("Visible");
        UUID otro = DATOS.negocioActivo("Otro");
        UUID suspendido = DATOS.negocio("Suspendido", "SUSPENDIDO");
        UUID pVisible = DATOS.producto(visible, "Publico", null, "ACTIVO", categoria, Instant.now());
        UUID aVisible = DATOS.articulo(visible, pVisible, "Pieza", "5.00", 1, 0);
        DATOS.foto(visible, pVisible, 1, true);
        DATOS.valor(visible, pVisible, null, atributo, "Rojo");
        DATOS.valor(visible, null, aVisible, atributo, "Grande");
        DATOS.sucursal(visible, UUID.randomUUID(), true);
        DATOS.sucursal(DATOS.negocioActivo("Con sucursal inactiva"), UUID.randomUUID(), false);
        UUID pBorrador = DATOS.producto(visible, "Borrador", null, "BORRADOR", categoria, Instant.now());
        UUID aBorrador = DATOS.articulo(visible, pBorrador, "Pieza", "5.00", 1, 0);
        DATOS.foto(visible, pBorrador, 1, true);
        DATOS.valor(visible, pBorrador, null, atributo, "Oculto");
        DATOS.valor(visible, null, aBorrador, atributo, "Oculto 2");
        UUID pOtro = DATOS.producto(otro, "De otro", null, "ACTIVO", categoria, Instant.now());
        DATOS.articulo(otro, pOtro, "Pieza", "5.00", 1, 0);
        DATOS.sucursal(otro, UUID.randomUUID(), true);
        UUID pSuspendido = DATOS.producto(suspendido, "Suspendido", null, "ACTIVO", categoria, Instant.now());
        UUID aSuspendido = DATOS.articulo(suspendido, pSuspendido, "Pieza", "5.00", 1, 0);
        DATOS.foto(suspendido, pSuspendido, 1, true);
        DATOS.valor(suspendido, pSuspendido, null, atributo, "Suspendido");
        DATOS.valor(suspendido, null, aSuspendido, atributo, "Suspendido 2");
        DATOS.sucursal(suspendido, UUID.randomUUID(), true);
        return new Mundo(visible, otro, suspendido, pVisible, pBorrador, pSuspendido, aVisible);
    }

    private static long contar(Statement s, String tabla, String donde) throws SQLException {
        try (ResultSet r = s.executeQuery("SELECT count(*) FROM catalogo.%s WHERE %s".formatted(tabla, donde))) {
            r.next();
            return r.getLong(1);
        }
    }

    private static String ids(Mundo m, String negocio) {
        return "negocio_id IN ('%s')".formatted(negocio);
    }

    @Test
    void b22_con_la_marca_publica_solo_se_ve_lo_publicado() throws Exception {
        Mundo m = mundo();
        try (Connection c = PostgresDePrueba.aplicacion(BASE)) {
            c.setAutoCommit(false);
            try (Statement s = c.createStatement()) {
                s.execute("SELECT set_config('app.publico', 'true', true)");
                // Producto y artículo: solo los publicados (los del suspendido y el borrador no).
                assertThat(contar(s, "producto", "negocio_id = '%s'".formatted(m.visible))).isEqualTo(1);
                assertThat(contar(s, "producto", "id = '%s'".formatted(m.productoBorrador))).isZero();
                assertThat(contar(s, "producto", "negocio_id = '%s'".formatted(m.suspendido))).isZero();
                assertThat(contar(s, "articulo", "negocio_id = '%s'".formatted(m.visible))).isEqualTo(1);
                assertThat(contar(s, "articulo", "negocio_id = '%s'".formatted(m.suspendido))).isZero();
                assertThat(contar(s, "imagen_producto", "negocio_id = '%s'".formatted(m.visible))).isEqualTo(1);
                assertThat(contar(s, "imagen_producto", "negocio_id = '%s'".formatted(m.suspendido))).isZero();
                // Valor de atributo: el del producto público y el de su artículo; ni el del borrador ni el del suspendido.
                assertThat(contar(s, "valor_atributo", "negocio_id = '%s'".formatted(m.visible))).isEqualTo(2);
                assertThat(contar(s, "valor_atributo", "valor LIKE 'Oculto%'")).isZero();
                assertThat(contar(s, "valor_atributo", "negocio_id = '%s'".formatted(m.suspendido))).isZero();
                // Sucursal: solo la ACTIVA de un negocio ACTIVO.
                assertThat(contar(s, "sucursal", "negocio_id = '%s'".formatted(m.visible))).isEqualTo(1);
                assertThat(contar(s, "sucursal", "negocio_id = '%s'".formatted(m.suspendido))).isZero();
                assertThat(contar(s, "sucursal", "NOT activa")).isZero();
            }
            c.rollback();
        }
    }

    @Test
    void b22_sin_marca_o_con_la_de_otro_negocio_no_se_ve_ninguna_fila_ajena() throws Exception {
        Mundo m = mundo();
        try (Connection c = PostgresDePrueba.aplicacion(BASE)) {
            c.setAutoCommit(false);
            try (Statement s = c.createStatement()) {
                for (String tabla : TABLAS) {
                    assertThat(contar(s, tabla, "true")).as("sin ninguna marca, %s", tabla).isZero();
                }
                // La marca de OTRO negocio no abre lo del negocio visible (ni lo del suspendido).
                s.execute("SELECT set_config('app.negocio_id', '%s', true)".formatted(m.otroNegocio));
                for (String tabla : TABLAS) {
                    assertThat(contar(s, tabla, ids(m, m.visible.toString()))).as("negocio ajeno, %s", tabla).isZero();
                    assertThat(contar(s, tabla, ids(m, m.suspendido.toString()))).as("suspendido ajeno, %s", tabla).isZero();
                }
                assertThat(contar(s, "producto", "negocio_id = '%s'".formatted(m.otroNegocio))).as("lo propio sí").isEqualTo(1);
                // Una marca pública que no es exactamente 'true' no abre nada.
                s.execute("SELECT set_config('app.negocio_id', '', true)");
                for (String valor : new String[] {"TRUE", "1", "on", " true", "true ", "yes", ""}) {
                    s.execute("SELECT set_config('app.publico', '%s', true)".formatted(valor));
                    for (String tabla : TABLAS) {
                        assertThat(contar(s, tabla, "true")).as("marca [%s], %s", valor, tabla).isZero();
                    }
                }
            }
            c.rollback();
        }
    }

    @Test
    void b22_la_marca_publica_no_deja_escribir_en_ninguna_de_las_cinco_tablas() throws Exception {
        Mundo m = mundo();
        String[] escrituras = {
                "UPDATE catalogo.producto SET nombre = 'Hackeado' WHERE id = '%s'".formatted(m.productoVisible),
                "UPDATE catalogo.articulo SET precio_lista = 0 WHERE id = '%s'".formatted(m.articuloVisible),
                "DELETE FROM catalogo.valor_atributo WHERE negocio_id = '%s'".formatted(m.visible),
                "DELETE FROM catalogo.sucursal WHERE negocio_id = '%s'".formatted(m.visible),
                "DELETE FROM catalogo.imagen_producto WHERE negocio_id = '%s'".formatted(m.visible)};
        for (String sentencia : escrituras) {
            try (Connection c = PostgresDePrueba.aplicacion(BASE); Statement s = c.createStatement()) {
                c.setAutoCommit(false);
                s.execute("SELECT set_config('app.publico', 'true', true)");
                int filas;
                try {
                    filas = s.executeUpdate(sentencia);
                } catch (SQLException e) {
                    filas = 0;
                }
                assertThat(filas).as(sentencia).isZero();
                c.rollback();
            }
        }
        assertThatThrownBy(() -> {
            try (Connection c = PostgresDePrueba.aplicacion(BASE); Statement s = c.createStatement()) {
                c.setAutoCommit(false);
                s.execute("SELECT set_config('app.publico', 'true', true)");
                s.execute("""
                        INSERT INTO catalogo.sucursal (id, negocio_id, direccion, lat, lng, activa, creado_en, actualizado_en)
                        VALUES (gen_random_uuid(), '%s', 'x', 1, 1, true, now(), now())
                        """.formatted(m.visible));
            }
        }).isInstanceOf(SQLException.class);
        assertThat(EscenarioDeApi.textos(BASE, "SELECT nombre FROM catalogo.producto WHERE id = '%s'".formatted(m.productoVisible))).containsExactly("Publico");
    }
}
