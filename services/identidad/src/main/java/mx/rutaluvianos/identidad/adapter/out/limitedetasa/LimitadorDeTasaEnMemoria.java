package mx.rutaluvianos.identidad.adapter.out.limitedetasa;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import mx.rutaluvianos.identidad.application.dto.TopeDeTasa;
import mx.rutaluvianos.identidad.application.port.salida.LimitadorDeTasa;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;

/**
 * Límite de tasa en memoria con <strong>ventana deslizante</strong> (decisiones 271 a 274, docs/85 §5).
 *
 * <p>Por cada llave guarda los instantes de sus peticiones aceptadas dentro de la ventana: una petición
 * cabe si, descartados los instantes más viejos que la ventana, quedan menos que el máximo. A diferencia
 * de una ventana fija, no deja pasar «30 al final del minuto y 30 al inicio del siguiente». Una petición
 * negada <strong>no</strong> se anota: quien insiste no se alarga la espera, y la espera que se informa
 * es exacta (cuando sale el instante más viejo).</p>
 *
 * <p><strong>La memoria no crece con basura</strong> (R9): (1) cada llave guarda a lo sumo {@code maximo}
 * instantes; (2) las llaves cuya última petición ya salió de su ventana se descartan por barrido
 * periódico; (3) si aun así hay más de {@code maxLlaves}, se descartan primero las menos usadas
 * recientemente. Con millones de IP o de correos distintos el mapa nunca pasa del tope. El costo de ese
 * tope es de quien ataca: una llave descartada empieza de cero, pero solo las menos recientes.</p>
 *
 * <p>El tiempo lo da el puerto {@link Reloj}: las pruebas avanzan la ventana sin dormir. Es un contador
 * por proceso: con más de una instancia pasa a Redis (deuda de docs/71 §5).</p>
 */
@Component
public class LimitadorDeTasaEnMemoria implements LimitadorDeTasa {

    /** Cada cuánto, como máximo, se recorre todo el mapa para tirar las llaves vencidas. */
    private static final Duration INTERVALO_DE_BARRIDO = Duration.ofSeconds(10);

    private final Reloj reloj;
    private final int maxLlaves;
    /** Orden de acceso: la primera entrada es la llave usada hace más tiempo. */
    private final Map<String, Ventana> llaves = new LinkedHashMap<>(256, 0.75f, true);
    private Instant ultimoBarrido;

    public LimitadorDeTasaEnMemoria(Reloj reloj,
            @Value("${rutaluvianos.limite-de-tasa.max-llaves}") int maxLlaves) {
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
        if (maxLlaves <= 0) {
            throw new IllegalArgumentException(
                    "rutaluvianos.limite-de-tasa.max-llaves tiene que ser mayor que cero: %d".formatted(maxLlaves));
        }
        this.maxLlaves = maxLlaves;
    }

    @Override
    public synchronized Decision intentar(String llave, TopeDeTasa tope) {
        Objects.requireNonNull(llave, "La llave es obligatoria");
        Objects.requireNonNull(tope, "El tope es obligatorio");
        Instant ahora = reloj.ahora();
        Ventana ventana = llaves.computeIfAbsent(llave, k -> new Ventana());
        ventana.descartarAnterioresA(ahora.minus(tope.ventana()));

        Decision decision;
        if (ventana.cuantas() >= tope.maximo()) {
            // Se libera un cupo cuando sale la petición más vieja de la ventana.
            Duration falta = Duration.between(ahora, ventana.masVieja().plus(tope.ventana()));
            decision = Decision.rechazar(enSegundosCompletos(falta));
        } else {
            ventana.anotar(ahora);
            decision = Decision.aceptar();
        }
        ventana.venceEn = ahora.plus(tope.ventana());
        acotar(ahora);
        return decision;
    }

    /** Cuántas llaves se recuerdan ahora mismo (para comprobar que la memoria está acotada). */
    public synchronized int llavesRecordadas() {
        return llaves.size();
    }

    private void acotar(Instant ahora) {
        if (ultimoBarrido == null || !ahora.isBefore(ultimoBarrido.plus(INTERVALO_DE_BARRIDO))) {
            llaves.values().removeIf(v -> !v.venceEn.isAfter(ahora));
            ultimoBarrido = ahora;
        }
        // Si el barrido no basta (muchas llaves vivas a la vez), se tiran las menos usadas recientemente.
        var iterador = llaves.entrySet().iterator();
        while (llaves.size() > maxLlaves && iterador.hasNext()) {
            iterador.next();
            iterador.remove();
        }
    }

    /** Sube al segundo completo, con mínimo 1: {@code Retry-After} es un número entero de segundos. */
    private static Duration enSegundosCompletos(Duration espera) {
        long milis = Math.max(espera.toMillis(), 0);
        long segundos = Math.max(1, (milis + 999) / 1000);
        return Duration.ofSeconds(segundos);
    }

    /** Las peticiones aceptadas de una llave, de la más vieja a la más nueva. */
    private static final class Ventana {

        private final Deque<Instant> instantes = new ArrayDeque<>();
        private Instant venceEn = Instant.MIN;

        void descartarAnterioresA(Instant corte) {
            // Una petición hecha exactamente en el corte ya salió de la ventana (borde exclusivo).
            while (!instantes.isEmpty() && !instantes.peekFirst().isAfter(corte)) {
                instantes.removeFirst();
            }
        }

        int cuantas() {
            return instantes.size();
        }

        Instant masVieja() {
            return instantes.peekFirst();
        }

        void anotar(Instant instante) {
            instantes.addLast(instante);
        }
    }
}
