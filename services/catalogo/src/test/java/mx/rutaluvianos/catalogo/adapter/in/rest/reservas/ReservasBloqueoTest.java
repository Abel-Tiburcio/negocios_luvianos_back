package mx.rutaluvianos.catalogo.adapter.in.rest.reservas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.catalogo.application.port.salida.InventarioDeReservas;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioReservas;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDeServicio;
import mx.rutaluvianos.catalogo.domain.error.StockInsuficiente;
import mx.rutaluvianos.catalogo.soporte.ClienteInterno;
import mx.rutaluvianos.catalogo.soporte.DatosDeBusqueda;
import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;

/**
 * El orden fijo de los candados y las condiciones que viven en el SQL (docs/94 RV3, RV7, RV10), probados en la capa de persistencia
 * y con la base real. Cada prueba falla si se rompe su regla aunque las otras capas la sigan protegiendo:
 *
 * <ul>
 *   <li>El orden de los candados lo decide el {@code ORDER BY id} de la consulta (no el orden en que llegan los ids ni el orden físico
 *       de la tabla). Los ids se siembran en orden DESCENDENTE para que el orden físico sea el contrario. PostgreSQL ordena un uuid por
 *       sus bytes, que coincide con el orden de su texto hexadecimal en minúsculas; por eso aquí se ordena con {@code toString()} y
 *       no con {@code UUID.compareTo} (que compara con signo).</li>
 *   <li>Dos consumos de reservas cuyos artículos son de los mismos dos productos, en orden cruzado, no se interbloquean: los
 *       productos se bloquean también en orden.</li>
 *   <li>Apartar y la caducidad llevan su condición dentro del {@code UPDATE}/{@code SELECT}, no solo en el dominio.</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
class ReservasBloqueoTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();
    private static final TokensDePrueba.Par PAR = TokensDePrueba.nuevoPar();
    private static final DatosDeBusqueda DATOS = new DatosDeBusqueda(BASE);

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        IDENTIDAD.publicar(PAR);
        registro.add("rutaluvianos.jwt.jwks-url", IDENTIDAD::url);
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
    TransaccionDeServicio transaccion;

    @Autowired
    InventarioDeReservas inventario;

    @Autowired
    RepositorioReservas reservas;

    private static List<UUID> idsDescendentes(int cuantos) {
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < cuantos; i++) {
            ids.add(UUID.randomUUID());
        }
        ids.sort(Comparator.comparing(UUID::toString).reversed());
        return ids;
    }

    private static void sembrarProducto(UUID negocio, UUID producto, String nombre) {
        EscenarioDeApi.ejecutar(BASE, "SET session_replication_role = replica", """
                INSERT INTO catalogo.producto (id, negocio_id, nombre, estado, peso_kg, alto_cm, ancho_cm, largo_cm, categoria_id, creado_en)
                VALUES ('%s','%s','%s','ACTIVO',1,1,1,1,'%s',now())
                """.formatted(producto, negocio, nombre, DATOS.categoriaSembrada()));
    }

    private static void sembrarArticulo(UUID negocio, UUID producto, UUID articulo, String sku, int stock) {
        EscenarioDeApi.ejecutar(BASE, "SET session_replication_role = replica", """
                INSERT INTO catalogo.articulo (id, negocio_id, producto_id, sku, sku_clave, nombre_articulo, precio_lista, costo, stock,
                    stock_reservado, unidad_venta, creado_en, actualizado_en)
                VALUES ('%s','%s','%s','%s','%s','A',1,1,%d,0,'pieza',now(),now())
                """.formatted(articulo, negocio, producto, sku, sku.toLowerCase(), stock));
    }

    /** Dos productos y dos artículos, cada uno con su id en orden descendente según se siembran. */
    private record Escena(UUID negocio, List<UUID> productos, List<UUID> articulos) {
    }

    private static Escena escena() {
        UUID negocio = DATOS.negocioActivo("Orden %s".formatted(UUID.randomUUID()));
        List<UUID> productos = idsDescendentes(2);
        List<UUID> articulos = idsDescendentes(2);
        for (int i = 0; i < 2; i++) {
            sembrarProducto(negocio, productos.get(i), "P" + i);
            sembrarArticulo(negocio, productos.get(i), articulos.get(i), "S" + i + articulos.get(i).toString().substring(0, 8), 10);
        }
        return new Escena(negocio, productos, articulos);
    }

    /**
     * Mientras otra conexión tiene tomado el id MAYOR, la llamada ya debe haber tomado el MENOR (orden ascendente). Se mira con
     * {@code FOR UPDATE NOWAIT} desde una tercera conexión: si el menor está tomado, es que la llamada lo pidió primero.
     */
    private void exigirOrdenAscendente(String tabla, List<UUID> idsDescendentes, Runnable llamada) throws Exception {
        UUID mayor = idsDescendentes.getFirst();
        UUID menor = idsDescendentes.get(1);
        boolean menorTomado = false;
        ExecutorService hilo = Executors.newSingleThreadExecutor();
        try (Connection retiene = PostgresDePrueba.superusuario(BASE); Connection mira = PostgresDePrueba.superusuario(BASE)) {
            retiene.setAutoCommit(false);
            try (Statement s = retiene.createStatement()) {
                s.execute("SELECT 1 FROM catalogo.%s WHERE id = '%s' FOR UPDATE".formatted(tabla, mayor));
            }
            Future<?> futuro = hilo.submit(llamada);
            for (int i = 0; i < 50 && !menorTomado; i++) {
                Thread.sleep(100);
                try (Statement s = mira.createStatement()) {
                    s.execute("SELECT 1 FROM catalogo.%s WHERE id = '%s' FOR UPDATE NOWAIT".formatted(tabla, menor));
                } catch (SQLException e) {
                    menorTomado = "55P03".equals(e.getSQLState());
                }
            }
            retiene.rollback();
            futuro.get(30, TimeUnit.SECONDS);
        } finally {
            hilo.shutdownNow();
        }
        assertThat(menorTomado).as("la llamada tiene que pedir primero el id menor de %s (ORDER BY id)".formatted(tabla)).isTrue();
    }

    @Test
    void rv7_los_articulos_se_bloquean_en_orden_ascendente_de_id_sin_importar_el_orden_en_que_llegan() throws Exception {
        Escena e = escena();
        exigirOrdenAscendente("articulo", e.articulos(), () -> transaccion.ejecutarComoServicio(
                () -> inventario.bloquearArticulos(List.of(e.articulos().getFirst(), e.articulos().get(1)))));
    }

    @Test
    void rv7_los_productos_se_bloquean_en_orden_ascendente_de_id_sin_importar_el_orden_en_que_llegan() throws Exception {
        Escena e = escena();
        exigirOrdenAscendente("producto", e.productos(), () -> transaccion.ejecutarComoServicio(() -> {
            inventario.bloquearProductos(List.of(e.productos().getFirst(), e.productos().get(1)));
            return null;
        }));
    }

    @Test
    void rv7_dos_consumos_cruzados_sobre_los_mismos_dos_productos_no_se_interbloquean() throws Exception {
        ClienteInterno cliente = new ClienteInterno(mvc, json, PAR);
        int rondasConError = 0;
        for (int ronda = 0; ronda < 60; ronda++) {
            UUID negocio = DATOS.negocioActivo("Cruce %s".formatted(UUID.randomUUID()));
            UUID p1 = UUID.randomUUID();
            UUID p2 = UUID.randomUUID();
            sembrarProducto(negocio, p1, "P1");
            sembrarProducto(negocio, p2, "P2");
            // a < b < c < d en el orden de PostgreSQL. La reserva 1 toca {a (de p2), b (de p1)}; la 2, {c (de p1), d (de p2)}:
            // cada consumo pide primero un producto distinto, y sin orden fijo de productos se esperan entre sí.
            List<UUID> ids = idsDescendentes(4).reversed();
            sembrarArticulo(negocio, p2, ids.getFirst(), "A%da".formatted(ronda), 50);
            sembrarArticulo(negocio, p1, ids.get(1), "A%db".formatted(ronda), 50);
            sembrarArticulo(negocio, p1, ids.get(2), "A%dc".formatted(ronda), 50);
            sembrarArticulo(negocio, p2, ids.get(3), "A%dd".formatted(ronda), 50);
            String r1 = cliente.idDe(cliente.reservar(cliente.pedidos(), ClienteInterno.cuerpo(UUID.randomUUID(), ids.getFirst(), 1, ids.get(1), 1)));
            String r2 = cliente.idDe(cliente.reservar(cliente.pedidos(), ClienteInterno.cuerpo(UUID.randomUUID(), ids.get(2), 1, ids.get(3), 1)));

            CountDownLatch salida = new CountDownLatch(1);
            ExecutorService hilos = Executors.newFixedThreadPool(2);
            try {
                Future<Integer> f1 = hilos.submit(() -> {
                    salida.await();
                    return cliente.consumir(cliente.pedidos(), r1).getResponse().getStatus();
                });
                Future<Integer> f2 = hilos.submit(() -> {
                    salida.await();
                    return cliente.consumir(cliente.pedidos(), r2).getResponse().getStatus();
                });
                salida.countDown();
                if (f1.get(60, TimeUnit.SECONDS) >= 500 || f2.get(60, TimeUnit.SECONDS) >= 500) {
                    rondasConError++;
                }
            } finally {
                hilos.shutdownNow();
            }
        }
        assertThat(rondasConError).as("rondas con un 500 por interbloqueo de los productos").isZero();
    }

    @Test
    void rv3_apartar_mas_de_lo_disponible_lo_rechaza_el_propio_sql_aunque_el_dominio_no_lo_vea() {
        Escena e = escena();
        UUID articulo = e.articulos().getFirst();
        assertThatThrownBy(() -> transaccion.ejecutarComoServicio(() -> {
            inventario.apartar(articulo, 11, Instant.now());
            return null;
        })).isInstanceOf(StockInsuficiente.class);
        transaccion.ejecutarComoServicio(() -> {
            inventario.apartar(articulo, 8, Instant.now());
            return null;
        });
        assertThatThrownBy(() -> transaccion.ejecutarComoServicio(() -> {
            inventario.apartar(articulo, 3, Instant.now());
            return null;
        })).as("lo disponible es stock menos lo ya reservado: 10 - 8 = 2").isInstanceOf(StockInsuficiente.class);
        assertThat(EscenarioDeApi.textos(BASE, "SELECT stock || '/' || stock_reservado FROM catalogo.articulo WHERE id = '%s'".formatted(articulo)))
                .containsExactly("10/8");
    }

    @Test
    void rv10_la_consulta_de_vencidas_y_el_bloqueo_solo_traen_lo_vencido_y_dejan_la_vigente() {
        Escena e = escena();
        UUID vigente = UUID.randomUUID();
        UUID vencida = UUID.randomUUID();
        sembrarReserva(e, vigente, e.articulos().get(1), "now() + interval '1 hour'");
        sembrarReserva(e, vencida, e.articulos().getFirst(), "now() - interval '1 hour'");

        Supplier<List<UUID>> buscar = () -> transaccion.ejecutarComoServicio(() -> reservas.vencidas(Instant.now(), 100));
        assertThat(buscar.get()).containsExactly(vencida);

        var tomadas = transaccion.ejecutarComoServicio(() -> reservas.bloquearVencidas(List.of(vigente, vencida), Instant.now()));
        assertThat(tomadas).extracting(r -> r.id()).as("aunque se pida la vigente, no se toma").containsExactly(vencida);
    }

    @Test
    void cada_movimiento_de_reservas_sube_la_version_del_articulo_para_que_el_ajuste_del_dueno_con_version_vieja_de_409() {
        // Decisión de la revisión: la versión NO se deja quieta aunque solo cambie lo reservado. El PUT de stock del dueño valida contra
        // lo que leyó; si lo reservado cambia sin subir la versión, su UPDATE podría chocar con el CHECK stock_reservado <= stock
        // (error de base) en lugar de un 409 limpio. Está documentado como duda para el dueño en el README.
        ClienteInterno cliente = new ClienteInterno(mvc, json, PAR);
        UUID negocio = DATOS.negocioActivo("Version %s".formatted(UUID.randomUUID()));
        UUID producto = DATOS.producto(negocio, "Producto", null, "ACTIVO", DATOS.categoriaSembrada(), Instant.now());
        UUID articulo = DATOS.articulo(negocio, producto, "Pieza", "5.00", 10, 0);
        long inicial = version(articulo);
        String uno = cliente.idDe(cliente.reservar(UUID.randomUUID(), articulo, 2));
        assertThat(version(articulo)).as("reservar").isEqualTo(inicial + 1);
        cliente.consumir(cliente.pedidos(), uno);
        assertThat(version(articulo)).as("consumir").isEqualTo(inicial + 2);
        String dos = cliente.idDe(cliente.reservar(UUID.randomUUID(), articulo, 1));
        cliente.liberar(cliente.pedidos(), dos);
        assertThat(version(articulo)).as("reservar y liberar").isEqualTo(inicial + 4);
    }

    private static long version(UUID articulo) {
        return EscenarioDeApi.contar(BASE, "SELECT version FROM catalogo.articulo WHERE id = '%s'".formatted(articulo));
    }

    private static void sembrarReserva(Escena e, UUID reservaId, UUID articulo, String expiraEn) {
        EscenarioDeApi.ejecutar(BASE, """
                INSERT INTO catalogo.reserva_stock (id, reserva_id, articulo_id, negocio_id, pedido_id, cantidad, expira_en, estado,
                    servicio, creado_en, actualizado_en)
                VALUES (gen_random_uuid(), '%s', '%s', '%s', gen_random_uuid(), 1, %s, 'ACTIVA', 'pedidos', now() - interval '2 hours', now())
                """.formatted(reservaId, articulo, e.negocio(), expiraEn));
    }
}
