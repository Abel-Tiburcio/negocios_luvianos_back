package mx.rutaluvianos.catalogo.application.caso;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import mx.rutaluvianos.catalogo.application.dto.PaginaDeProductos;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeBusqueda;
import mx.rutaluvianos.catalogo.application.port.entrada.BuscarProductos;
import mx.rutaluvianos.catalogo.application.port.salida.BusquedaPublicaDeProductos;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionPublica;
import mx.rutaluvianos.catalogo.application.soporte.BusquedaSaturada;
import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;
import mx.rutaluvianos.catalogo.domain.valor.ConsultaDeBusqueda;
import mx.rutaluvianos.catalogo.domain.valor.FiltroDeAtributo;
import mx.rutaluvianos.catalogo.domain.valor.LimitesDeBusqueda;

/**
 * La búsqueda pública. Primero revisa la solicitud SIN tocar la base (un parámetro malo no abre transacción); después, en la
 * transacción pública, comprueba que cada atributo por el que se filtra esté marcado {@code visible_en_filtro} (se filtra solo por
 * lo que se anuncia; un atributo inexistente da el mismo 400) y hace UNA lectura. No audita ni registra lo buscado: las lecturas
 * públicas no se auditan (docs/93 B21).
 *
 * <p><strong>Búsquedas simultáneas:</strong> un {@link Semaphore} deja a unas pocas a la vez. El turno se pide ANTES de abrir la
 * transacción (antes de tener una conexión del pool): las que esperan no ocupan conexión, y si no hay turno a tiempo responde
 * {@link BusquedaSaturada} (503 con {@code Retry-After}). Así una ráfaga de búsquedas caras no agota el pool del servicio (revisión H1).</p>
 */
public final class ServicioBuscarProductos implements BuscarProductos {

    private final TransaccionPublica transaccion;
    private final BusquedaPublicaDeProductos busqueda;
    private final LimitesDeBusqueda limites;
    private final Semaphore turnos;
    private final Duration esperaMaxima;

    public ServicioBuscarProductos(TransaccionPublica transaccion, BusquedaPublicaDeProductos busqueda, LimitesDeBusqueda limites,
            int simultaneasMaximas, Duration esperaMaxima) {
        this.transaccion = Objects.requireNonNull(transaccion);
        this.busqueda = Objects.requireNonNull(busqueda);
        this.limites = Objects.requireNonNull(limites);
        if (simultaneasMaximas <= 0 || esperaMaxima == null || esperaMaxima.isNegative()) {
            throw new IllegalArgumentException("Los topes de búsquedas simultáneas no tienen sentido");
        }
        this.turnos = new Semaphore(simultaneasMaximas, true);
        this.esperaMaxima = esperaMaxima;
    }

    @Override
    public PaginaDeProductos ejecutar(SolicitudDeBusqueda solicitud) {
        ConsultaDeBusqueda consulta = ConsultaDeBusqueda.de(limites, solicitud.texto(), solicitud.categoria(), solicitud.atributos(),
                solicitud.precioMin(), solicitud.precioMax(), solicitud.zona(), solicitud.orden(), solicitud.pagina(),
                solicitud.tamano());
        boolean conTurno = false;
        try {
            conTurno = turnos.tryAcquire(esperaMaxima.toMillis(), TimeUnit.MILLISECONDS);
            if (!conTurno) {
                throw new BusquedaSaturada();
            }
            return transaccion.ejecutarComoPublico(() -> {
                if (!consulta.atributos().isEmpty()) {
                    List<UUID> pedidos = consulta.atributos().stream().map(FiltroDeAtributo::atributoId).toList();
                    Set<UUID> filtrables = busqueda.atributosFiltrables(pedidos);
                    if (!filtrables.containsAll(pedidos)) {
                        throw new SolicitudDeCatalogoInvalida("Uno de los atributos no se puede usar para filtrar");
                    }
                }
                return busqueda.buscar(consulta);
            });
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusquedaSaturada();
        } finally {
            if (conTurno) {
                turnos.release();
            }
        }
    }
}
