package mx.rutaluvianos.identidad.adapter.out.notificacion;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import mx.rutaluvianos.identidad.application.soporte.Enmascarador;
import mx.rutaluvianos.identidad.application.port.salida.EnviadorCodigo;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.Telefono;

/**
 * Enviador de desarrollo (docs/57 §2): todavía no hay proveedor de correo contratado, así que
 * el código <strong>no sale</strong> a ninguna parte.
 *
 * <p>Lo único que hace es dejar constancia de que el caso de uso pidió un envío, con el destino
 * <strong>enmascarado</strong> y <strong>sin el código</strong>: ni el código ni la dirección
 * completa aparecen en el registro (docs/50 §14, docs/60). Cuando existan las credenciales de
 * Resend, este bean se sustituye por el adaptador real y el resto del servicio no cambia.</p>
 *
 * <p>Se llama "de desarrollo" a propósito: en producción no debe quedar montado, porque la
 * respuesta HTTP diría "te enviamos un código" sin haberlo enviado.</p>
 */
@Component
public class EnviadorCodigoDeDesarrollo implements EnviadorCodigo {

    private static final Logger REGISTRO = LoggerFactory.getLogger(EnviadorCodigoDeDesarrollo.class);

    @Override
    public void enviarPorCorreo(Correo destino, String codigo) {
        REGISTRO.info("envío de código por CORREO a {} no ejecutado: sin proveedor configurado",
                Enmascarador.correo(destino == null ? null : destino.valor()));
    }

    @Override
    public void enviarPorSms(Telefono destino, String codigo) {
        REGISTRO.info("envío de código por SMS a {} no ejecutado: sin proveedor configurado",
                Enmascarador.telefono(destino == null ? null : destino.valor()));
    }
}
