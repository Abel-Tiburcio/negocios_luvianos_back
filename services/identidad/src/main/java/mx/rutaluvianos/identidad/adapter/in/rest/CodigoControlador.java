package mx.rutaluvianos.identidad.adapter.in.rest;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

import mx.rutaluvianos.identidad.adapter.in.rest.dto.CodigoAceptado;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.SolicitudDeCodigo;
import mx.rutaluvianos.identidad.application.caso.SolicitarCodigo;
import mx.rutaluvianos.identidad.application.dto.CodigoEnviado;
import mx.rutaluvianos.identidad.application.dto.SolicitudCodigo;

/**
 * {@code POST /v1/codigos} — pedir un código por correo o SMS (docs/59 §3.2, docs/54 §6.9).
 *
 * <p><strong>Sin lógica de negocio:</strong> traduce, llama a {@link SolicitarCodigo} y
 * traduce la salida. La neutralidad del endpoint —la misma respuesta exista o no la cuenta,
 * decisión 136— la garantiza el caso de uso, no este controlador.</p>
 *
 * <p>La respuesta es <strong>idéntica</strong> para una cuenta real y para un correo que no
 * existe: solo {@code enviado} y el canal que dicta el tipo pedido. Sin contadores, sin fechas y
 * sin ningún dato de la cuenta.</p>
 *
 * <p><strong>Pendiente de la entrega de la puerta:</strong> los límites por IP de docs/59 §3.2
 * van en Nginx; los de negocio (3/hora y 10/día por usuario y tipo) ya los aplica el dominio.</p>
 */
@RestController
@RequestMapping("/v1/codigos")
public class CodigoControlador {

    private final SolicitarCodigo solicitarCodigo;

    public CodigoControlador(SolicitarCodigo solicitarCodigo) {
        this.solicitarCodigo = solicitarCodigo;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public CodigoAceptado solicitar(@Valid @RequestBody SolicitudDeCodigo solicitud) {
        CodigoEnviado enviado = solicitarCodigo.ejecutar(
                new SolicitudCodigo(solicitud.identificador(), solicitud.tipo()));
        return new CodigoAceptado(enviado.enviado(), enviado.canal());
    }
}
