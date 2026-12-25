package mx.rutaluvianos.catalogo.domain.politica;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.error.ImagenDemasiadoGrande;
import mx.rutaluvianos.catalogo.domain.error.ImagenInvalida;
import mx.rutaluvianos.catalogo.domain.error.LimiteDePlanExcedido;
import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;
import mx.rutaluvianos.catalogo.domain.modelo.ImagenProducto;
import mx.rutaluvianos.catalogo.domain.modelo.LimiteDePlan;

/**
 * Las reglas de las fotos de un producto (docs/84 R6 y R7; docs/90 F1 a F10, F14, F15):
 *
 * <ul>
 *   <li>Un archivo pesa a lo sumo lo que dice la configuración (5 MB) y mide a lo sumo 8,000 px de lado y 40 megapíxeles; se
 *       comprueba con las medidas de la cabecera, ANTES de decodificar.</li>
 *   <li>Caben las fotos que deja el plan ({@code max_fotos}; nulo = sin límite del plan) y <strong>nunca más de
 *       {@link #TOPE_POR_PRODUCTO}</strong> por producto (R6). Sin plan configurado no se sube nada.</li>
 *   <li>La fila de fotos va de 1 a n sin huecos y la primera nace principal; al borrar la principal, la siguiente por orden lo es.</li>
 * </ul>
 *
 * <p>El 5 NO es un valor de plan (esos los fija el administrador): es el tope absoluto de docs/05 §6 y también lo vigila un CHECK
 * de la base.</p>
 */
public final class PoliticaDeImagenes {

    /** Fotos por producto, pase lo que pase con el plan (docs/05 §6: 1 a 5). */
    public static final int TOPE_POR_PRODUCTO = 5;

    private PoliticaDeImagenes() {
    }

    /** El archivo cabe en el peso máximo de entrada. */
    public static void exigirPesoDeEntrada(long bytes, long maximoDeBytes) {
        if (bytes > maximoDeBytes) {
            throw new ImagenDemasiadoGrande("La foto pesa demasiado: el máximo es %d MB".formatted(maximoDeBytes / (1024 * 1024)));
        }
    }

    /** Las medidas de la cabecera caben en el lado y los megapíxeles máximos; una medida cero o negativa es una cabecera rota. */
    public static void exigirMedidas(long ancho, long alto, int ladoMaximo, long pixelesMaximos) {
        if (ancho <= 0 || alto <= 0) {
            throw new ImagenInvalida("La foto está dañada");
        }
        if (ancho > ladoMaximo || alto > ladoMaximo) {
            throw new ImagenDemasiadoGrande("La foto mide demasiado: el lado mayor puede ser de %d px como máximo".formatted(ladoMaximo));
        }
        if (ancho * alto > pixelesMaximos) {
            throw new ImagenDemasiadoGrande("La foto tiene demasiados megapíxeles: el máximo es %d".formatted(pixelesMaximos / 1_000_000));
        }
    }

    /** Cabe una foto más: primero lo que dice el plan (409 con el límite en el mensaje) y después el tope absoluto. */
    public static void exigirQueCabeOtra(LimiteDePlan plan, int fotosActuales) {
        Integer limite = PoliticaDeLimitesDePlan.exigirPlan(plan).maxFotos();
        if (limite != null && fotosActuales + 1 > limite) {
            throw LimiteDePlanExcedido.deFotos(limite);
        }
        if (fotosActuales + 1 > TOPE_POR_PRODUCTO) {
            throw LimiteDePlanExcedido.deFotosPorProducto(TOPE_POR_PRODUCTO);
        }
    }

    /**
     * La lista pedida para reordenar tiene EXACTAMENTE las fotos del producto, cada una una vez (400 si hay ids ajenos, repetidos,
     * nulos o faltantes). Devuelve el orden pedido.
     */
    public static List<UUID> exigirOrdenCompleto(List<ImagenProducto> actuales, List<UUID> pedido) {
        if (pedido == null) {
            throw new SolicitudDeCatalogoInvalida("Falta la lista con el orden de las fotos");
        }
        Set<UUID> pedidas = new HashSet<>();
        for (UUID id : pedido) {
            if (id == null || !pedidas.add(id)) {
                throw new SolicitudDeCatalogoInvalida("El orden trae una foto vacía o repetida");
            }
        }
        Set<UUID> existentes = new HashSet<>();
        actuales.forEach(imagen -> existentes.add(imagen.id()));
        if (!pedidas.equals(existentes)) {
            throw new SolicitudDeCatalogoInvalida("El orden debe traer exactamente las fotos del producto, cada una una vez");
        }
        return List.copyOf(pedido);
    }
}
