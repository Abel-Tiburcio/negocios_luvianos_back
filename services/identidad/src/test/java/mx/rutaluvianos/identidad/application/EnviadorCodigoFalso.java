package mx.rutaluvianos.identidad.application;

import java.util.ArrayList;
import java.util.List;

import mx.rutaluvianos.identidad.application.port.EnviadorCodigo;
import mx.rutaluvianos.identidad.domain.Correo;
import mx.rutaluvianos.identidad.domain.Telefono;

/** Doble de {@link EnviadorCodigo}: no manda nada, guarda lo que se habria enviado. */
final class EnviadorCodigoFalso implements EnviadorCodigo {

    /** Destino y codigo en claro de un envio. */
    record Envio(String destino, String codigo) {
    }

    private final List<Envio> porCorreo = new ArrayList<>();
    private final List<Envio> porSms = new ArrayList<>();

    @Override
    public void enviarPorCorreo(Correo destino, String codigo) {
        porCorreo.add(new Envio(destino.valor(), codigo));
    }

    @Override
    public void enviarPorSms(Telefono destino, String codigo) {
        porSms.add(new Envio(destino.valor(), codigo));
    }

    List<Envio> porCorreo() {
        return List.copyOf(porCorreo);
    }

    List<Envio> porSms() {
        return List.copyOf(porSms);
    }
}
