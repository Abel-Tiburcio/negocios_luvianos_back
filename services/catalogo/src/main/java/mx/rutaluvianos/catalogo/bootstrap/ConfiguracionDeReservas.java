package mx.rutaluvianos.catalogo.bootstrap;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import mx.rutaluvianos.catalogo.application.caso.ServicioCaducarReservas;
import mx.rutaluvianos.catalogo.application.caso.ServicioConsumirReserva;
import mx.rutaluvianos.catalogo.application.caso.ServicioLeerArticuloInterno;
import mx.rutaluvianos.catalogo.application.caso.ServicioLiberarReserva;
import mx.rutaluvianos.catalogo.application.caso.ServicioReservarStock;
import mx.rutaluvianos.catalogo.application.port.entrada.CaducarReservas;
import mx.rutaluvianos.catalogo.application.port.entrada.ConsumirReserva;
import mx.rutaluvianos.catalogo.application.port.entrada.LeerArticuloInterno;
import mx.rutaluvianos.catalogo.application.port.entrada.LiberarReserva;
import mx.rutaluvianos.catalogo.application.port.entrada.ReservarStock;
import mx.rutaluvianos.catalogo.application.port.salida.CandadoDePedido;
import mx.rutaluvianos.catalogo.application.port.salida.GeneradorId;
import mx.rutaluvianos.catalogo.application.port.salida.InventarioDeReservas;
import mx.rutaluvianos.catalogo.application.port.salida.LectorDeArticulosInternos;
import mx.rutaluvianos.catalogo.application.port.salida.RegistroDeAuditoria;
import mx.rutaluvianos.catalogo.application.port.salida.Reloj;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioReservas;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDeServicio;
import mx.rutaluvianos.catalogo.adapter.in.programado.TareaDeCaducidad;
import mx.rutaluvianos.catalogo.domain.valor.LimitesDeReserva;

/**
 * Las reservas de stock (docs/94): los casos de uso con sus puertos y los topes de {@code rutaluvianos.reservas.*} (ningún número
 * está en el código; un valor sin sentido hace fallar el arranque en {@link LimitesDeReserva}). Activa la tarea programada de la
 * caducidad; las pruebas la apagan con {@code rutaluvianos.reservas.caducidad.habilitada=false} para controlarla ellas.
 */
@Configuration
@EnableScheduling
public class ConfiguracionDeReservas {

    @Bean
    LimitesDeReserva limitesDeReserva(@Value("${rutaluvianos.reservas.vigencia-por-defecto}") Duration vigenciaPorDefecto,
            @Value("${rutaluvianos.reservas.vigencia-maxima}") Duration vigenciaMaxima,
            @Value("${rutaluvianos.reservas.max-renglones}") int maxRenglones,
            @Value("${rutaluvianos.reservas.max-cantidad}") int maxCantidad) {
        return new LimitesDeReserva(vigenciaPorDefecto, vigenciaMaxima, maxRenglones, maxCantidad);
    }

    @Bean
    ReservarStock reservarStock(TransaccionDeServicio transaccion, CandadoDePedido candado, RepositorioReservas reservas,
            InventarioDeReservas inventario, RegistroDeAuditoria auditoria, GeneradorId ids, Reloj reloj,
            LimitesDeReserva limites) {
        return new ServicioReservarStock(transaccion, candado, reservas, inventario, auditoria, ids, reloj, limites);
    }

    @Bean
    ConsumirReserva consumirReserva(TransaccionDeServicio transaccion, RepositorioReservas reservas,
            InventarioDeReservas inventario, RegistroDeAuditoria auditoria, Reloj reloj) {
        return new ServicioConsumirReserva(transaccion, reservas, inventario, auditoria, reloj);
    }

    @Bean
    LiberarReserva liberarReserva(TransaccionDeServicio transaccion, RepositorioReservas reservas,
            InventarioDeReservas inventario, RegistroDeAuditoria auditoria, Reloj reloj) {
        return new ServicioLiberarReserva(transaccion, reservas, inventario, auditoria, reloj);
    }

    @Bean
    LeerArticuloInterno leerArticuloInterno(TransaccionDeServicio transaccion, LectorDeArticulosInternos lector) {
        return new ServicioLeerArticuloInterno(transaccion, lector);
    }

    @Bean
    CaducarReservas caducarReservas(TransaccionDeServicio transaccion, RepositorioReservas reservas,
            InventarioDeReservas inventario, RegistroDeAuditoria auditoria, Reloj reloj,
            @Value("${rutaluvianos.reservas.caducidad.lote}") int lote) {
        return new ServicioCaducarReservas(transaccion, reservas, inventario, auditoria, reloj, lote);
    }

    @Bean
    @org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "rutaluvianos.reservas.caducidad.habilitada",
            havingValue = "true", matchIfMissing = true)
    TareaDeCaducidad tareaDeCaducidad(CaducarReservas caducar) {
        return new TareaDeCaducidad(caducar);
    }
}
