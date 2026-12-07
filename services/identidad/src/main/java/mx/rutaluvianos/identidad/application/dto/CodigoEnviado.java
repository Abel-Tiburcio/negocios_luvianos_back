package mx.rutaluvianos.identidad.application.dto;


/**
 * Lo que devuelve {@code SolicitarCodigo} (docs/54 seccion 6.9.2 y 6.9.8).
 *
 * <p><strong>Ojo:</strong> {@code enviado} es {@code true} tambien cuando no se mando nada, porque
 * una cuenta inexistente, un dato ilegible o una cuenta dada de baja deben recibir
 * <em>exactamente</em> la misma respuesta que una real: asi la pantalla no sirve para descubrir
 * quien esta registrado. {@code canal} lo decide el tipo que se pidio, no la cuenta.</p>
 *
 * <p><strong>Sin contadores (docs/54 seccion 6.9.8):</strong> este endpoint no tiene sesion, asi que
 * la respuesta no puede llevar ningun dato que dependa de la cuenta. Si aqui se agregara, por
 * ejemplo, cuantos codigos quedan o cuando se mando el ultimo, una cuenta con envios previos
 * responderia distinto que un correo inexistente y el endpoint volveria a delatar quien existe.</p>
 */
public record CodigoEnviado(boolean enviado, CanalEnvio canal) {
}
