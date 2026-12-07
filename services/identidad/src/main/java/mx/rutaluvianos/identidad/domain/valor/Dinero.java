package mx.rutaluvianos.identidad.domain.valor;

import mx.rutaluvianos.identidad.domain.error.MontoInvalido;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Monto de dinero en pesos. Nunca float ni double (AGENTS.md regla 8).
 * Siempre no negativo y con dos decimales.
 */
public record Dinero(BigDecimal monto) {

    private static final int ESCALA = 2;
    private static final BigDecimal CERO = BigDecimal.ZERO.setScale(ESCALA, RoundingMode.UNNECESSARY);

    public Dinero {
        Objects.requireNonNull(monto, "El monto es obligatorio");
        if (monto.signum() < 0) {
            throw new MontoInvalido("El monto no puede ser negativo");
        }
        if (monto.stripTrailingZeros().scale() > ESCALA) {
            throw new MontoInvalido("El monto admite máximo dos decimales");
        }
        monto = monto.setScale(ESCALA, RoundingMode.HALF_UP);
    }

    public static Dinero cero() {
        return new Dinero(CERO);
    }

    public static Dinero pesos(String cantidad) {
        Objects.requireNonNull(cantidad, "El monto es obligatorio");
        try {
            return new Dinero(new BigDecimal(cantidad.trim()));
        } catch (NumberFormatException error) {
            throw new MontoInvalido("El monto debe ser un número");
        }
    }

    public static Dinero pesos(long cantidad) {
        return new Dinero(BigDecimal.valueOf(cantidad));
    }

    public Dinero sumar(Dinero otro) {
        Objects.requireNonNull(otro, "El monto a sumar es obligatorio");
        return new Dinero(monto.add(otro.monto));
    }

    public boolean esCero() {
        return monto.signum() == 0;
    }

    public boolean esPositivo() {
        return monto.signum() > 0;
    }

    public boolean esMayorOIgualA(Dinero otro) {
        Objects.requireNonNull(otro, "El monto a comparar es obligatorio");
        return monto.compareTo(otro.monto) >= 0;
    }

    public int compararCon(Dinero otro) {
        Objects.requireNonNull(otro, "El monto a comparar es obligatorio");
        return monto.compareTo(otro.monto);
    }

    @Override
    public String toString() {
        return "$" + monto.toPlainString();
    }
}
