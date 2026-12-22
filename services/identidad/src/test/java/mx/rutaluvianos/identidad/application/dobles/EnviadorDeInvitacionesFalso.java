package mx.rutaluvianos.identidad.application.dobles;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import mx.rutaluvianos.identidad.application.port.salida.EnviadorDeInvitaciones;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.valor.Correo;

/** Doble de {@link EnviadorDeInvitaciones}: no manda nada, guarda lo que se habría enviado (con el enlace). */
public final class EnviadorDeInvitacionesFalso implements EnviadorDeInvitaciones {

    /** Lo que habría viajado en el correo. */
    public record Envio(String destino, String token, Rol rol, UUID negocioId, Instant venceEn) {
    }

    private final List<Envio> enviados = new ArrayList<>();

    @Override
    public void enviarPorCorreo(Correo destino, String token, Rol rol, UUID negocioId, Instant venceEn) {
        enviados.add(new Envio(destino.valor(), token, rol, negocioId, venceEn));
    }

    public List<Envio> enviados() {
        return List.copyOf(enviados);
    }

    public Envio ultimo() {
        return enviados.getLast();
    }
}
