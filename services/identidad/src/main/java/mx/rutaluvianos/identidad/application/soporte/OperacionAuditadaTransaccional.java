package mx.rutaluvianos.identidad.application.soporte;

import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

import mx.rutaluvianos.identidad.application.port.salida.RegistroDeAuditoria;
import mx.rutaluvianos.identidad.application.port.salida.Transaccion;
import mx.rutaluvianos.identidad.domain.error.ErrorDominio;
import mx.rutaluvianos.identidad.domain.valor.EventoDeAuditoria;

/**
 * Implementacion de {@link OperacionAuditada} con el puerto {@link Transaccion}.
 *
 * <p><strong>Como se cumple la decision 254:</strong> la operacion y {@code registrar} corren en
 * el <em>mismo</em> bloque transaccional. Si {@code registrar} lanza, la transaccion se revierte y
 * con ella lo que escribio la operacion. No hay un «intentar y seguir»: no se captura la excepcion
 * de la auditoria de un exito.</p>
 *
 * <p><strong>El rechazo</strong> se audita despues de que la primera transaccion termino y se
 * revirtio, en una segunda transaccion propia. Supone que quien llama <em>no</em> trae ya una
 * transaccion abierta (como hoy los casos de uso de {@code identidad}): si la trajera, el bloque se
 * uniria a ella y la fila {@code negado} se perderia con el rechazo. Si esa segunda escritura falla,
 * el rechazo original sigue siendo lo que se lanza (no hubo operacion que cancelar) y el fallo de
 * auditoria queda como {@code suppressed}.</p>
 */
public final class OperacionAuditadaTransaccional implements OperacionAuditada {

    private static final System.Logger REGISTRO =
            System.getLogger(OperacionAuditadaTransaccional.class.getName());

    private final Transaccion transaccion;
    private final RegistroDeAuditoria auditoria;

    public OperacionAuditadaTransaccional(Transaccion transaccion, RegistroDeAuditoria auditoria) {
        this.transaccion = Objects.requireNonNull(transaccion, "La transaccion es obligatoria");
        this.auditoria = Objects.requireNonNull(auditoria, "El registro de auditoria es obligatorio");
    }

    @Override
    public <T> T ejecutar(Supplier<T> operacion,
            Function<T, EventoDeAuditoria> alTerminarBien,
            Function<ErrorDominio, EventoDeAuditoria> alSerRechazada) {
        Objects.requireNonNull(operacion, "La operacion es obligatoria");
        Objects.requireNonNull(alTerminarBien, "El evento de exito es obligatorio");
        Objects.requireNonNull(alSerRechazada, "El evento de rechazo es obligatorio");
        try {
            return transaccion.ejecutar(() -> {
                T resultado = operacion.get();
                auditoria.registrar(alTerminarBien.apply(resultado));
                return resultado;
            });
        } catch (ErrorDominio rechazo) {
            auditarRechazo(rechazo, alSerRechazada);
            throw rechazo;
        }
    }

    private void auditarRechazo(ErrorDominio rechazo, Function<ErrorDominio, EventoDeAuditoria> alSerRechazada) {
        try {
            transaccion.ejecutar(() -> {
                EventoDeAuditoria evento = alSerRechazada.apply(rechazo);
                // null = el llamador decidió no dejar fila (p. ej. enlace que ni existe: evita inflar la auditoría).
                if (evento != null) {
                    auditoria.registrar(evento);
                }
                return null;
            });
        } catch (RuntimeException fallo) {
            // Solo AuditoriaNoRegistrada se adjunta: no trae causa ni mensaje con datos. Cualquier
            // otra excepcion puede traer la fila o un secreto: se anota su clase y nada mas.
            if (fallo instanceof AuditoriaNoRegistrada) {
                rechazo.addSuppressed(fallo);
            }
            // Sin el mensaje ni la causa del fallo: pueden traer la fila. Solo la clase.
            REGISTRO.log(System.Logger.Level.ERROR,
                    "No se pudo auditar un rechazo; fallo de tipo {0}", fallo.getClass().getName());
        }
    }
}
