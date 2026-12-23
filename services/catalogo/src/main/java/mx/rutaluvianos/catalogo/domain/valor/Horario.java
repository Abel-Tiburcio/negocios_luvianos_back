package mx.rutaluvianos.catalogo.domain.valor;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;

/**
 * Cuándo atiende el local: una lista de tramos (un día puede tener varios, por ejemplo cerrar a la hora de comer) que
 * no se traslapan. Orden estable: por día y por hora. Tope técnico de {@link #MAXIMO_DE_TRAMOS} (cuatro por día), igual
 * al CHECK de la base; no es un límite de plan.
 */
public record Horario(List<TramoDeHorario> tramos) {

    public static final int MAXIMO_DE_TRAMOS = 28;

    private static final Comparator<TramoDeHorario> ORDEN =
            Comparator.comparing(TramoDeHorario::dia).thenComparing(TramoDeHorario::abre);

    public Horario {
        Objects.requireNonNull(tramos, "Los tramos son obligatorios");
        if (tramos.isEmpty() || tramos.size() > MAXIMO_DE_TRAMOS) {
            throw new SolicitudDeCatalogoInvalida("El horario necesita entre 1 y %d tramos".formatted(MAXIMO_DE_TRAMOS));
        }
        List<TramoDeHorario> ordenados = tramos.stream().sorted(ORDEN).toList();
        for (int i = 1; i < ordenados.size(); i++) {
            TramoDeHorario anterior = ordenados.get(i - 1);
            TramoDeHorario actual = ordenados.get(i);
            if (anterior.dia() == actual.dia() && actual.abre().isBefore(anterior.cierra())) {
                throw new SolicitudDeCatalogoInvalida("Los horarios de un mismo día no se pueden traslapar");
            }
        }
        tramos = ordenados;
    }
}
