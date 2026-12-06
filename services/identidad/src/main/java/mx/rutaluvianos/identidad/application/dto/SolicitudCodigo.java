package mx.rutaluvianos.identidad.application.dto;

import mx.rutaluvianos.identidad.domain.TipoCodigo;

/**
 * Lo que llega cuando la persona pide un codigo nuevo (docs/54 seccion 6.9.2).
 *
 * <p>{@code identificador} es el correo o el telefono tal como lo escribio: el caso de uso decide
 * cual de los dos es y si existe. {@code tipo} decide que codigo se crea y por que canal sale
 * (VERIFICAR_TELEFONO por SMS, el resto por correo).</p>
 */
public record SolicitudCodigo(String identificador, TipoCodigo tipo) {
}
