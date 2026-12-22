package mx.rutaluvianos.catalogo.adapter.in.rest.seguridad;

import java.io.IOException;
import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

import com.nimbusds.jose.KeySourceException;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSelector;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;

/**
 * Las claves públicas de `identidad` con <strong>caché, rotación por {@code kid} y falla cerrada</strong>, medidas con
 * un {@link Clock} que las pruebas controlan (sin dormir).
 *
 * <ul>
 *   <li><strong>Caché:</strong> el JWKS se recuerda {@code vigencia}. Vencida, se vuelve a pedir; una clave retirada
 *       deja de servir en cuanto vence.</li>
 *   <li><strong>Rotación:</strong> si piden un {@code kid} que el caché no tiene, se vuelve a pedir el JWKS, pero a lo
 *       sumo una descarga cada {@code esperaMinima}: quien manda {@code kid} inventados no martilla a `identidad`.</li>
 *   <li><strong>Falla cerrada:</strong> si el caché venció y no se puede descargar (o no se debe todavía por la espera
 *       mínima), la excepción sube y el token se rechaza. No hay «seguir con la última copia buena».</li>
 *   <li>El tope de tamaño del JWKS lo pone quien descarga ({@link Descargador}).</li>
 * </ul>
 */
final class FuenteDeClavesConCache implements JWKSource<SecurityContext> {

    /** Cómo se baja el JWKS (en producción, HTTP con tiempos y tope de tamaño; en pruebas, lo que se quiera). */
    @FunctionalInterface
    interface Descargador {
        JWKSet descargar() throws IOException, ParseException;
    }

    private final Descargador descargador;
    private final Clock reloj;
    private final Duration vigencia;
    private final Duration esperaMinima;

    private JWKSet cache;
    private Instant cacheDesde;
    private Instant ultimoIntento;

    FuenteDeClavesConCache(Descargador descargador, Clock reloj, Duration vigencia, Duration esperaMinima) {
        this.descargador = Objects.requireNonNull(descargador, "El descargador es obligatorio");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
        this.vigencia = Objects.requireNonNull(vigencia, "La vigencia del cache es obligatoria");
        this.esperaMinima = Objects.requireNonNull(esperaMinima, "La espera minima es obligatoria");
        if (vigencia.isZero() || vigencia.isNegative()) {
            throw new IllegalArgumentException("La vigencia del cache del JWKS tiene que ser mayor que cero");
        }
        if (esperaMinima.isNegative()) {
            throw new IllegalArgumentException("La espera minima entre descargas del JWKS no puede ser negativa");
        }
    }

    @Override
    public synchronized List<JWK> get(JWKSelector selector, SecurityContext contexto) throws KeySourceException {
        Instant ahora = reloj.instant();
        if (cache == null || !ahora.isBefore(cacheDesde.plus(vigencia))) {
            cache = null;
            descargar(ahora);
        }
        List<JWK> encontradas = selector.select(cache);
        if (encontradas.isEmpty() && puedeDescargar(ahora)) {
            descargar(ahora);
            encontradas = selector.select(cache);
        }
        return encontradas;
    }

    private boolean puedeDescargar(Instant ahora) {
        return ultimoIntento == null || !ahora.isBefore(ultimoIntento.plus(esperaMinima));
    }

    private void descargar(Instant ahora) throws KeySourceException {
        if (!puedeDescargar(ahora)) {
            throw new KeySourceException("No se puede leer el JWKS: la ultima descarga fue hace muy poco");
        }
        ultimoIntento = ahora;
        try {
            JWKSet nuevo = descargador.descargar();
            cache = nuevo;
            cacheDesde = ahora;
        } catch (IOException | ParseException | RuntimeException noSePudo) {
            // Sin copia vieja: el que viene detras tampoco entra hasta que se pueda leer.
            cache = null;
            throw new KeySourceException("No se pudo leer el JWKS de identidad (%s)".formatted(noSePudo.getClass().getSimpleName()), noSePudo);
        }
    }
}
