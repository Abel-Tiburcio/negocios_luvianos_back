package mx.rutaluvianos.catalogo.domain.valor;

import mx.rutaluvianos.catalogo.domain.error.NombreDeCatalogoInvalido;

/**
 * El nombre comercial de un negocio (docs/87 N4): las mismas reglas de caracteres que {@link NombreDeCatalogo} (nada
 * de NUL, controles, invisibles ni alfabetos mezclados) y hasta {@link #LARGO_MAXIMO} caracteres. <strong>Puede
 * repetirse</strong> entre negocios (decisión 219): aquí no hay forma normalizada para comparar.
 */
public record NombreDeNegocio(String texto) {

    /** Largo máximo en caracteres, igual al CHECK de la base. */
    public static final int LARGO_MAXIMO = 120;

    public NombreDeNegocio {
        if (texto == null || texto.isBlank()) {
            throw new NombreDeCatalogoInvalido("El nombre es obligatorio");
        }
    }

    /** Valida y construye; lanza {@link NombreDeCatalogoInvalido} (400 {@code NOMBRE_INVALIDO}) si no sirve. */
    public static NombreDeNegocio de(String crudo) {
        return new NombreDeNegocio(NombreDeCatalogo.de(crudo, LARGO_MAXIMO).texto());
    }
}
