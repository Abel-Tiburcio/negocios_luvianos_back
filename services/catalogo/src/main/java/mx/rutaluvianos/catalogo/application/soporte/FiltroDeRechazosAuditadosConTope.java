package mx.rutaluvianos.catalogo.application.soporte;

import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import mx.rutaluvianos.catalogo.application.dto.TopeDeTasa;
import mx.rutaluvianos.catalogo.application.port.salida.LimitadorDeTasa;

/** {@link FiltroDeRechazosAuditados} con el {@link LimitadorDeTasa} y los mismos topes que los rechazos de negocio. */
public final class FiltroDeRechazosAuditadosConTope implements FiltroDeRechazosAuditados {

    private final LimitadorDeTasa limitador;
    private final TopeDeTasa topeDeRechazoRepetido;
    private final TopeDeTasa topeDeRechazosPorUsuario;
    private final AtomicLong sinAnotar = new AtomicLong();

    public FiltroDeRechazosAuditadosConTope(LimitadorDeTasa limitador, TopeDeTasa topeDeRechazoRepetido,
            TopeDeTasa topeDeRechazosPorUsuario) {
        this.limitador = Objects.requireNonNull(limitador);
        this.topeDeRechazoRepetido = Objects.requireNonNull(topeDeRechazoRepetido);
        this.topeDeRechazosPorUsuario = Objects.requireNonNull(topeDeRechazosPorUsuario);
    }

    @Override
    public boolean anotar(UUID usuario, String accion, String motivo) {
        boolean esNuevo = limitador.intentar(
                "rechazo-admin:%s:%s:%s".formatted(usuario, accion, motivo), topeDeRechazoRepetido).permitida();
        boolean cabe = esNuevo
                && limitador.intentar("rechazos-de:%s".formatted(usuario), topeDeRechazosPorUsuario).permitida();
        if (!cabe) {
            sinAnotar.incrementAndGet();
        }
        return cabe;
    }

    @Override
    public long sinAnotar() {
        return sinAnotar.get();
    }
}
