package mx.rutaluvianos.catalogo.domain.politica;

import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.error.SinPermiso;
import mx.rutaluvianos.catalogo.domain.estado.RolDeNegocio;
import mx.rutaluvianos.catalogo.domain.valor.Actor;
import mx.rutaluvianos.catalogo.domain.valor.AsignacionDeRol;

/**
 * Quién puede tocar el catálogo de un negocio (docs/84 §5.2). La regla es una sola y es estricta:
 * hace falta un rol <strong>en ese negocio</strong>; un rol en otro negocio, o uno de plataforma,
 * no sirve. Sin rol, siempre {@link SinPermiso} con el mismo mensaje, exista o no el negocio.
 *
 * <p>Los permisos finos por persona (docs/43, docs/69) todavía no existen: por ahora escribir
 * es de {@code dueno} y {@code encargado}, y leer también de {@code empleado}.</p>
 */
public final class PoliticaDeAcceso {

    private PoliticaDeAcceso() {
    }

    /** Crear o editar productos: {@code dueno} o {@code encargado} de ese negocio. */
    public static AsignacionDeRol exigirEscribir(Actor actor, UUID negocioId) {
        return actor.rolEn(negocioId, RolDeNegocio.DUENO, RolDeNegocio.ENCARGADO)
                .orElseThrow(SinPermiso::new);
    }

    /** Ver los productos: {@code dueno}, {@code encargado} o {@code empleado} de ese negocio. */
    public static AsignacionDeRol exigirLeer(Actor actor, UUID negocioId) {
        return actor.rolEn(negocioId, RolDeNegocio.DUENO, RolDeNegocio.ENCARGADO, RolDeNegocio.EMPLEADO)
                .orElseThrow(SinPermiso::new);
    }
}
