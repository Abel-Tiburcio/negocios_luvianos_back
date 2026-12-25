package mx.rutaluvianos.catalogo.application.caso;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ResumenDeCaducidad;
import mx.rutaluvianos.catalogo.application.port.entrada.CaducarReservas;
import mx.rutaluvianos.catalogo.application.port.salida.InventarioDeReservas;
import mx.rutaluvianos.catalogo.application.port.salida.RegistroDeAuditoria;
import mx.rutaluvianos.catalogo.application.port.salida.Reloj;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioReservas;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDeServicio;
import mx.rutaluvianos.catalogo.domain.evento.EventosDeReserva;
import mx.rutaluvianos.catalogo.domain.modelo.Reserva;
import mx.rutaluvianos.catalogo.domain.valor.RenglonDeReserva;

/**
 * La caducidad (docs/84 R9; docs/94 RV10, RV27). Cada pasada:
 *
 * <ol>
 *   <li>pregunta cuáles reservas {@code ACTIVA} ya vencieron (hasta {@code lote}, las más viejas primero), sin candados;</li>
 *   <li>las libera TODAS en una transacción, tomando el candado de sus filas con {@code SKIP LOCKED}: lo que otra instancia (o una
 *       llamada de consumir o liberar) tiene tomado se salta, así que dos instancias nunca liberan la misma reserva ni se
 *       esperan; luego toma los artículos en orden fijo (el mismo orden que consumir y liberar: filas, artículos);</li>
 *   <li>si esa transacción falla (algo raro en una reserva), la vuelve a intentar UNA POR UNA: la que falla se cuenta y se deja
 *       para la siguiente pasada, y las demás se liberan;</li>
 *   <li>repite mientras haya progreso.</li>
 * </ol>
 *
 * <p>La hora de {@code expira_en} manda: lo que se libera es lo vencido al reloj de la aplicación. Cada reserva liberada deja su
 * fila de auditoría {@code CADUCAR_RESERVA}. Los fallos se registran solo por su clase: nunca el mensaje (puede traer filas).</p>
 */
public final class ServicioCaducarReservas implements CaducarReservas {

    private static final System.Logger REGISTRO = System.getLogger(ServicioCaducarReservas.class.getName());

    private final TransaccionDeServicio transaccion;
    private final RepositorioReservas reservas;
    private final InventarioDeReservas inventario;
    private final RegistroDeAuditoria auditoria;
    private final Reloj reloj;
    private final int lote;

    public ServicioCaducarReservas(TransaccionDeServicio transaccion, RepositorioReservas reservas,
            InventarioDeReservas inventario, RegistroDeAuditoria auditoria, Reloj reloj, int lote) {
        this.transaccion = Objects.requireNonNull(transaccion, "La transaccion es obligatoria");
        this.reservas = Objects.requireNonNull(reservas, "El repositorio de reservas es obligatorio");
        this.inventario = Objects.requireNonNull(inventario, "El inventario es obligatorio");
        this.auditoria = Objects.requireNonNull(auditoria, "La auditoria es obligatoria");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
        if (lote < 1) {
            throw new IllegalArgumentException("El lote de la caducidad es al menos 1");
        }
        this.lote = lote;
    }

    @Override
    public ResumenDeCaducidad ejecutar() {
        int caducadas = 0;
        int fallidas = 0;
        Set<String> tiposDeFallo = new TreeSet<>();
        Set<UUID> yaIntentadas = new TreeSet<>();
        while (true) {
            // Se piden de más las que ya se intentaron en esta pasada: así un grupo que falla o que otra instancia tiene tomado
            // no tapa a las demás. Una que falla se deja para la siguiente pasada (evita dar vueltas sin fin).
            int pedir = lote + yaIntentadas.size();
            List<UUID> candidatas = new ArrayList<>(
                    transaccion.ejecutarComoServicio(() -> reservas.vencidas(reloj.ahora(), pedir)));
            candidatas.removeAll(yaIntentadas);
            if (candidatas.size() > lote) {
                candidatas = new ArrayList<>(candidatas.subList(0, lote));
            }
            if (candidatas.isEmpty()) {
                break;
            }
            List<UUID> lista = candidatas;
            int liberadas;
            try {
                liberadas = transaccion.ejecutarComoServicio(() -> liberar(lista));
            } catch (RuntimeException fallo) {
                // Nada se registra aquí: una reserva «venenosa» se reintentaría cada pasada y la bitácora se llenaría. Al final de la
                // pasada sale UNA línea con el conteo y los tipos (el problema se ve, sin una línea por reserva).
                tiposDeFallo.add(fallo.getClass().getName());
                liberadas = 0;
                for (UUID candidata : lista) {
                    try {
                        liberadas += transaccion.ejecutarComoServicio(() -> liberar(List.of(candidata)));
                    } catch (RuntimeException individual) {
                        fallidas++;
                        tiposDeFallo.add(individual.getClass().getName());
                    }
                }
            }
            yaIntentadas.addAll(lista);
            caducadas += liberadas;
        }
        if (fallidas > 0 || !tiposDeFallo.isEmpty()) {
            // Una sola línea por pasada, sin ids de reservas, pedidos ni mensajes de la base. Las que fallan se reintentan en la
            // siguiente pasada; si el problema sigue, esta línea vuelve a salir (una por pasada, no una por reserva).
            REGISTRO.log(System.Logger.Level.WARNING,
                    "Caducidad de reservas: {0} no se pudieron liberar y quedan para la siguiente pasada. Tipos de fallo: {1}",
                    fallidas, String.join(",", tiposDeFallo));
        }
        return new ResumenDeCaducidad(caducadas, fallidas);
    }

    /** Libera las que esta transacción logra tomar; devuelve cuántas. */
    private int liberar(List<UUID> candidatas) {
        Instant ahora = reloj.ahora();
        List<Reserva> tomadas = reservas.bloquearVencidas(candidatas, ahora);
        if (tomadas.isEmpty()) {
            return 0;
        }
        inventario.bloquearArticulos(tomadas.stream().flatMap(r -> r.renglones().stream()).map(RenglonDeReserva::articuloId)
                .distinct().toList());
        for (Reserva actual : tomadas) {
            Reserva liberada = actual.caducar(ahora);
            if (liberada.equals(actual)) {
                continue;
            }
            liberada.renglones().forEach(r -> inventario.soltar(r.articuloId(), r.cantidad(), ahora));
            reservas.cambiarEstado(liberada);
            auditoria.registrar(EventosDeReserva.caducada(actual, liberada, ahora));
        }
        return (int) tomadas.stream().filter(r -> r.caducar(ahora).estado() != r.estado()).count();
    }
}
