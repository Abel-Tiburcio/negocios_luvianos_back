package mx.rutaluvianos.identidad.adapter.sesionesrevocadas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.adapter.out.sesionesrevocadas.SesionesRevocadasEnMemoria;
import mx.rutaluvianos.identidad.application.dobles.RelojFijo;
import mx.rutaluvianos.identidad.domain.valor.SesionId;

/**
 * La lista negra en memoria caduca sola (decisión 194, docs/71 §1.5): pasada la vigencia del
 * acceso, el {@code sid} deja de estar revocado y la entrada se puede olvidar.
 *
 * <p>Vive en el paquete {@code adapter/sesionesrevocadas} (no en {@code adapter/out/...}) para que
 * el candado «interfaces primero» no confunda esta prueba con un adaptador de producción; la clase
 * bajo prueba sí vive en {@code adapter/out/sesionesrevocadas}.</p>
 */
class SesionesRevocadasEnMemoriaTest {

    private static final Instant INICIO = Instant.parse("2026-12-06T10:00:00Z");
    private static final Duration QUINCE_MINUTOS = Duration.ofMinutes(15);

    private final RelojFijo reloj = new RelojFijo(INICIO);
    private final SesionesRevocadasEnMemoria lista = new SesionesRevocadasEnMemoria(reloj);

    @Test
    @DisplayName("una sesión revocada lo está hasta que vence el acceso, y después ya no")
    void caducaPerezosaCuandoVenceElAcceso() {
        SesionId sesion = SesionId.generar();

        assertFalse(lista.estaRevocada(sesion), "sin revocar, no está en la lista");

        lista.revocar(sesion, INICIO.plus(QUINCE_MINUTOS));
        assertTrue(lista.estaRevocada(sesion), "recién cerrada, el acceso muere en el acto");

        reloj.avanzar(QUINCE_MINUTOS.minusSeconds(1));
        assertTrue(lista.estaRevocada(sesion), "un segundo antes todavía no vale");

        reloj.avanzar(Duration.ofSeconds(1));
        assertFalse(lista.estaRevocada(sesion),
                "cumplida la vigencia del acceso, la entrada sobra y caduca");
    }

    @Test
    @DisplayName("revocar dos veces conserva el vencimiento más lejano")
    void revocarDosVecesNoAcortaLaLista() {
        SesionId sesion = SesionId.generar();

        lista.revocar(sesion, INICIO.plus(QUINCE_MINUTOS));
        lista.revocar(sesion, INICIO.plusSeconds(5));

        reloj.avanzar(Duration.ofMinutes(1));
        assertTrue(lista.estaRevocada(sesion),
                "un cierre repetido no puede resucitar el acceso");
    }

    @Test
    @DisplayName("las entradas vencidas se barren: la lista no crece sin límite")
    void barreLasVencidasAlRevocar() throws Exception {
        // 50 revocaciones que ya nacen vencidas: sin barrido se quedarían para siempre en el mapa
        // (revisión 7b-2, observación no bloqueante; con el barrido, el mapa no pasa de 1).
        for (int i = 0; i < 50; i++) {
            lista.revocar(SesionId.generar(), INICIO.minusSeconds(1));
        }
        lista.revocar(SesionId.generar(), INICIO.plus(QUINCE_MINUTOS));

        assertEquals(1, tamanoDelMapa(), "solo debe quedar la entrada que aún no ha vencido");
    }

    private int tamanoDelMapa() throws Exception {
        Field campo = SesionesRevocadasEnMemoria.class.getDeclaredField("hasta");
        campo.setAccessible(true);
        return ((Map<?, ?>) campo.get(lista)).size();
    }
}
