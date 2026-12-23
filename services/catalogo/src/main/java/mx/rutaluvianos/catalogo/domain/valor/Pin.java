package mx.rutaluvianos.catalogo.domain.valor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;

/**
 * El pin del local en el mapa (docs/87 N9): latitud y longitud en grados decimales, con seis decimales (unos 10 cm).
 * Fuera de {@code ±90} / {@code ±180} no es una coordenada, y fuera de México (un rectángulo que lo contiene; no es
 * la frontera exacta) tampoco vale para un local de Luvianos. Nunca coma flotante: {@link BigDecimal}.
 */
public record Pin(BigDecimal lat, BigDecimal lng) {

    /** Los decimales que se guardan (igual que {@code numeric(9,6)}). */
    public static final int DECIMALES = 6;

    /**
     * Hasta cuántos decimales se aceptan al escribirlo: los mismos que se guardan (seis, unos 11 cm). Uno con más es
     * un abuso o un error del cliente, no un mapa: se rechaza en vez de redondearlo en silencio.
     */
    private static final int DECIMALES_QUE_SE_ACEPTAN = DECIMALES;

    // Rectángulo que contiene a México: sur 14.5 (Suchiate), norte 32.75 (frontera norte), oeste -118.5 (isla Guadalupe),
    // este -86.7 (Cancún, isla Mujeres).
    static final BigDecimal LAT_MINIMA = new BigDecimal("14.5");
    static final BigDecimal LAT_MAXIMA = new BigDecimal("32.75");
    static final BigDecimal LNG_MINIMA = new BigDecimal("-118.5");
    static final BigDecimal LNG_MAXIMA = new BigDecimal("-86.7");

    private static final BigDecimal TOPE_GRUESO = new BigDecimal("1000");

    public Pin {
        Objects.requireNonNull(lat, "La latitud es obligatoria");
        Objects.requireNonNull(lng, "La longitud es obligatoria");
        if (lat.scale() != DECIMALES || lng.scale() != DECIMALES) {
            throw new IllegalArgumentException("El pin se guarda con %d decimales".formatted(DECIMALES));
        }
        if (lat.abs().compareTo(new BigDecimal("90")) > 0 || lng.abs().compareTo(new BigDecimal("180")) > 0) {
            throw new SolicitudDeCatalogoInvalida("El pin no es una coordenada válida");
        }
        if (lat.compareTo(LAT_MINIMA) < 0 || lat.compareTo(LAT_MAXIMA) > 0
                || lng.compareTo(LNG_MINIMA) < 0 || lng.compareTo(LNG_MAXIMA) > 0) {
            throw new SolicitudDeCatalogoInvalida("El pin está fuera de México");
        }
    }

    /**
     * Valida lo que mandó la persona. Una escala o un exponente absurdos ({@code 1e999999999}) se rechazan ANTES de
     * redondear: redondear un número así gastaría la memoria del servidor.
     */
    public static Pin de(BigDecimal lat, BigDecimal lng) {
        if (lat == null || lng == null) {
            throw new SolicitudDeCatalogoInvalida("El pin necesita latitud y longitud");
        }
        return new Pin(normalizar(lat), normalizar(lng));
    }

    private static BigDecimal normalizar(BigDecimal valor) {
        if (valor.abs().compareTo(TOPE_GRUESO) > 0 || valor.scale() > DECIMALES_QUE_SE_ACEPTAN) {
            throw new SolicitudDeCatalogoInvalida("El pin no es una coordenada válida");
        }
        return valor.setScale(DECIMALES, RoundingMode.HALF_UP);
    }
}
