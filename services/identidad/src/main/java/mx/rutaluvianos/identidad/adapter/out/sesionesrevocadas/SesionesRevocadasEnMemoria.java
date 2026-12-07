package mx.rutaluvianos.identidad.adapter.out.sesionesrevocadas;

import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.SesionesRevocadas;
import mx.rutaluvianos.identidad.domain.valor.SesionId;

/**
 * Lista negra de accesos cerrados <strong>en memoria</strong> (decision 194, docs/71 §1.5).
 *
 * <p>Guarda cada {@code sid} revocado con el instante hasta el que hay que rechazarlo (el
 * vencimiento del acceso). La caducidad es <strong>perezosa</strong>: una entrada se borra cuando
 * se consulta ya vencida, no con una tarea de limpieza. No hay dependencias nuevas: un
 * {@link ConcurrentHashMap} y el puerto {@link Reloj}.</p>
 *
 * <p><strong>Con mas de una instancia esta clase no alcanza:</strong> cada proceso tendria su
 * propio mapa y aceptaria el token que otra instancia cerro. El dia que haya dos o mas instancias,
 * esta implementacion pasa a Redis (o a otro almacen compartido) sin cambiar el puerto
 * {@link SesionesRevocadas} (deuda anotada en docs/71 §5). Al reiniciar se pierde la lista, pero el
 * hueco queda acotado por la vigencia del acceso: como maximo, un token sobrevive lo que le quede
 * de vida, nunca mas.</p>
 *
 * <p>No registra nada: un log con el {@code sid} de una sesion cerrada no aporta y sobra.</p>
 */
@Component
public class SesionesRevocadasEnMemoria implements SesionesRevocadas {

    /** {@code sid} -> instante hasta el que sigue revocado. */
    private final ConcurrentHashMap<SesionId, Instant> hasta = new ConcurrentHashMap<>();

    private final Reloj reloj;

    public SesionesRevocadasEnMemoria(Reloj reloj) {
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
    }

    @Override
    public void revocar(SesionId sesion, Instant hasta) {
        barrerVencidas();
        Objects.requireNonNull(sesion, "La sesión revocada es obligatoria");
        Objects.requireNonNull(hasta, "El instante de caducidad es obligatorio");
        // Si ya estaba, se conserva el vencimiento mas lejano: acortar la lista por un cierre
        // repetido volveria a aceptar un acceso que ya se habia matado.
        this.hasta.merge(sesion, hasta,
                (actual, nuevo) -> actual.isAfter(nuevo) ? actual : nuevo);
    }

    /**
     * Antes de anadir, barre lo que ya vencio: sin esto un {@code sid} que nunca se vuelve a
     * presentar se quedaria para siempre y el mapa creceria una entrada por cierre de sesion
     * (revision 7b-2, observacion no bloqueante).
     */
    private void barrerVencidas() {
        Instant ahora = reloj.ahora();
        hasta.entrySet().removeIf(entrada -> !entrada.getValue().isAfter(ahora));
    }

    @Override
    public boolean estaRevocada(SesionId sesion) {
        if (sesion == null) {
            return false;
        }
        Instant limite = hasta.get(sesion);
        if (limite == null) {
            return false;
        }
        if (!reloj.ahora().isBefore(limite)) {
            // Caducidad perezosa: el acceso ya vencio por su cuenta y la entrada sobra.
            hasta.remove(sesion, limite);
            return false;
        }
        return true;
    }
}
