package mx.rutaluvianos.catalogo.domain.valor;

import java.math.BigDecimal;
import java.util.Objects;

import mx.rutaluvianos.catalogo.domain.error.ImporteInvalido;

/**
 * Un importe de dinero: {@code DECIMAL(12,2)}, nunca coma flotante (AGENTS.md regla 8; docs/84 R4).
 *
 * <p><strong>Qué se rechaza (400):</strong> más de 2 decimales (se mira la escala tal como llegó: {@code 10.999} y
 * {@code 10.500} no pasan), más de 10 dígitos enteros (cabría 12 en total con los decimales: {@code 1e999} no pasa, y se
 * rechaza antes de crear ningún número enorme), y el signo que no toca: el precio debe ser mayor a 0 y el costo, 0 o más.
 * El importe guardado siempre queda con escala 2. Los errores no repiten lo recibido.</p>
 */
public record Dinero(BigDecimal importe) {

    /** Decimales del importe. */
    public static final int ESCALA = 2;

    /** Dígitos enteros que caben en {@code DECIMAL(12,2)}. */
    public static final int MAXIMO_DE_DIGITOS_ENTEROS = 10;

    public Dinero {
        Objects.requireNonNull(importe, "El importe es obligatorio");
        if (importe.scale() > ESCALA) {
            throw new ImporteInvalido("El importe no puede traer más de 2 decimales");
        }
        if ((long) importe.precision() - importe.scale() > MAXIMO_DE_DIGITOS_ENTEROS) {
            throw new ImporteInvalido("El importe es demasiado grande");
        }
        importe = importe.setScale(ESCALA);
    }

    /** El precio de un artículo: mayor a 0. */
    public static Dinero precio(BigDecimal crudo) {
        if (crudo == null) {
            throw new ImporteInvalido("Falta el precio");
        }
        Dinero dinero = new Dinero(crudo);
        if (dinero.importe().signum() <= 0) {
            throw new ImporteInvalido("El precio debe ser mayor a 0");
        }
        return dinero;
    }

    /** El costo de un artículo: 0 o más; {@code null} (sin costo) se permite y devuelve {@code null}. */
    public static Dinero costoONulo(BigDecimal crudo) {
        if (crudo == null) {
            return null;
        }
        Dinero dinero = new Dinero(crudo);
        if (dinero.importe().signum() < 0) {
            throw new ImporteInvalido("El costo no puede ser negativo");
        }
        return dinero;
    }
}
