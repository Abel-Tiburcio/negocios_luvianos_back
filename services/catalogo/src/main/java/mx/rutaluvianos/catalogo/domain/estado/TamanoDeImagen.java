package mx.rutaluvianos.catalogo.domain.estado;

/**
 * Los tres tamaños en que el servidor recompone cada foto (docs/05 §6, docs/90 decisión 4): 200 px para la lista, 600 px para la
 * tarjeta y 1,200 px para el detalle. El número es el lado mayor; una imagen más chica no se agranda.
 */
public enum TamanoDeImagen {

    LADO_200(200),
    LADO_600(600),
    LADO_1200(1200);

    private final int ladoMayor;

    TamanoDeImagen(int ladoMayor) {
        this.ladoMayor = ladoMayor;
    }

    /** El lado mayor, en píxeles, al que se reduce (nunca se agranda). */
    public int ladoMayor() {
        return ladoMayor;
    }
}
