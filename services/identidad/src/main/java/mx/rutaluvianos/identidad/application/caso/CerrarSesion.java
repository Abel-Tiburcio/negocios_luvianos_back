package mx.rutaluvianos.identidad.application.caso;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import mx.rutaluvianos.identidad.application.dto.ResultadoCierre;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioSesiones;
import mx.rutaluvianos.identidad.application.port.salida.SesionesRevocadas;
import mx.rutaluvianos.identidad.domain.modelo.Sesion;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.error.SesionRevocada;
import mx.rutaluvianos.identidad.domain.error.SesionVencida;

/**
 * CU-05: cerrar la sesion que viaja en el token (docs/55 seccion 6, docs/70 §1).
 *
 * <p>Desde la decision 192 se cierra <strong>por identificador de sesion</strong>, no por el token
 * en claro: el acceso es un JWT que no se guarda en ninguna tabla y lo que este caso de uso revoca
 * es el <strong>refresco</strong> (la fila de {@code sesion}). El {@code sid} del claim lo pone el
 * adaptador REST; aqui no se ve ningun token.</p>
 *
 * <p><strong>Logout inmediato (decision 194, docs/71 §1.5):</strong> ademas de revocar el refresco,
 * el {@code sid} entra en la lista negra {@link SesionesRevocadas} hasta
 * {@code ahora + acceso-ttl}. La validacion del JWT consulta esa lista, asi que el acceso deja de
 * servir <strong>en el mismo segundo del cierre</strong> y no cuando vence. Sin la lista, el JWT
 * seguiria dando 200 durante sus 15 minutos, porque un JWT se valida por firma y no pregunta a
 * nadie.</p>
 *
 * <p>La lista vive en memoria (una implementacion por proceso): <strong>con mas de una instancia</strong>
 * habria que compartirla en Redis, o cada instancia aceptaria el token que otra cerro (deuda
 * anotada en docs/71 §5). Al reiniciar se pierde, pero el hueco queda acotado por la vigencia del
 * acceso.</p>
 *
 * <p>Cerrar dos veces no es un fallo: si la sesion no existe, ya estaba revocada o ya estaba en la
 * lista, la salida es la misma que un cierre real. Asi la pantalla no sirve para averiguar si un
 * token era valido. En HTTP, la segunda llamada con el mismo acceso ya recibe 401 porque el token
 * murio en el primer cierre. Una sesion <strong>vencida</strong> tambien sale neutra (decision 194,
 * docs/71 «H4»): no hay refresco que revocar, pero el ACCESO con ese sid se mete en la lista negra
 * para que expire en el acto. Cerrar nunca es un error para el cliente.
 * existio y la persona debe volver a entrar. No cierra las demas sesiones de la persona: eso es
 * {@link mx.rutaluvianos.identidad.application.port.salida.RepositorioSesiones#revocarTodasDe} y lo usara
 * el cambio de contrasena.</p>
 */
public final class CerrarSesion {

    private final RepositorioSesiones sesiones;
    private final SesionesRevocadas revocadas;
    private final Reloj reloj;
    private final Duration vigenciaDelAcceso;

    /**
     * @param vigenciaDelAcceso cuanto tiempo hay que recordar el {@code sid} en la lista negra;
     *                          el acceso no puede vivir mas que eso (15 min, 12 h en {@code qa})
     */
    public CerrarSesion(RepositorioSesiones sesiones,
                        SesionesRevocadas revocadas,
                        Reloj reloj,
                        Duration vigenciaDelAcceso) {
        this.sesiones = Objects.requireNonNull(sesiones, "El repositorio de sesiones es obligatorio");
        this.revocadas = Objects.requireNonNull(revocadas,
                "La lista de sesiones revocadas es obligatoria");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
        Objects.requireNonNull(vigenciaDelAcceso, "La vigencia del acceso es obligatoria");
        if (vigenciaDelAcceso.isZero() || vigenciaDelAcceso.isNegative()) {
            throw new IllegalArgumentException(
                    "La vigencia del acceso tiene que ser mayor que cero: "
                            + vigenciaDelAcceso);
        }
        this.vigenciaDelAcceso = vigenciaDelAcceso;
    }

    /**
     * Revoca el refresco de esa sesion y mata el acceso en el acto.
     *
     * @param sesionId sesion del token autenticado ({@code sid}); {@code null} sale neutro
     */
    public ResultadoCierre ejecutar(SesionId sesionId) {
        Instant ahora = reloj.ahora();

        // 1. Sin sesion o sin fila: no hay refresco que cerrar, pero el acceso (si llego con un sid)
        //    tambien debe morir en el acto.
        Optional<Sesion> encontrada = buscar(sesionId);
        if (encontrada.isEmpty()) {
            meterEnLaListaNegra(sesionId, ahora);
            return new ResultadoCierre(true);
        }

        // 2. Una sesion ya revocada o ya vencida sale neutra: cerrar no es un error.
        //    El refresco vencido no se puede cerrar (ya no sirve), pero el ACCESO que llego con
        //    ese sid si debe morir en el acto (decision 194). Antes esto escapaba como 401 y el
        //    contrato dice 204 siempre (docs/59 §3.6; revision 7b-2, hallazgo H4).
        Sesion sesion = encontrada.get();
        try {
            sesion.exigirVigente(ahora);
        } catch (SesionRevocada yaCerrada) {
            meterEnLaListaNegra(sesionId, ahora);
            return new ResultadoCierre(true);
        } catch (SesionVencida yaVencida) {
            meterEnLaListaNegra(sesionId, ahora);
            return new ResultadoCierre(true);
        }

        // 3. Se cierra y se guarda: el refresco deja de servir de inmediato.
        sesion.revocar(ahora);
        sesiones.guardar(sesion);

        // 4. Y el acceso entra en la lista negra hasta que habria vencido (decision 194).
        meterEnLaListaNegra(sesionId, ahora);
        return new ResultadoCierre(true);
    }

    /** El acceso de ese sid deja de valer hasta {@code ahora + acceso-ttl}. */
    private void meterEnLaListaNegra(SesionId sesionId, Instant ahora) {
        if (sesionId != null) {
            revocadas.revocar(sesionId, ahora.plus(vigenciaDelAcceso));
        }
    }

    /** Una sesion sin identificador no puede corresponder a ninguna fila. */
    private Optional<Sesion> buscar(SesionId sesionId) {
        if (sesionId == null) {
            return Optional.empty();
        }
        return sesiones.buscarPorId(sesionId);
    }
}
