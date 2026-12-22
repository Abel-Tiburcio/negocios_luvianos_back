package mx.rutaluvianos.identidad.adapter.out.notificacion;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import mx.rutaluvianos.identidad.application.port.salida.AvisadorDeSeguridad;
import mx.rutaluvianos.identidad.application.soporte.Enmascarador;
import mx.rutaluvianos.identidad.domain.valor.Correo;

/**
 * Avisador de desarrollo: igual que {@link EnviadorCodigoDeDesarrollo}, todavía no hay proveedor de
 * correo, así que el aviso <strong>no sale</strong>. Solo deja constancia, con el destino enmascarado.
 * Cuando exista Resend, este bean se sustituye por el adaptador real.
 */
@Component
public class AvisadorDeSeguridadDeDesarrollo implements AvisadorDeSeguridad {

    private static final Logger REGISTRO = LoggerFactory.getLogger(AvisadorDeSeguridadDeDesarrollo.class);

    @Override
    public void avisarBloqueoDelSegundoPaso(Correo destino, Duration duracion) {
        REGISTRO.info("aviso de bloqueo del segundo paso ({} s) a {} no ejecutado: sin proveedor configurado",
                duracion.toSeconds(), Enmascarador.correo(destino == null ? null : destino.valor()));
    }

    @Override
    public void avisarCambioDeContrasena(Correo destino) {
        REGISTRO.info("aviso de cambio de contraseña a {} no ejecutado: sin proveedor configurado",
                Enmascarador.correo(destino == null ? null : destino.valor()));
    }
}
