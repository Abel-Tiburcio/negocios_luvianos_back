package mx.rutaluvianos.catalogo.domain.error;

/** El negocio no tiene fila de límites del plan: no se inventa un plan (409; docs/88 P12). El admin la carga. */
public class PlanNoConfigurado extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public PlanNoConfigurado() {
        super("Tu negocio todavía no tiene un plan configurado: avisa a la plataforma para que lo configure");
    }
}
