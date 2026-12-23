package mx.rutaluvianos.catalogo.domain.valor;

import java.time.LocalTime;
import java.util.Objects;
import java.util.regex.Pattern;

import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;
import mx.rutaluvianos.catalogo.domain.estado.DiaDeLaSemana;

/** Un día con su hora de apertura y de cierre, en minutos exactos y sin cruzar la medianoche ({@code abre < cierra}). */
public record TramoDeHorario(DiaDeLaSemana dia, LocalTime abre, LocalTime cierra) {

    private static final Pattern HORA = Pattern.compile("([01][0-9]|2[0-3]):[0-5][0-9]");

    public TramoDeHorario {
        Objects.requireNonNull(dia, "El día es obligatorio");
        Objects.requireNonNull(abre, "La hora de apertura es obligatoria");
        Objects.requireNonNull(cierra, "La hora de cierre es obligatoria");
        if (abre.getSecond() != 0 || abre.getNano() != 0 || cierra.getSecond() != 0 || cierra.getNano() != 0
                || !abre.isBefore(cierra)) {
            throw new SolicitudDeCatalogoInvalida("Cada horario necesita una hora de apertura antes de la de cierre");
        }
    }

    /** Lee {@code LUNES}, {@code 08:00}, {@code 20:00}; cualquier otra forma es un 400 que no repite lo recibido. */
    public static TramoDeHorario de(String dia, String abre, String cierra) {
        DiaDeLaSemana elDia = dia == null ? null : DiaDeLaSemana.deNombre(dia).orElse(null);
        if (elDia == null || abre == null || cierra == null || !HORA.matcher(abre).matches()
                || !HORA.matcher(cierra).matches()) {
            throw new SolicitudDeCatalogoInvalida("El horario no es válido: usa el día (LUNES...DOMINGO) y horas HH:mm");
        }
        return new TramoDeHorario(elDia, LocalTime.parse(abre), LocalTime.parse(cierra));
    }
}
