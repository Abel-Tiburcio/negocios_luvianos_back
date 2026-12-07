package mx.rutaluvianos.identidad.adapter.in.rest;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

import mx.rutaluvianos.identidad.adapter.in.rest.dto.RegistroAceptado;
import mx.rutaluvianos.identidad.adapter.in.rest.dto.SolicitudDeRegistro;
import mx.rutaluvianos.identidad.application.caso.RegistrarUsuario;
import mx.rutaluvianos.identidad.application.soporte.Enmascarador;
import mx.rutaluvianos.identidad.application.dto.SolicitudRegistro;
import mx.rutaluvianos.identidad.application.dto.UsuarioCreado;

/**
 * {@code POST /v1/usuarios} — registrarse (docs/59 §3.1, CU-01 de docs/54 §3).
 *
 * <p><strong>Sin lógica de negocio:</strong> valida el formato con Bean Validation, traduce el
 * JSON al DTO de aplicación, llama a {@link RegistrarUsuario} y traduce la salida. Quién puede
 * registrarse, cuándo y con qué datos lo deciden el dominio y el caso de uso; aquí no hay un
 * solo {@code if} de negocio (docs/59 §5).</p>
 *
 * <p>La respuesta lleva el correo <strong>enmascarado</strong> con la misma política de
 * {@code application.dto.Enmascarador} (docs/50 §14): ni la contraseña, ni el hash, ni el correo
 * completo salen nunca en el cuerpo.</p>
 *
 * <p><strong>Pendiente de la entrega de la puerta:</strong> el límite de 5 registros por IP por
 * hora (docs/59 §3.1) va en Nginx, no aquí; todavía no existe filtro de límites en el servicio.</p>
 */
@RestController
@RequestMapping("/v1/usuarios")
public class UsuarioControlador {

    private final RegistrarUsuario registrarUsuario;

    public UsuarioControlador(RegistrarUsuario registrarUsuario) {
        this.registrarUsuario = registrarUsuario;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RegistroAceptado registrar(@Valid @RequestBody SolicitudDeRegistro solicitud) {
        UsuarioCreado creado = registrarUsuario.ejecutar(new SolicitudRegistro(
                solicitud.nombre(),
                solicitud.apellidos(),
                solicitud.correo(),
                solicitud.telefono(),
                solicitud.contrasena(),
                solicitud.fechaNacimiento(),
                solicitud.aceptaMarketing()));

        return new RegistroAceptado(
                creado.id().valor().toString(),
                creado.estado().name(),
                Enmascarador.correo(creado.correo() == null ? null : creado.correo().valor()),
                RegistroAceptado.MENSAJE);
    }
}
