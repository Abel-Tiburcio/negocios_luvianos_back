package mx.rutaluvianos.identidad.domain.estado;

/**
 * Dónde se ejerce un {@link Rol} (docs/69 §0 y §4, docs/43 §1 y §2).
 *
 * <p>El proyecto solo distingue dos cosas al guardar: un rol <strong>de negocio</strong> va atado a un
 * negocio concreto y uno que <strong>no</strong> lo es va sin negocio. La tercera constante existe para
 * no mentir con el nombre: {@code repartidor}, {@code transportista} y {@code cliente} no son personal de
 * la plataforma, pero tampoco pertenecen a la plantilla de un negocio (docs/43 §1: el repartidor reparte
 * para la plataforma y el comprador tiene <strong>una sola cuenta para toda la plataforma</strong>).</p>
 *
 * <p><strong>La decisión (7a-1):</strong> {@link #GLOBAL} se guarda igual que {@link #PLATAFORMA} —sin
 * negocio— porque el ámbito del §4 de docs/69 solo admite «de negocio» y «sin negocio», y porque
 * {@code chk_usuario_rol_ambito} lo exige: un reparto no se puede atar a un negocio que todavía no
 * existe como servicio. Si algún día un repartidor tiene que quedar atado a un negocio, se cambia la
 * regla con su documento delante, no aquí.</p>
 */
public enum Ambito {

    /** Admin y su equipo: mandan sobre la plataforma entera (docs/43 §1). Sin negocio. */
    PLATAFORMA("Plataforma"),

    /** Dueño, encargado y empleado: solo dentro de <strong>su</strong> negocio (docs/43 §3). */
    NEGOCIO("Negocio"),

    /** Reparto y compra: ni plantilla de un negocio ni equipo de plataforma (docs/43 §1 y §2). */
    GLOBAL("Global");

    private final String etiqueta;

    Ambito(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String etiqueta() {
        return etiqueta;
    }

    /**
     * Dice si el rol exige un negocio concreto. Es la regla que la base repite en
     * {@code chk_usuario_rol_ambito} y que el agregado
     * {@link mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol} hace cumplir antes de guardar:
     * un rol de negocio sin negocio, o uno de plataforma con negocio, es un dato incoherente
     * (docs/69 §6, regla 5).
     */
    public boolean exigeNegocio() {
        return this == NEGOCIO;
    }
}
