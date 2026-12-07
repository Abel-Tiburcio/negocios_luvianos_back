package mx.rutaluvianos.identidad.domain.estado;

import mx.rutaluvianos.identidad.domain.politica.UmbralNivel;
import mx.rutaluvianos.identidad.domain.valor.Dinero;
import java.util.Map;
import java.util.Objects;

/**
 * Nivel de confianza del usuario (docs/50 seccion 4).
 *
 * <p>El enum conoce <strong>la regla</strong> (monto + entregas + antiguedad), pero
 * <strong>no</strong> los montos ni los plazos: llegan en un {@link UmbralNivel} por parametro,
 * porque viven en configuracion.</p>
 */
public enum NivelConfianza {

    NUEVO(0, "Nuevo"),
    CONFIABLE(1, "Confiable"),
    FRECUENTE(2, "Frecuente"),
    PREFERENTE(3, "Preferente");

    private final int orden;
    private final String etiqueta;

    NivelConfianza(int orden, String etiqueta) {
        this.orden = orden;
        this.etiqueta = etiqueta;
    }

    public int orden() {
        return orden;
    }

    public String etiqueta() {
        return etiqueta;
    }

    public boolean esMayorOIgualA(NivelConfianza otro) {
        Objects.requireNonNull(otro, "El nivel a comparar es obligatorio");
        return orden >= otro.orden;
    }

    /** La regla de docs/50 seccion 4, con los numeros que llegan por parametro. */
    public boolean cumple(UmbralNivel umbral, Dinero montoComprado, int pedidosEntregados, long diasDeAntiguedad) {
        Objects.requireNonNull(umbral, "El umbral del nivel es obligatorio");
        Objects.requireNonNull(montoComprado, "El monto comprado es obligatorio");
        return montoComprado.esMayorOIgualA(umbral.montoMinimo())
                && pedidosEntregados >= umbral.entregasMinimas()
                && diasDeAntiguedad >= umbral.diasMinimos();
    }

    /**
     * Nivel mas alto que cumple sus tres requisitos. Si un nivel no tiene umbral configurado,
     * se ignora (asi se puede arrancar solo con los niveles que el negocio configure).
     */
    public static NivelConfianza evaluar(Dinero montoComprado, int pedidosEntregados, long diasDeAntiguedad,
                                         Map<NivelConfianza, UmbralNivel> umbrales) {
        Objects.requireNonNull(montoComprado, "El monto comprado es obligatorio");
        Objects.requireNonNull(umbrales, "Los umbrales de nivel son obligatorios");
        if (pedidosEntregados < 0 || diasDeAntiguedad < 0) {
            throw new IllegalArgumentException("Los contadores del nivel no pueden ser negativos");
        }
        NivelConfianza alcanzado = NUEVO;
        for (NivelConfianza nivel : values()) {
            UmbralNivel umbral = umbrales.get(nivel);
            if (umbral != null
                    && nivel.cumple(umbral, montoComprado, pedidosEntregados, diasDeAntiguedad)
                    && nivel.orden > alcanzado.orden) {
                alcanzado = nivel;
            }
        }
        return alcanzado;
    }

    @Override
    public String toString() {
        return etiqueta;
    }
}
