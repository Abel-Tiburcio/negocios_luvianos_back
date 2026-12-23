package mx.rutaluvianos.catalogo.application.soporte;

import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

import mx.rutaluvianos.catalogo.application.port.salida.RegistroDeAuditoria;
import mx.rutaluvianos.catalogo.application.port.salida.Transaccion;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDeAdministracion;
import mx.rutaluvianos.catalogo.domain.error.ErrorDominio;
import mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria;

/**
 * Implementación de {@link OperacionAuditadaDeAdministracion}: la operación y su auditoría corren en el
 * <em>mismo</em> bloque transaccional de administrador; si registrar la auditoría falla, se revierte todo. El
 * rechazo se audita aparte, después del rollback, en una transacción sin administrador (la auditoría solo agrega).
 */
public final class OperacionAuditadaDeAdministracionTransaccional implements OperacionAuditadaDeAdministracion {

    private static final System.Logger REGISTRO =
            System.getLogger(OperacionAuditadaDeAdministracionTransaccional.class.getName());

    private final TransaccionDeAdministracion administracion;
    private final Transaccion transaccion;
    private final RegistroDeAuditoria auditoria;

    public OperacionAuditadaDeAdministracionTransaccional(TransaccionDeAdministracion administracion,
            Transaccion transaccion, RegistroDeAuditoria auditoria) {
        this.administracion = Objects.requireNonNull(administracion, "La transaccion de administracion es obligatoria");
        this.transaccion = Objects.requireNonNull(transaccion, "La transaccion es obligatoria");
        this.auditoria = Objects.requireNonNull(auditoria, "El registro de auditoria es obligatorio");
    }

    @Override
    public <T> T ejecutar(Runnable autorizacion, Supplier<T> operacion,
            Function<T, EventoDeAuditoria> alTerminarBien, Function<ErrorDominio, EventoDeAuditoria> alSerRechazada) {
        Objects.requireNonNull(autorizacion, "La autorizacion es obligatoria");
        Objects.requireNonNull(operacion, "La operacion es obligatoria");
        Objects.requireNonNull(alTerminarBien, "El evento de exito es obligatorio");
        Objects.requireNonNull(alSerRechazada, "El evento de rechazo es obligatorio");
        try {
            autorizacion.run();
            return administracion.ejecutarComoAdmin(() -> {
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
            if (fallo instanceof AuditoriaNoRegistrada) {
                rechazo.addSuppressed(fallo);
            }
            REGISTRO.log(System.Logger.Level.ERROR,
                    "No se pudo auditar un rechazo; fallo de tipo {0}", fallo.getClass().getName());
        }
    }
}
