package mx.rutaluvianos.catalogo.persistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.soporte.DatosDeBusqueda;
import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;

/**
 * RV23 y RV24 (docs/94) con el rol de la aplicación (sin BYPASSRLS) y SQL directo, sin pasar por código de la aplicación:
 * {@code reserva_stock} solo se ve y se escribe con la marca de servicio, ni la persona dueña de otro negocio ni el admin ni la
 * lectura pública la ven, y las reservas no se borran ni se reescriben (solo cambian de estado, de ACTIVA a CONSUMIDA o LIBERADA).
 */
class ReservasRlsTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final DatosDeBusqueda DATOS = new DatosDeBusqueda(BASE);

    private record Mundo(UUID negocio, UUID otroNegocio, UUID producto, UUID articulo, UUID reserva) {
    }

    private static String insertar(UUID id, UUID reserva, UUID articulo, UUID negocio, String estado) {
        return """
                INSERT INTO catalogo.reserva_stock (id, reserva_id, articulo_id, negocio_id, pedido_id, cantidad, expira_en, estado, servicio,
                    creado_en, actualizado_en)
                VALUES ('%s', '%s', '%s', '%s', gen_random_uuid(), 1, now() + interval '15 minutes', '%s', 'pedidos', now(), now())
                """.formatted(id, reserva, articulo, negocio, estado);
    }

    private static Mundo mundo() {
        UUID negocio = DATOS.negocioActivo("Rls reservas %s".formatted(UUID.randomUUID()));
        UUID otro = DATOS.negocioActivo("Otro %s".formatted(UUID.randomUUID()));
        UUID producto = DATOS.producto(negocio, "Producto", null, "ACTIVO", DATOS.categoriaSembrada(), Instant.now());
        UUID articulo = DATOS.articulo(negocio, producto, "Pieza", "5.00", 10, 0);
        UUID reserva = UUID.randomUUID();
        EscenarioDeApi.ejecutar(BASE, insertar(UUID.randomUUID(), reserva, articulo, negocio, "ACTIVA"));
        return new Mundo(negocio, otro, producto, articulo, reserva);
    }

    /** Una conexión del rol de la aplicación con las marcas dadas (nombre, valor, ...) en una transacción. */
    private static Connection aplicacion(String... marcas) throws SQLException {
        Connection c = PostgresDePrueba.aplicacion(BASE);
        c.setAutoCommit(false);
        try (Statement s = c.createStatement()) {
            for (int i = 0; i < marcas.length; i += 2) {
                s.execute("SELECT set_config('%s', '%s', true)".formatted(marcas[i], marcas[i + 1]));
            }
        }
        return c;
    }

    private static long contar(Connection c, String donde) throws SQLException {
        try (Statement s = c.createStatement(); ResultSet r = s.executeQuery("SELECT count(*) FROM catalogo.reserva_stock WHERE " + donde)) {
            r.next();
            return r.getLong(1);
        }
    }

    private static String estadoSql(Throwable e) {
        return ((SQLException) e).getSQLState();
    }

    // ------------------------------------------------------------------ RV23

    @Test
    void rv23_sin_la_marca_de_servicio_el_rol_de_la_aplicacion_no_ve_ni_escribe_reservas_aunque_sea_dueno_admin_o_publico() throws Exception {
        Mundo m = mundo();
        List<String[]> contextos = List.of(new String[] {}, new String[] {"app.negocio_id", m.negocio().toString()},
                new String[] {"app.negocio_id", m.otroNegocio().toString()}, new String[] {"app.dueno_id", UUID.randomUUID().toString()},
                new String[] {"app.admin", "true"}, new String[] {"app.publico", "true"}, new String[] {"app.servicio", "false"},
                new String[] {"app.servicio", ""}, new String[] {"app.servicio", "TRUE"});
        for (String[] marcas : contextos) {
            try (Connection c = aplicacion(marcas); Statement s = c.createStatement()) {
                String contexto = String.join("=", marcas);
                assertThat(contar(c, "true")).as("no ve ninguna fila con %s", contexto).isZero();
                assertThat(s.executeUpdate("UPDATE catalogo.reserva_stock SET estado = 'LIBERADA' WHERE reserva_id = '%s'".formatted(m.reserva())))
                        .as("no actualiza nada con %s", contexto).isZero();
                assertThatThrownBy(() -> s.execute(insertar(UUID.randomUUID(), UUID.randomUUID(), m.articulo(), m.negocio(), "ACTIVA")))
                        .as("no inserta con %s", contexto).isInstanceOf(SQLException.class)
                        .satisfies(e -> assertThat(estadoSql(e)).isEqualTo("42501"));
            }
        }
        assertThat(EscenarioDeApi.textos(BASE, "SELECT DISTINCT estado FROM catalogo.reserva_stock WHERE reserva_id = '%s'".formatted(m.reserva())))
                .containsExactly("ACTIVA");
    }

    @Test
    void rv23_con_la_marca_de_servicio_si_ve_y_escribe_pero_no_puede_tocar_lo_que_no_es_suyo() throws Exception {
        Mundo m = mundo();
        try (Connection c = aplicacion("app.servicio", "true"); Statement s = c.createStatement()) {
            assertThat(contar(c, "reserva_id = '%s'".formatted(m.reserva()))).isEqualTo(1);
            assertThat(s.executeUpdate("UPDATE catalogo.reserva_stock SET estado = 'LIBERADA' WHERE reserva_id = '%s'".formatted(m.reserva())))
                    .isEqualTo(1);
            s.execute(insertar(UUID.randomUUID(), UUID.randomUUID(), m.articulo(), m.negocio(), "ACTIVA"));
            // El modo servicio no abre la escritura del negocio.
            assertThat(s.executeUpdate("UPDATE catalogo.negocio SET descripcion = 'x'")).isZero();
            c.rollback();
        }
        // Ni la creación de productos (solo hay políticas de lectura y de actualización para el servicio).
        try (Connection c = aplicacion("app.servicio", "true"); Statement s = c.createStatement()) {
            assertThatThrownBy(() -> s.execute("INSERT INTO catalogo.producto (id, negocio_id, nombre, creado_en) VALUES (gen_random_uuid(), '%s', 'Nuevo', now())"
                    .formatted(m.negocio()))).isInstanceOf(SQLException.class).satisfies(e -> assertThat(estadoSql(e)).isEqualTo("42501"));
        }
        try (Connection c = aplicacion("app.servicio", "true"); Statement s = c.createStatement()) {
            assertThatThrownBy(() -> s.execute("DELETE FROM catalogo.articulo")).isInstanceOf(SQLException.class)
                    .satisfies(e -> assertThat(estadoSql(e)).isEqualTo("42501"));
        }
    }

    @Test
    void rv23_la_marca_de_servicio_no_se_hereda_a_otra_transaccion() throws Exception {
        Mundo m = mundo();
        try (Connection c = aplicacion("app.servicio", "true")) {
            assertThat(contar(c, "true")).isPositive();
            c.commit();
            assertThat(contar(c, "true")).as("la marca era solo de esa transacción").isZero();
        }
    }

    // ------------------------------------------------------------------ RV24

    @Test
    void rv24_la_aplicacion_no_borra_ni_reescribe_reservas_solo_cambian_de_estado() throws Exception {
        Mundo m = mundo();
        for (String sql : List.of("DELETE FROM catalogo.reserva_stock", "TRUNCATE catalogo.reserva_stock",
                "UPDATE catalogo.reserva_stock SET cantidad = 99", "UPDATE catalogo.reserva_stock SET expira_en = now() + interval '1 day'",
                "UPDATE catalogo.reserva_stock SET articulo_id = gen_random_uuid()", "UPDATE catalogo.reserva_stock SET pedido_id = gen_random_uuid()",
                "UPDATE catalogo.reserva_stock SET negocio_id = '%s'".formatted(m.otroNegocio()), "UPDATE catalogo.reserva_stock SET servicio = 'otro'",
                "UPDATE catalogo.reserva_stock SET creado_en = now()", "UPDATE catalogo.reserva_stock SET reserva_id = gen_random_uuid()",
                "UPDATE catalogo.reserva_stock SET id = gen_random_uuid()")) {
            try (Connection c = aplicacion("app.servicio", "true"); Statement s = c.createStatement()) {
                assertThatThrownBy(() -> s.execute(sql)).as(sql).isInstanceOf(SQLException.class)
                        .satisfies(e -> assertThat(estadoSql(e)).isEqualTo("42501"));
            }
        }
        // Ni siquiera el dueño de la tabla o un superusuario las reescribe: lo impide el disparador.
        for (String sql : List.of("UPDATE catalogo.reserva_stock SET cantidad = 99 WHERE reserva_id = '%s'".formatted(m.reserva()),
                "UPDATE catalogo.reserva_stock SET expira_en = expira_en + interval '1 day' WHERE reserva_id = '%s'".formatted(m.reserva()),
                "UPDATE catalogo.reserva_stock SET pedido_id = gen_random_uuid() WHERE reserva_id = '%s'".formatted(m.reserva()))) {
            assertThatThrownBy(() -> EscenarioDeApi.ejecutar(BASE, sql)).as(sql).hasMessageContaining("Una reserva solo cambia de estado");
        }
        assertThat(EscenarioDeApi.contar(BASE, "SELECT count(*) FROM catalogo.reserva_stock WHERE reserva_id = '%s' AND cantidad = 1"
                .formatted(m.reserva()))).isEqualTo(1);
    }

    @Test
    void rv24_las_transiciones_de_estado_solo_van_de_activa_a_consumida_o_liberada() throws Exception {
        Mundo m = mundo();
        UUID consumida = UUID.randomUUID();
        UUID liberada = UUID.randomUUID();
        EscenarioDeApi.ejecutar(BASE, insertar(UUID.randomUUID(), consumida, m.articulo(), m.negocio(), "ACTIVA"),
                insertar(UUID.randomUUID(), liberada, m.articulo(), m.negocio(), "ACTIVA"),
                "UPDATE catalogo.reserva_stock SET estado = 'CONSUMIDA' WHERE reserva_id = '%s'".formatted(consumida),
                "UPDATE catalogo.reserva_stock SET estado = 'LIBERADA' WHERE reserva_id = '%s'".formatted(liberada));
        for (String sql : List.of(
                "UPDATE catalogo.reserva_stock SET estado = 'ACTIVA' WHERE reserva_id = '%s'".formatted(consumida),
                "UPDATE catalogo.reserva_stock SET estado = 'LIBERADA' WHERE reserva_id = '%s'".formatted(consumida),
                "UPDATE catalogo.reserva_stock SET estado = 'ACTIVA' WHERE reserva_id = '%s'".formatted(liberada),
                "UPDATE catalogo.reserva_stock SET estado = 'CONSUMIDA' WHERE reserva_id = '%s'".formatted(liberada),
                "UPDATE catalogo.reserva_stock SET estado = 'ACTIVA' WHERE reserva_id = '%s'".formatted(m.reserva()))) {
            try (Connection c = aplicacion("app.servicio", "true"); Statement s = c.createStatement()) {
                assertThatThrownBy(() -> s.execute(sql)).as(sql).isInstanceOf(SQLException.class)
                        .satisfies(e -> assertThat(estadoSql(e)).isEqualTo("23514"));
            }
        }
        try (Connection c = aplicacion("app.servicio", "true"); Statement s = c.createStatement()) {
            assertThatThrownBy(() -> s.execute("UPDATE catalogo.reserva_stock SET estado = 'OTRA' WHERE reserva_id = '%s'".formatted(m.reserva())))
                    .isInstanceOf(SQLException.class).satisfies(e -> assertThat(estadoSql(e)).isEqualTo("23514"));
        }
        try (Connection c = aplicacion("app.servicio", "true"); Statement s = c.createStatement()) {
            assertThat(s.executeUpdate("UPDATE catalogo.reserva_stock SET estado = 'CONSUMIDA', actualizado_en = now() WHERE reserva_id = '%s'"
                    .formatted(m.reserva()))).isEqualTo(1);
            c.commit();
        }
        for (String estado : List.of("CONSUMIDA", "LIBERADA")) {
            try (Connection c = aplicacion("app.servicio", "true"); Statement s = c.createStatement()) {
                assertThatThrownBy(() -> s.execute(insertar(UUID.randomUUID(), UUID.randomUUID(), m.articulo(), m.negocio(), estado)))
                        .as("nace ACTIVA, no %s", estado).isInstanceOf(SQLException.class)
                        .satisfies(e -> assertThat(estadoSql(e)).isEqualTo("23514"));
            }
        }
    }

    @Test
    void rv24_una_reserva_no_puede_apuntar_a_un_articulo_de_otro_negocio_ni_repetir_pedido_y_articulo_ni_tener_cantidad_cero() throws Exception {
        Mundo m = mundo();
        UUID pedido = UUID.randomUUID();
        String base = """
                INSERT INTO catalogo.reserva_stock (id, reserva_id, articulo_id, negocio_id, pedido_id, cantidad, expira_en, estado, servicio,
                    creado_en, actualizado_en)
                VALUES (gen_random_uuid(), gen_random_uuid(), '%s', '%s', '%s', %s, now() + interval '15 minutes', 'ACTIVA', 'pedidos', now(), now())
                """;
        try (Connection c = aplicacion("app.servicio", "true"); Statement s = c.createStatement()) {
            assertThatThrownBy(() -> s.execute(base.formatted(m.articulo(), m.otroNegocio(), pedido, 1))).as("negocio ajeno")
                    .isInstanceOf(SQLException.class).satisfies(e -> assertThat(estadoSql(e)).isEqualTo("23503"));
        }
        for (String cantidad : List.of("0", "-3")) {
            try (Connection c = aplicacion("app.servicio", "true"); Statement s = c.createStatement()) {
                assertThatThrownBy(() -> s.execute(base.formatted(m.articulo(), m.negocio(), pedido, cantidad))).as("cantidad " + cantidad)
                        .isInstanceOf(SQLException.class).satisfies(e -> assertThat(estadoSql(e)).isEqualTo("23514"));
            }
        }
        try (Connection c = aplicacion("app.servicio", "true"); Statement s = c.createStatement()) {
            s.execute(base.formatted(m.articulo(), m.negocio(), pedido, 1));
            assertThatThrownBy(() -> s.execute(base.formatted(m.articulo(), m.negocio(), pedido, 1))).as("pedido y artículo repetidos")
                    .isInstanceOf(SQLException.class).satisfies(e -> assertThat(estadoSql(e)).isEqualTo("23505"));
        }
    }
}
