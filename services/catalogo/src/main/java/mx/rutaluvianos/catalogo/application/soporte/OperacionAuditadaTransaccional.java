package mx.rutaluvianos.catalogo.application.soporte;

import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

import mx.rutaluvianos.catalogo.application.port.salida.RegistroDeAuditoria;
import mx.rutaluvianos.catalogo.application.port.salida.Transaccion;
import mx.rutaluvianos.catalogo.domain.error.ErrorDominio;
import mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria;

/**
 * Implementación de {@link OperacionAuditada} con el puerto {@link Transaccion}.
 *
 * <p><strong>Cómo se cumple «sin rastro no hay operación»:</strong> la operación y {@code registrar}
 * corren en el <em>mismo</em> bloque transaccional. Si {@code registrar} lanza, la transacción se
 * revierte y con ella lo que escribió la operación. No se captura la excepción de la auditoría de un
 * éxito.</p>
 *
 * <p><strong>El rechazo</strong> se audita después de que la primera transacción se revirtió, en una
 * segunda transacción propia (sin negocio activo: la tabla solo admite agregar). Si esa segunda escritura
 * falla, el rechazo original sigue siendo lo que se lanza y el fallo queda como {@code suppressed}.</p>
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
    public <T> T ejecutar(Runnable autorizacion, UUID negocioId, Supplier<T> operacion,
            Function<T, EventoDeAuditoria> alTerminarBien,
            Function<ErrorDominio, EventoDeAuditoria> alSerRechazada) {
        Objects.requireNonNull(autorizacion, "La autorizacion es obligatoria");
        Objects.requireNonNull(negocioId, "El negocio es obligatorio");
        Objects.requireNonNull(operacion, "La operacion es obligatoria");
        Objects.requireNonNull(alTerminarBien, "El evento de exito es obligatorio");
        Objects.requireNonNull(alSerRechazada, "El evento de rechazo es obligatorio");
        try {
            autorizacion.run();
            return transaccion.ejecutarEnNegocio(negocioId, () -> {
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
                if (evento != null) {
                    auditoria.registrar(evento);
                }
                return null;
            });
        } catch (RuntimeException fallo) {
            // Solo AuditoriaNoRegistrada se adjunta: no trae causa ni mensaje con datos.
            if (fallo instanceof AuditoriaNoRegistrada) {
                rechazo.addSuppressed(fallo);
            }
            // Sin el mensaje ni la causa del fallo: pueden traer la fila. Solo la clase.
            REGISTRO.log(System.Logger.Level.ERROR,
                    "No se pudo auditar un rechazo; fallo de tipo {0}", fallo.getClass().getName());
        }
    }
}
