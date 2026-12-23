package mx.rutaluvianos.catalogo.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.application.port.salida.RegistroDeAuditoria;
import mx.rutaluvianos.catalogo.application.port.salida.Transaccion;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDeAdministracionDeNegocio;
import mx.rutaluvianos.catalogo.application.soporte.AuditoriaNoRegistrada;
import mx.rutaluvianos.catalogo.application.soporte.OperacionAuditadaDeAdministracionDeNegocioTransaccional;
import mx.rutaluvianos.catalogo.application.soporte.OperacionAuditadaTransaccional;
import mx.rutaluvianos.catalogo.domain.estado.OrigenDeAuditoria;
import mx.rutaluvianos.catalogo.domain.estado.ResultadoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria;

/**
 * R63 y R64: «sin rastro no hay operación» también cuando la auditoría falla por algo que NO es SQL (un error del mapeador, un
 * {@code NullPointerException}, un evento mal armado). La transacción de prueba confirma lo que se escribió solo si el bloque
 * termina sin excepción: si alguien se tragara el error, lo escrito quedaría confirmado y estas pruebas fallan.
 */
class OperacionAuditadaConFalloNoSqlTest {

    private static final EventoDeAuditoria EVENTO = EventoDeAuditoria.nuevo("PRUEBA", "prueba", ResultadoDeAuditoria.OK,
            OrigenDeAuditoria.WEB, Instant.parse("2026-12-23T00:00:00Z"));

    /** Escribe en un búfer y lo confirma solo si el trabajo termina sin lanzar nada. */
    private static final class BaseDePrueba implements Transaccion, TransaccionDeAdministracionDeNegocio {
        final List<String> confirmado = new ArrayList<>();
        final List<String> pendiente = new ArrayList<>();

        private <T> T correr(Supplier<T> trabajo) {
            pendiente.clear();
            try {
                T resultado = trabajo.get();
                confirmado.addAll(pendiente);
                return resultado;
            } catch (RuntimeException fallo) {
                pendiente.clear();
                throw fallo;
            }
        }

        @Override
        public <T> T ejecutar(Supplier<T> trabajo) {
            return correr(trabajo);
        }

        @Override
        public <T> T ejecutarEnNegocio(UUID negocioId, Supplier<T> trabajo) {
            return correr(trabajo);
        }

        @Override
        public <T> T ejecutarComoAdminEnNegocio(UUID negocioId, Supplier<T> trabajo) {
            return correr(trabajo);
        }
    }

    private interface Lanzador {
        String correr(BaseDePrueba base, RegistroDeAuditoria registro, Function<String, EventoDeAuditoria> evento);
    }

    private static final Lanzador NORMAL = (base, registro, evento) -> new OperacionAuditadaTransaccional(base, registro)
            .ejecutar(() -> { }, UUID.randomUUID(), () -> {
                base.pendiente.add("escrito");
                return "listo";
            }, evento, rechazo -> null);

    private static final Lanzador DE_ADMINISTRACION = (base, registro, evento) ->
            new OperacionAuditadaDeAdministracionDeNegocioTransaccional(base, base, registro)
                    .ejecutar(() -> { }, UUID.randomUUID(), () -> {
                        base.pendiente.add("escrito");
                        return "listo";
                    }, evento, rechazo -> null);

    private static void exigirQueCancela(Lanzador lanzador, RegistroDeAuditoria registro,
            Function<String, EventoDeAuditoria> evento, Class<? extends Throwable> esperado) {
        BaseDePrueba base = new BaseDePrueba();
        assertThatThrownBy(() -> lanzador.correr(base, registro, evento)).isInstanceOf(esperado);
        assertThat(base.confirmado).as("lo escrito no puede quedar confirmado").isEmpty();
    }

    @Test
    void un_error_que_no_es_sql_al_registrar_la_auditoria_cancela_la_operacion_en_las_dos_rutas() {
        for (Lanzador lanzador : new Lanzador[] {NORMAL, DE_ADMINISTRACION}) {
            exigirQueCancela(lanzador, e -> {
                throw new IllegalStateException("fallo del mapeador");
            }, resultado -> EVENTO, IllegalStateException.class);
            exigirQueCancela(lanzador, e -> {
                throw new NullPointerException();
            }, resultado -> EVENTO, NullPointerException.class);
            exigirQueCancela(lanzador, e -> {
                throw new AuditoriaNoRegistrada("PRUEBA", "IllegalStateException", null);
            }, resultado -> EVENTO, AuditoriaNoRegistrada.class);
        }
    }

    @Test
    void un_evento_que_no_se_puede_armar_cancela_la_operacion_en_las_dos_rutas() {
        for (Lanzador lanzador : new Lanzador[] {NORMAL, DE_ADMINISTRACION}) {
            exigirQueCancela(lanzador, evento -> { }, resultado -> {
                throw new IllegalArgumentException("evento mal armado");
            }, IllegalArgumentException.class);
        }
    }

    @Test
    void con_la_auditoria_sana_la_operacion_se_confirma_y_el_rastro_queda_escrito() {
        for (Lanzador lanzador : new Lanzador[] {NORMAL, DE_ADMINISTRACION}) {
            BaseDePrueba base = new BaseDePrueba();
            List<EventoDeAuditoria> rastro = new ArrayList<>();
            RegistroDeAuditoria registro = evento -> {
                base.pendiente.add("rastro");
                rastro.add(evento);
            };
            assertThat(lanzador.correr(base, registro, resultado -> EVENTO)).isEqualTo("listo");
            assertThat(base.confirmado).containsExactly("escrito", "rastro");
            assertThat(rastro).containsExactly(EVENTO);
        }
    }
}
