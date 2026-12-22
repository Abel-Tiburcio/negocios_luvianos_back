package mx.rutaluvianos.identidad.application.port.entrada;

import mx.rutaluvianos.identidad.application.dto.SesionIniciada;
import mx.rutaluvianos.identidad.application.dto.SolicitudDeSegundoPaso;

/**
 * Escribir el código del segundo paso y, solo si es bueno, abrir la sesión completa (docs/83 S7 a
 * S15, S18, S21, S24).
 */
public interface CompletarSegundoPaso {

    /**
     * @return la sesión, con el acceso que lleva la marca {@code amr}
     * @throws mx.rutaluvianos.identidad.domain.error.CodigoInvalido        el código no sirve (mensaje genérico)
     * @throws mx.rutaluvianos.identidad.domain.error.SegundoPasoBloqueado  hay bloqueo por intentos
     * @throws mx.rutaluvianos.identidad.domain.error.SegundoPasoNoConfigurado la persona no eligió método
     */
    SesionIniciada ejecutar(SolicitudDeSegundoPaso solicitud);
}
