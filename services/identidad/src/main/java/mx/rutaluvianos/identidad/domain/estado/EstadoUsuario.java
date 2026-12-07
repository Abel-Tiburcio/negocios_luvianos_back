package mx.rutaluvianos.identidad.domain.estado;

import java.util.Objects;

/**
 * Estados de la cuenta (docs/39 seccion 3, docs/50 seccion 4). El estado solo cambia por los
 * metodos de negocio del agregado {@link Usuario}; BAJA es terminal.
 */
public enum EstadoUsuario {

    PENDIENTE("Pendiente"),
    ACTIVO("Activo"),
    SUSPENDIDO("Suspendido"),
    BLOQUEADO("Bloqueado"),
    BAJA("Baja");

    private final String etiqueta;

    EstadoUsuario(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String etiqueta() {
        return etiqueta;
    }

    /** BAJA no tiene vuelta (invariante 4 de docs/50 seccion 3.3). */
    public boolean esTerminal() {
        return this == BAJA;
    }

    /**
     * Puede entrar a la app: PENDIENTE (para que la app muestre "verifica tu correo"), ACTIVO y
     * SUSPENDIDO (para leer el motivo). BLOQUEADO y BAJA no (docs/50 seccion 3.2, docs/55
     * seccion 5).
     */
    public boolean permiteInicioSesion() {
        return this == PENDIENTE || this == ACTIVO || this == SUSPENDIDO;
    }

    /** Puede comprar o vender: exige estar ACTIVO (docs/50 seccion 3.2). */
    public boolean permiteOperar() {
        return this == ACTIVO;
    }

    /**
     * Puede recibir un codigo nuevo: {@code PENDIENTE}, {@code ACTIVO} y {@code SUSPENDIDO} si;
     * {@code BLOQUEADO} y {@code BAJA} no (decision 141, docs/54 seccion 6.9.9).
     *
     * <p>Una cuenta bloqueada no debe recibir nada y una dada de baja ya no existe. Aun asi, el
     * endpoint sin sesion responde siempre lo mismo: esta consulta decide si se envia, no que se
     * contesta (decision 136).</p>
     */
    public boolean permiteRecibirCodigo() {
        return this == PENDIENTE || this == ACTIVO || this == SUSPENDIDO;
    }

    /**
     * Transiciones validas del diagrama de docs/50 seccion 4 (y docs/39 seccion 3).
     *
     * <p><strong>Hacia BAJA</strong> (el equivalente a {@code Usuario.darDeBaja}): la baja
     * voluntaria se permite desde PENDIENTE, ACTIVO y SUSPENDIDO; desde BLOQUEADO solo la ejecuta
     * el admin como baja forzada tras una orden (docs/50 secciones 4 y 12, docs/39 seccion 3).
     * BAJA es terminal: no transiciona a ningun estado, ni a si misma.</p>
     */
    public boolean puedeTransicionarA(EstadoUsuario destino) {
        Objects.requireNonNull(destino, "El estado destino es obligatorio");
        if (this == destino) {
            return false;
        }
        return switch (this) {
            case PENDIENTE -> destino == ACTIVO || destino == BLOQUEADO || destino == BAJA;
            case ACTIVO -> destino == SUSPENDIDO || destino == BLOQUEADO || destino == BAJA;
            case SUSPENDIDO -> destino == ACTIVO || destino == BLOQUEADO || destino == BAJA;
            case BLOQUEADO -> destino == BAJA;
            case BAJA -> false;
        };
    }

    @Override
    public String toString() {
        return etiqueta;
    }
}
