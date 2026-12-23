package mx.rutaluvianos.catalogo.domain.valor;

import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;

/**
 * El texto con el que un admin justifica una decisión: el motivo de un rechazo o de una suspensión (docs/87 N14, N15) o
 * la evidencia de una categoría autorizada (N20). Obligatorio, una línea, hasta {@link #LARGO_MAXIMO} caracteres (el
 * mismo tope que los CHECK de la base). Los errores no repiten lo recibido.
 */
public record MotivoDeDecision(String texto) {

    public static final int LARGO_MAXIMO = 500;

    public MotivoDeDecision {
        if (texto == null || texto.isBlank()) {
            throw new SolicitudDeCatalogoInvalida("Falta el texto que justifica la decisión");
        }
    }

    /** @param queEs cómo se llama en el mensaje: {@code "el motivo"} o {@code "la evidencia"} */
    public static MotivoDeDecision de(String crudo, String queEs) {
        if (crudo == null || crudo.isBlank()) {
            throw new SolicitudDeCatalogoInvalida("Falta %s".formatted(queEs));
        }
        if (TextoSeguro.tieneCaracteresRaros(crudo, false)) {
            throw new SolicitudDeCatalogoInvalida("El texto de la decisión trae caracteres que no se aceptan");
        }
        String limpio = crudo.strip();
        if (limpio.codePointCount(0, limpio.length()) > LARGO_MAXIMO) {
            throw new SolicitudDeCatalogoInvalida("El texto de la decisión no puede pasar de %d caracteres".formatted(LARGO_MAXIMO));
        }
        return new MotivoDeDecision(limpio);
    }
}
