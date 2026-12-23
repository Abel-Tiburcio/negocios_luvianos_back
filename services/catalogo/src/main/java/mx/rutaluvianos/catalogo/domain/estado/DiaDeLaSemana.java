package mx.rutaluvianos.catalogo.domain.estado;

import java.util.Optional;

/** Los días del horario, con el nombre estable que viaja en la API y se guarda. */
public enum DiaDeLaSemana {
    LUNES,
    MARTES,
    MIERCOLES,
    JUEVES,
    VIERNES,
    SABADO,
    DOMINGO;

    /** El día con ese nombre exacto (mayúsculas, sin acento), o vacío. */
    public static Optional<DiaDeLaSemana> deNombre(String nombre) {
        for (DiaDeLaSemana dia : values()) {
            if (dia.name().equals(nombre)) {
                return Optional.of(dia);
            }
        }
        return Optional.empty();
    }
}
