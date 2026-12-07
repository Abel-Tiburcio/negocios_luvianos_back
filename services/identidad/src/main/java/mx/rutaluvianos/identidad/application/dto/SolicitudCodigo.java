package mx.rutaluvianos.identidad.application.dto;

import mx.rutaluvianos.identidad.application.soporte.Enmascarador;
import mx.rutaluvianos.identidad.domain.estado.TipoCodigo;

/**
 * Lo que llega cuando la persona pide un codigo nuevo (docs/54 seccion 6.9.2).
 *
 * <p>{@code identificador} es el correo o el telefono tal como lo escribio: el caso de uso decide
 * cual de los dos es y si existe. {@code tipo} decide que codigo se crea y por que canal sale
 * (VERIFICAR_TELEFONO por SMS, el resto por correo).</p>
 *
 * <p>El identificador es un dato personal; si la solicitud acaba en un log, va enmascarado
 * (docs/50 seccion 14).</p>
 */
public record SolicitudCodigo(String identificador, TipoCodigo tipo) {

    @Override
    public String toString() {
        return "SolicitudCodigo[identificador=%s, tipo=%s]"
                .formatted(Enmascarador.identificador(identificador), tipo);
    }
}
