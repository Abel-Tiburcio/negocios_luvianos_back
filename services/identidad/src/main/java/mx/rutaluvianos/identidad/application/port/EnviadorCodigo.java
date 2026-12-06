package mx.rutaluvianos.identidad.application.port;

import mx.rutaluvianos.identidad.domain.Correo;
import mx.rutaluvianos.identidad.domain.Telefono;

/**
 * Puerto de salida para mandar el codigo de verificacion por correo o por SMS
 * (docs/50 seccion 5). Lo implementa el adaptador de notificaciones.
 */
public interface EnviadorCodigo {

    void enviarPorCorreo(Correo destino, String codigo);

    void enviarPorSms(Telefono destino, String codigo);
}
