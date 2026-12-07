package mx.rutaluvianos.identidad.domain.estado;

import java.util.Optional;

import mx.rutaluvianos.identidad.domain.error.RolInvalido;

/**
 * Catálogo cerrado de roles (docs/69 §5, docs/43 §1): <strong>diez</strong> y no se inventan más.
 *
 * <p>Cada rol declara su {@link Ambito}, que es lo que decide si necesita un negocio:</p>
 *
 * <ul>
 *   <li>{@link #ADMIN}, {@link #OPERADOR}, {@link #COBRANZA} y {@link #SOPORTE} —
 *       {@link Ambito#PLATAFORMA}: el equipo de la plataforma, sin negocio.</li>
 *   <li>{@link #DUENO}, {@link #ENCARGADO} y {@link #EMPLEADO} — {@link Ambito#NEGOCIO}: existen
 *       dentro de un negocio concreto y sin él no significan nada.</li>
 *   <li>{@link #REPARTIDOR}, {@link #TRANSPORTISTA} y {@link #CLIENTE} — {@link Ambito#GLOBAL}: no son
 *       plantilla de un negocio; el comprador tiene una sola cuenta para toda la plataforma
 *       (docs/43 §1) y el reparto se asigna por entrega, no por tienda.</li>
 * </ul>
 *
 * <p><strong>El código va en minúsculas</strong> ({@code dueno}), que es como lo escriben docs/43 §1 y
 * docs/69 §4, y es la forma que se guarda. El nombre del enum va en mayúsculas porque es Java; el
 * adaptador traduce con {@link #codigo()} y {@link #deCodigo(String)}.</p>
 */
public enum Rol {

    ADMIN("admin", "Administrador", Ambito.PLATAFORMA),
    OPERADOR("operador", "Operador", Ambito.PLATAFORMA),
    COBRANZA("cobranza", "Cobranza", Ambito.PLATAFORMA),
    SOPORTE("soporte", "Soporte", Ambito.PLATAFORMA),
    DUENO("dueno", "Dueño del negocio", Ambito.NEGOCIO),
    ENCARGADO("encargado", "Encargado", Ambito.NEGOCIO),
    EMPLEADO("empleado", "Empleado", Ambito.NEGOCIO),
    REPARTIDOR("repartidor", "Repartidor", Ambito.GLOBAL),
    TRANSPORTISTA("transportista", "Transportista de fletes", Ambito.GLOBAL),
    CLIENTE("cliente", "Cliente", Ambito.GLOBAL);

    private final String codigo;
    private final String etiqueta;
    private final Ambito ambito;

    Rol(String codigo, String etiqueta, Ambito ambito) {
        this.codigo = codigo;
        this.etiqueta = etiqueta;
        this.ambito = ambito;
    }

    /** Forma con la que viaja y se guarda: {@code admin}, {@code dueno}, {@code transportista}. */
    public String codigo() {
        return codigo;
    }

    /** Texto para personas; nunca se usa como llave. */
    public String etiqueta() {
        return etiqueta;
    }

    public Ambito ambito() {
        return ambito;
    }

    /** Atajo de {@code ambito() == NEGOCIO}: el rol solo tiene sentido dentro de un negocio. */
    public boolean esDeNegocio() {
        return ambito == Ambito.NEGOCIO;
    }

    /**
     * Busca el rol por su código sin lanzar. Se usa al leer datos que pueden venir de fuera (una
     * petición, una fila vieja): quien llama decide si la ausencia es un error de negocio o un dato
     * corrupto, en vez de recibir una excepción de {@code valueOf} en inglés.
     */
    public static Optional<Rol> buscar(String codigo) {
        if (codigo == null) {
            return Optional.empty();
        }
        String limpio = codigo.trim();
        for (Rol rol : values()) {
            if (rol.codigo.equalsIgnoreCase(limpio)) {
                return Optional.of(rol);
            }
        }
        return Optional.empty();
    }

    /**
     * Igual que {@link #buscar(String)}, pero un código fuera del catálogo es
     * {@link RolInvalido}: docs/43 §6 y §10 prohíben inventar roles, así que un valor desconocido no
     * se adivina ni se mapea a otro.
     */
    public static Rol deCodigo(String codigo) {
        return buscar(codigo).orElseThrow(() -> new RolInvalido(
                "El rol «%s» no está en el catálogo de diez".formatted(codigo)));
    }
}
