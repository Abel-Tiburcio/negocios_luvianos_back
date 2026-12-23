package mx.rutaluvianos.catalogo.domain.error;

/** La cuenta no tiene el correo verificado (el token no trae {@code est=ACTIVO}): no crea ni edita negocios (403; docs/87 N2). */
public class CuentaNoVerificada extends ErrorDominio {

    private static final long serialVersionUID = 1L;

    public CuentaNoVerificada() {
        super("Verifica tu cuenta para poder vender");
    }
}
