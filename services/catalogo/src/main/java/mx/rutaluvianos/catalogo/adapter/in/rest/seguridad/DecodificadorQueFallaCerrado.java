package mx.rutaluvianos.catalogo.adapter.in.rest.seguridad;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

/**
 * Envuelve al decodificador para que <strong>todo fallo sea un token rechazado (401)</strong>.
 *
 * <p>Spring trata distinto un token malo ({@link BadJwtException}: 401) y un fallo «interno» al decodificar,
 * como no poder leer el JWKS: ese lo relanza el filtro y termina en un 500 sin el cuerpo de la plataforma. Aquí
 * los dos salen igual: sin verificar no hay acceso, con el mismo 401 de siempre.</p>
 *
 * <p><strong>El registro no se puede inundar:</strong> quien manda ráfagas de tokens con {@code kid} falsos haría
 * una línea de registro por petición. Se escribe <strong>un solo WARN por ventana</strong> (la primera vez de cada
 * ventana), y al abrirse la siguiente un resumen con cuántos fallos hubo mientras tanto. Solo se registra la clase
 * del fallo y el conteo: nunca el token ni el mensaje de la excepción, que podría traerlo.</p>
 */
final class DecodificadorQueFallaCerrado implements JwtDecoder {

    private static final Logger REGISTRO = LoggerFactory.getLogger(DecodificadorQueFallaCerrado.class);

    private final JwtDecoder delegado;
    private final Clock reloj;
    private final Duration ventana;
    private Instant inicioDeVentana;
    private long suprimidos;

    DecodificadorQueFallaCerrado(JwtDecoder delegado, Clock reloj, Duration ventana) {
        this.delegado = Objects.requireNonNull(delegado, "El decodificador es obligatorio");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
        this.ventana = Objects.requireNonNull(ventana, "La ventana del registro es obligatoria");
        if (ventana.isZero() || ventana.isNegative()) {
            throw new IllegalArgumentException("La ventana del registro de fallos tiene que ser mayor que cero");
        }
    }

    @Override
    public Jwt decode(String token) throws JwtException {
        try {
            return delegado.decode(token);
        } catch (BadJwtException rechazado) {
            throw rechazado;
        } catch (RuntimeException noSePudoVerificar) {
            registrar(noSePudoVerificar.getClass().getSimpleName());
            throw new BadJwtException("El token no se pudo verificar");
        }
    }

    private synchronized void registrar(String clase) {
        Instant ahora = reloj.instant();
        if (inicioDeVentana == null || !ahora.isBefore(inicioDeVentana.plus(ventana))) {
            long anteriores = suprimidos;
            inicioDeVentana = ahora;
            suprimidos = 0;
            if (anteriores > 0) {
                REGISTRO.warn("Se rechazaron {} tokens mas sin poder verificarlos en la ventana anterior", anteriores);
            }
            REGISTRO.warn("No se pudo verificar un token (se rechaza); fallo de tipo {}. Los siguientes de esta ventana solo se cuentan", clase);
        } else {
            suprimidos++;
        }
    }
}
