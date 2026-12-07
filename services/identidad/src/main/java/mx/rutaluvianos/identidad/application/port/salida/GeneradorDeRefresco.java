package mx.rutaluvianos.identidad.application.port.salida;

/**
 * Puerto de salida para crear el <strong>token de refresco</strong> de una sesión (docs/70 §3.2).
 *
 * <p>Sustituye al antiguo {@code GeneradorToken}: desde la decisión 192 el acceso es un JWT y lo
 * único opaco que queda es el refresco. Son 32 bytes de {@code SecureRandom} en base64url
 * (43 caracteres) y <strong>no</strong> es un JWT a propósito: tiene que poder revocarse en el acto,
 * y para eso sirve una fila de la tabla {@code sesion}.</p>
 *
 * <p>El valor en claro solo se muestra una vez al cliente; lo que se guarda es su {@code SHA-256}
 * (docs/55 §7). Este puerto no decide el hash: eso es una función pura de la aplicación
 * ({@code HuellaDeToken}).</p>
 */
public interface GeneradorDeRefresco {

    String generar();
}
