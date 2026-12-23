package mx.rutaluvianos.catalogo.domain.politica;

import mx.rutaluvianos.catalogo.domain.error.SegundoPasoRequerido;
import mx.rutaluvianos.catalogo.domain.error.SinPermisoDeAdministracion;
import mx.rutaluvianos.catalogo.domain.valor.Actor;

/**
 * Quién puede administrar el catálogo global (categorías y atributos): solo el rol {@code admin}, y solo con la
 * sesión que pasó el segundo paso (docs/59 §segundo paso, docs/52). La ruta ya lo exige en el borde; esta es la
 * segunda puerta, dentro del caso de uso, por si alguien llega al núcleo sin pasar por la ruta.
 */
public final class PoliticaDeAdministracion {

    private PoliticaDeAdministracion() {
    }

    public static void exigirAdmin(Actor actor) {
        if (!actor.esAdmin()) {
            throw new SinPermisoDeAdministracion();
        }
        if (!actor.conSegundoPaso()) {
            throw new SegundoPasoRequerido();
        }
    }
}
