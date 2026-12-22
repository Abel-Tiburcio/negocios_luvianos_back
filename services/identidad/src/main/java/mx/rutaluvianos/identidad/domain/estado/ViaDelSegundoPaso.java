package mx.rutaluvianos.identidad.domain.estado;

import java.util.Optional;

/**
 * Con qué se pasó el segundo paso de una sesión. Viaja en el claim {@code amr} del acceso (docs/83 S21)
 * y se guarda en la sesión para que el refresco conserve la marca.
 */
public enum ViaDelSegundoPaso {

    APP("app"),
    CORREO("correo"),
    RECUPERACION("recuperacion");

    private final String codigo;

    ViaDelSegundoPaso(String codigo) {
        this.codigo = codigo;
    }

    public String codigo() {
        return codigo;
    }

    public static Optional<ViaDelSegundoPaso> buscar(String codigo) {
        if (codigo == null) {
            return Optional.empty();
        }
        for (ViaDelSegundoPaso via : values()) {
            if (via.codigo.equalsIgnoreCase(codigo.trim())) {
                return Optional.of(via);
            }
        }
        return Optional.empty();
    }
}
