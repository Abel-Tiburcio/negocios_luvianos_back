package mx.rutaluvianos.identidad.adapter.in.rest;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

import mx.rutaluvianos.identidad.adapter.in.rest.dto.ResultadoDeVerificacion;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.SolicitudDeVerificacion;
import mx.rutaluvianos.identidad.application.caso.ConfirmarTelefono;
import mx.rutaluvianos.identidad.application.caso.VerificarCorreo;
import mx.rutaluvianos.identidad.application.dto.ResultadoVerificacion;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.Telefono;

/**
 * Verificar el correo y confirmar el teléfono (entrega 6c, docs/59 §3.3 y §3.4, CU-02 y CU-03 de
 * docs/54 §3). Con las dos verificaciones la cuenta pasa a {@code ACTIVO}.
 *
 * <p><strong>Sin lógica de negocio:</strong> valida el formato con Bean Validation, traduce el
 * JSON a los objetos de valor del dominio, llama al caso de uso y traduce la salida. Que el código
 * sea válido, no esté vencido, no esté agotado, no se haya usado y que la cuenta pueda activarse
 * lo deciden el caso de uso y el agregado; aquí no hay un solo {@code if} de negocio (docs/59 §5).
 * El identificador mal formado lo rechazan los propios objetos de valor y el
 * {@link ManejadorDeErrores} lo convierte en el 400 que fija la tabla de docs/59 §2.</p>
 *
 * <p>La respuesta lleva <strong>solo</strong> {@code estado}: ni el código, ni el correo, ni el
 * teléfono, ni el id de la cuenta. Los cuatro errores del código (inválido, vencido, agotado,
 * usado) salen con el mismo 400 {@code CODIGO_INVALIDO} y el mismo texto, así que la pantalla no
 * sirve para descubrir si la cuenta existe (docs/54 CU-02).</p>
 */
@RestController
@RequestMapping("/v1/usuarios")
public class VerificacionControlador {

    private final VerificarCorreo verificarCorreo;
    private final ConfirmarTelefono confirmarTelefono;

    public VerificacionControlador(VerificarCorreo verificarCorreo,
            ConfirmarTelefono confirmarTelefono) {
        this.verificarCorreo = verificarCorreo;
        this.confirmarTelefono = confirmarTelefono;
    }

    @PostMapping("/correo/verificacion")
    public ResultadoDeVerificacion verificarCorreo(
            @Valid @RequestBody SolicitudDeVerificacion solicitud) {
        ResultadoVerificacion resultado = verificarCorreo.ejecutar(
                new Correo(solicitud.identificador()), solicitud.codigo());
        return new ResultadoDeVerificacion(resultado.estado().name());
    }

    @PostMapping("/telefono/verificacion")
    public ResultadoDeVerificacion confirmarTelefono(
            @Valid @RequestBody SolicitudDeVerificacion solicitud) {
        ResultadoVerificacion resultado = confirmarTelefono.ejecutar(
                new Telefono(solicitud.identificador()), solicitud.codigo());
        return new ResultadoDeVerificacion(resultado.estado().name());
    }
}
