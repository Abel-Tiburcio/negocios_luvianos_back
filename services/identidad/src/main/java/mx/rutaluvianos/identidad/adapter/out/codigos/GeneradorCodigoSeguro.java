package mx.rutaluvianos.identidad.adapter.out.codigos;

import java.security.SecureRandom;
import java.util.Locale;

import org.springframework.stereotype.Component;

import mx.rutaluvianos.identidad.application.port.salida.GeneradorCodigo;

/**
 * Código de 6 dígitos con {@link SecureRandom} (docs/54 §6.6 bis).
 *
 * <p>Siempre son seis caracteres: los ceros a la izquierda se conservan ({@code 004271}). El
 * código en claro solo viaja del caso de uso al enviador; este adaptador no lo registra, no lo
 * cachea y no lo guarda.</p>
 */
@Component
public class GeneradorCodigoSeguro implements GeneradorCodigo {

    private static final int LIMITE = 1_000_000;

    private final SecureRandom azar = new SecureRandom();

    @Override
    public String generar() {
        return String.format(Locale.ROOT, "%06d", azar.nextInt(LIMITE));
    }
}
