package mx.rutaluvianos.identidad.application.dobles;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import mx.rutaluvianos.identidad.application.port.salida.RegistroDeAuditoria;
import mx.rutaluvianos.identidad.application.port.salida.Transaccion;
import mx.rutaluvianos.identidad.domain.valor.EventoDeAuditoria;

/**
 * Mini «base de datos» en memoria con transaccion de verdad: si el bloque falla, lo escrito dentro
 * (operaciones y auditorias) se descarta. Sirve para probar el orden y la cancelacion de
 * {@code OperacionAuditadaTransaccional} sin base; la prueba contra PostgreSQL esta en
 * {@code AuditoriaTransaccionalTest}.
 */
public final class LibretaEnMemoria {

    public final List<String> operaciones = new ArrayList<>();
    public final List<EventoDeAuditoria> auditorias = new ArrayList<>();
    /** Si no es {@code null}, escribir cualquier auditoria lanza esto. */
    public RuntimeException fallaAlAuditar;

    public Transaccion transaccion() {
        return new Transaccion() {
            @Override
            public <T> T ejecutar(Supplier<T> trabajo) {
                List<String> respaldoOperaciones = new ArrayList<>(operaciones);
                List<EventoDeAuditoria> respaldoAuditorias = new ArrayList<>(auditorias);
                try {
                    return trabajo.get();
                } catch (RuntimeException fallo) {
                    operaciones.clear();
                    operaciones.addAll(respaldoOperaciones);
                    auditorias.clear();
                    auditorias.addAll(respaldoAuditorias);
                    throw fallo;
                }
            }
        };
    }

    public RegistroDeAuditoria registro() {
        return evento -> {
            if (fallaAlAuditar != null) {
                throw fallaAlAuditar;
            }
            auditorias.add(evento);
        };
    }
}
