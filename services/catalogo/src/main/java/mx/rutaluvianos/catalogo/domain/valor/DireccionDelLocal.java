package mx.rutaluvianos.catalogo.domain.valor;

import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;

/** Calle, número, colonia y código postal escritos por la persona: una línea, hasta {@link #LARGO_MAXIMO} caracteres. */
public record DireccionDelLocal(String texto) {

    /** Largo máximo, igual al CHECK de la base. */
    public static final int LARGO_MAXIMO = 300;

    public DireccionDelLocal {
        if (texto == null || texto.isBlank()) {
            throw new SolicitudDeCatalogoInvalida("La dirección del local es obligatoria");
        }
    }

    public static DireccionDelLocal de(String crudo) {
        if (crudo == null || crudo.isBlank()) {
            throw new SolicitudDeCatalogoInvalida("La dirección del local es obligatoria");
        }
        if (TextoSeguro.tieneCaracteresRaros(crudo, false)) {
            throw new SolicitudDeCatalogoInvalida("La dirección trae caracteres que no se aceptan");
        }
        String limpia = crudo.strip();
        if (limpia.codePointCount(0, limpia.length()) > LARGO_MAXIMO) {
            throw new SolicitudDeCatalogoInvalida("La dirección no puede pasar de %d caracteres".formatted(LARGO_MAXIMO));
        }
        return new DireccionDelLocal(limpia);
    }
}
