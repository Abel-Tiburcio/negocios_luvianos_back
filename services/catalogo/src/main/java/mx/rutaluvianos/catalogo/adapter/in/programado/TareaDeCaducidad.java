package mx.rutaluvianos.catalogo.adapter.in.programado;

import org.springframework.scheduling.annotation.Scheduled;

import mx.rutaluvianos.catalogo.application.dto.ResumenDeCaducidad;
import mx.rutaluvianos.catalogo.application.port.entrada.CaducarReservas;

/**
 * La tarea programada que libera las reservas vencidas (docs/94 RV10, RV27). Solo llama al caso de uso: la seguridad con varias
 * instancias la da la base ({@code SKIP LOCKED}), no esta clase. Una pasada que falla no detiene las siguientes, y lo único que se
 * registra son conteos y el tipo de la excepción: nunca pedidos, artículos ni mensajes de la base.
 */
public class TareaDeCaducidad {

    private static final System.Logger REGISTRO = System.getLogger(TareaDeCaducidad.class.getName());

    private final CaducarReservas caducar;

    public TareaDeCaducidad(CaducarReservas caducar) {
        this.caducar = caducar;
    }

    @Scheduled(fixedDelayString = "${rutaluvianos.reservas.caducidad.intervalo}",
            initialDelayString = "${rutaluvianos.reservas.caducidad.intervalo}")
    public void ejecutar() {
        try {
            ResumenDeCaducidad resumen = caducar.ejecutar();
            // Los fallos los registra el caso de uso (una línea por pasada); aquí solo lo que se liberó.
            if (resumen.caducadas() > 0) {
                REGISTRO.log(System.Logger.Level.INFO, "Caducidad de reservas: {0} liberadas", resumen.caducadas());
            }
        } catch (RuntimeException fallo) {
            REGISTRO.log(System.Logger.Level.WARNING, "La pasada de caducidad fallo. Tipo: {0}", fallo.getClass().getName());
        }
    }
}
