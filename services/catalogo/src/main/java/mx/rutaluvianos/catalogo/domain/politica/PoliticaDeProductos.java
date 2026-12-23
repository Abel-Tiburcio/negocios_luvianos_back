package mx.rutaluvianos.catalogo.domain.politica;

import mx.rutaluvianos.catalogo.domain.error.NegocioNoActivo;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeNegocio;
import mx.rutaluvianos.catalogo.domain.modelo.Negocio;

/**
 * Cuándo un negocio puede poner productos a la venta (docs/88 P2, decisión 1): solo un negocio {@code ACTIVO}, es decir,
 * aprobado por el admin. Uno en {@code BORRADOR}, {@code EN_REVISION} o {@code SUSPENDIDO} no crea productos ni artículos
 * ni publica ni reactiva (409).
 */
public final class PoliticaDeProductos {

    private PoliticaDeProductos() {
    }

    public static void exigirNegocioActivo(Negocio negocio) {
        if (negocio.estado() != EstadoDeNegocio.ACTIVO) {
            throw new NegocioNoActivo();
        }
    }
}
