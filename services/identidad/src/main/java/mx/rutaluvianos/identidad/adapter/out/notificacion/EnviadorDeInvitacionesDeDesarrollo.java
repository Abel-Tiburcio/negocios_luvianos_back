package mx.rutaluvianos.identidad.adapter.out.notificacion;

import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import mx.rutaluvianos.identidad.application.port.salida.EnviadorDeInvitaciones;
import mx.rutaluvianos.identidad.application.soporte.Enmascarador;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.valor.Correo;

/**
 * Enviador de desarrollo: igual que {@link EnviadorCodigoDeDesarrollo}, todavía no hay proveedor de
 * correo, así que la invitación <strong>no sale</strong> a ninguna parte. Deja constancia de que se pidió
 * el envío, con el destino enmascarado, <strong>sin el valor del enlace</strong>. Cuando exista Resend este
 * bean se sustituye por el adaptador real (que será el único que arme el enlace con el token).
 */
@Component
public class EnviadorDeInvitacionesDeDesarrollo implements EnviadorDeInvitaciones {

    private static final Logger REGISTRO = LoggerFactory.getLogger(EnviadorDeInvitacionesDeDesarrollo.class);

    @Override
    public void enviarPorCorreo(Correo destino, String token, Rol rol, UUID negocioId, Instant venceEn) {
        REGISTRO.info("envío de invitación ({}) por CORREO a {} no ejecutado: sin proveedor configurado",
                rol == null ? "?" : rol.codigo(),
                Enmascarador.correo(destino == null ? null : destino.valor()));
    }
}
