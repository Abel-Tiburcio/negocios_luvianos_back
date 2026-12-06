package mx.rutaluvianos.identidad.application.dto;

/**
 * Lo que devuelve {@code SolicitarCodigo} (docs/54 seccion 6.9.2).
 *
 * <p><strong>Ojo:</strong> {@code enviado} es {@code true} tambien cuando no se mando nada, porque
 * una cuenta inexistente o dada de baja debe recibir <em>exactamente</em> la misma respuesta que
 * una real: asi la pantalla no sirve para descubrir quien esta registrado. El campo se conserva
 * porque el contrato de la seccion 6.9.2 lo pide.</p>
 *
 * <p>{@code codigosRestantesEnLaHora} es lo que le queda a esa persona para pedir otro codigo del
 * mismo tipo dentro de la hora (nunca baja de cero).</p>
 */
public record CodigoEnviado(boolean enviado, CanalEnvio canal, int codigosRestantesEnLaHora) {
}
