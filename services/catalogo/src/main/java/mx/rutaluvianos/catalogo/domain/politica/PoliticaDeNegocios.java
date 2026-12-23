package mx.rutaluvianos.catalogo.domain.politica;

import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.error.CuentaNoVerificada;
import mx.rutaluvianos.catalogo.domain.error.DecisionSobreNegocioPropio;
import mx.rutaluvianos.catalogo.domain.error.ErrorDominio;
import mx.rutaluvianos.catalogo.domain.error.NegocioNoEncontrado;
import mx.rutaluvianos.catalogo.domain.error.SinPermiso;
import mx.rutaluvianos.catalogo.domain.estado.RolDeNegocio;
import mx.rutaluvianos.catalogo.domain.modelo.Negocio;
import mx.rutaluvianos.catalogo.domain.valor.Actor;

/**
 * Quién puede hacer qué con un negocio (docs/84 §5.2 y §5.3; docs/87 🟡 1 y 4).
 *
 * <ul>
 *   <li><strong>Crear o editar:</strong> una cuenta verificada y activa (el token trae {@code est=ACTIVO}).</li>
 *   <li><strong>Ser la persona dueña:</strong> el {@code usuario_dueno_id} guardado es el {@code sub} del token, o el token trae
 *       el rol {@code dueno:<id>} de ese negocio. Cualquier otra persona recibe el mismo {@link SinPermiso} exista o no
 *       el negocio (docs/84 C23).</li>
 *   <li><strong>Decidir (aprobar, rechazar, suspender, reactivar, autorizar):</strong> {@code admin}, y nunca sobre un negocio
 *       propio (N23). La comprobación de {@code admin} con el segundo paso es de {@link PoliticaDeAdministracion}.</li>
 * </ul>
 */
public final class PoliticaDeNegocios {

    private PoliticaDeNegocios() {
    }

    public static void exigirCuentaActiva(Actor actor) {
        if (!actor.cuentaActiva()) {
            throw new CuentaNoVerificada();
        }
    }

    /** {@code true} si el actor es la persona dueña de ese negocio. */
    public static boolean esDueno(Actor actor, Negocio negocio) {
        return negocio.usuarioDuenoId().equals(actor.usuarioId())
                || actor.rolEn(negocio.id(), RolDeNegocio.DUENO).isPresent();
    }

    /**
     * La referencia del permiso que se anota en la auditoría ({@code dueno:<id>}); lanza {@link SinPermiso} si no lo es.
     */
    public static String exigirDueno(Actor actor, Negocio negocio) {
        if (!esDueno(actor, negocio)) {
            throw new SinPermiso();
        }
        return "%s:%s".formatted(RolDeNegocio.DUENO.codigo(), negocio.id());
    }

    /**
     * El rechazo cuando el negocio no se ve: quien no tiene el rol {@code dueno:<id>} en el token recibe el mismo
     * {@link SinPermiso} que si el negocio fuera de otra persona (no se averigua qué negocios existen); quien sí lo tiene,
     * un 404 (como en el paso 1).
     */
    public static ErrorDominio ausente(Actor actor, UUID negocioId) {
        return actor.rolEn(negocioId, RolDeNegocio.DUENO).isPresent() ? new NegocioNoEncontrado() : new SinPermiso();
    }

    /** Un admin no decide sobre un negocio que es suyo: ni por el dueño guardado ni por tener el rol {@code dueno:<id>}. */
    public static void exigirQueNoSeaSuyo(Actor admin, Negocio negocio) {
        if (esDueno(admin, negocio)) {
            throw new DecisionSobreNegocioPropio();
        }
    }
}
