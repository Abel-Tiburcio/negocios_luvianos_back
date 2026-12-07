package mx.rutaluvianos.identidad.application.dto;


/**
 * Lo que devuelve {@code CerrarSesion} (docs/55 seccion 6, CU-05).
 *
 * <p>Siempre es {@code true}, incluso si el token no existia o la sesion ya estaba cerrada: cerrar
 * dos veces no es un fallo y la respuesta no debe decir si ese token era real (docs/55 seccion 6).
 * El campo existe porque es la forma que el documento fija ({@code {cerrada: true}}).</p>
 */
public record ResultadoCierre(boolean cerrada) {
}
