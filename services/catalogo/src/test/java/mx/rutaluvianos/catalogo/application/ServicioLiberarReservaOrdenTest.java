package mx.rutaluvianos.catalogo.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.application.caso.ServicioLiberarReserva;
import mx.rutaluvianos.catalogo.application.dto.ContextoDeServicio;
import mx.rutaluvianos.catalogo.application.port.salida.InventarioDeReservas;
import mx.rutaluvianos.catalogo.application.port.salida.RegistroDeAuditoria;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioReservas;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDeServicio;
import mx.rutaluvianos.catalogo.domain.modelo.Reserva;
import mx.rutaluvianos.catalogo.domain.valor.RenglonDeReserva;
import mx.rutaluvianos.catalogo.soporte.RelojFijo;

/**
 * Liberar toma el candado de TODOS los artículos de la reserva (en un solo pedido al inventario, que es quien los ordena) antes de
 * devolver una sola unidad, y solo después cambia el estado y audita (docs/94 RV7). Con puertos de mentira que anotan el orden de las
 * llamadas: no depende de SQL. El orden entre artículos lo fija el {@code ORDER BY id} del inventario (ver {@code ReservasBloqueoTest}).
 */
class ServicioLiberarReservaOrdenTest {

    @SuppressWarnings("unchecked")
    private static <T> T anotador(Class<T> puerto, List<String> llamadas, java.util.function.BiFunction<String, Object[], Object> respuesta) {
        return (T) Proxy.newProxyInstance(puerto.getClassLoader(), new Class<?>[] {puerto}, (proxy, metodo, args) -> {
            Object[] argumentos = args == null ? new Object[0] : args;
            llamadas.add(puerto.getSimpleName() + "." + metodo.getName());
            if (metodo.getName().equals("soltar")) {
                llamadas.add("soltar:" + argumentos[0]);
            }
            if (metodo.getName().equals("bloquearArticulos")) {
                llamadas.add("bloquear:" + new ArrayList<>((java.util.Collection<?>) argumentos[0]));
            }
            return respuesta.apply(metodo.getName(), argumentos);
        });
    }

    @Test
    void liberar_bloquea_todos_los_articulos_antes_de_soltar_alguno_y_despues_cambia_el_estado_y_audita() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        Instant ahora = Instant.parse("2026-12-25T10:00:00Z");
        Reserva activa = Reserva.nueva(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "pedidos",
                List.of(new RenglonDeReserva(a, 1), new RenglonDeReserva(b, 2)), ahora, Duration.ofMinutes(15));
        List<String> llamadas = new ArrayList<>();
        TransaccionDeServicio transaccion = new TransaccionDeServicio() {
            @Override
            public <T> T ejecutarComoServicio(Supplier<T> trabajo) {
                return trabajo.get();
            }
        };
        RepositorioReservas reservas = anotador(RepositorioReservas.class, llamadas,
                (nombre, args) -> nombre.equals("buscarBloqueando") ? Optional.of(activa) : null);
        InventarioDeReservas inventario = anotador(InventarioDeReservas.class, llamadas, (nombre, args) -> nombre.equals("bloquearArticulos") ? List.of() : null);
        RegistroDeAuditoria auditoria = anotador(RegistroDeAuditoria.class, llamadas, (nombre, args) -> null);

        new ServicioLiberarReserva(transaccion, reservas, inventario, auditoria, new RelojFijo(ahora))
                .ejecutar(new ContextoDeServicio("pedidos", "10.0.0.1", "prueba"), activa.id());

        List<String> relevantes = llamadas.stream().filter(l -> l.contains(":") || l.contains("cambiarEstado") || l.contains("registrar")).toList();
        assertThat(relevantes).containsExactly(
                "bloquear:" + List.of(a, b),
                "soltar:" + a,
                "soltar:" + b,
                "RepositorioReservas.cambiarEstado",
                "RegistroDeAuditoria.registrar");
    }
}
