package mx.rutaluvianos.catalogo.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.application.caso.ServicioBuscarProductos;
import mx.rutaluvianos.catalogo.application.dto.PaginaDeProductos;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeBusqueda;
import mx.rutaluvianos.catalogo.application.port.salida.BusquedaPublicaDeProductos;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionPublica;
import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;
import mx.rutaluvianos.catalogo.domain.valor.ConsultaDeBusqueda;
import mx.rutaluvianos.catalogo.domain.valor.LimitesDeBusqueda;

/** El caso de uso: revisa antes de abrir la transacción pública, comprueba los atributos y hace una sola lectura. */
class ServicioBuscarProductosTest {

    private static final LimitesDeBusqueda LIMITES = new LimitesDeBusqueda(80, 8, 5, 20, 50, 10_000);

    private static final class Transaccion implements TransaccionPublica {
        int aperturas;

        @Override
        public <T> T ejecutarComoPublico(Supplier<T> trabajo) {
            aperturas++;
            return trabajo.get();
        }
    }

    private static class Busqueda implements BusquedaPublicaDeProductos {
        final Set<UUID> filtrables;
        final List<ConsultaDeBusqueda> consultas = new ArrayList<>();
        int consultasDeAtributos;

        Busqueda(Set<UUID> filtrables) {
            this.filtrables = filtrables;
        }

        @Override
        public Set<UUID> atributosFiltrables(Collection<UUID> ids) {
            consultasDeAtributos++;
            return ids.stream().filter(filtrables::contains).collect(Collectors.toSet());
        }

        @Override
        public PaginaDeProductos buscar(ConsultaDeBusqueda consulta) {
            consultas.add(consulta);
            return new PaginaDeProductos(0, consulta.pagina(), consulta.tamano(), List.of());
        }
    }

    private static SolicitudDeBusqueda solicitud(String texto, List<String> atributos) {
        return new SolicitudDeBusqueda(texto, null, atributos, null, null, null, null, null, null);
    }

    @Test
    void una_solicitud_mala_no_abre_transaccion_ni_toca_la_base() {
        Transaccion tx = new Transaccion();
        Busqueda b = new Busqueda(Set.of());
        ServicioBuscarProductos servicio = new ServicioBuscarProductos(tx, b, LIMITES, 4, java.time.Duration.ofMillis(200));
        assertThatThrownBy(() -> servicio.ejecutar(solicitud("a".repeat(81), List.of()))).isInstanceOf(SolicitudDeCatalogoInvalida.class);
        assertThat(tx.aperturas).isZero();
        assertThat(b.consultas).isEmpty();
        assertThat(b.consultasDeAtributos).isZero();
    }

    @Test
    void sin_atributos_hace_una_lectura_en_la_transaccion_publica_y_no_pregunta_por_atributos() {
        Transaccion tx = new Transaccion();
        Busqueda b = new Busqueda(Set.of());
        new ServicioBuscarProductos(tx, b, LIMITES, 4, java.time.Duration.ofMillis(200)).ejecutar(solicitud("pan", List.of()));
        assertThat(tx.aperturas).isEqualTo(1);
        assertThat(b.consultas).hasSize(1);
        assertThat(b.consultasDeAtributos).isZero();
    }

    @Test
    void un_atributo_no_filtrable_o_inexistente_da_400_de_texto_fijo_y_no_busca() {
        UUID bueno = UUID.randomUUID();
        UUID malo = UUID.randomUUID();
        Transaccion tx = new Transaccion();
        Busqueda b = new Busqueda(Set.of(bueno));
        ServicioBuscarProductos servicio = new ServicioBuscarProductos(tx, b, LIMITES, 4, java.time.Duration.ofMillis(200));
        assertThatThrownBy(() -> servicio.ejecutar(solicitud(null, List.of("%s:x".formatted(bueno), "%s:y".formatted(malo)))))
                .isInstanceOf(SolicitudDeCatalogoInvalida.class)
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain(malo.toString()).doesNotContain(bueno.toString()));
        assertThat(b.consultas).isEmpty();
        servicio.ejecutar(solicitud(null, List.of("%s:x".formatted(bueno))));
        assertThat(b.consultas).hasSize(1);
    }

    @Test
    void sin_turno_a_tiempo_responde_saturada_sin_abrir_transaccion_y_al_terminar_devuelve_el_turno() throws Exception {
        java.util.concurrent.CountDownLatch dentro = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch soltar = new java.util.concurrent.CountDownLatch(1);
        Transaccion tx = new Transaccion();
        Busqueda lenta = new Busqueda(Set.of()) {
            @Override
            public PaginaDeProductos buscar(ConsultaDeBusqueda consulta) {
                dentro.countDown();
                try {
                    soltar.await(3, java.util.concurrent.TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return super.buscar(consulta);
            }
        };
        ServicioBuscarProductos servicio = new ServicioBuscarProductos(tx, lenta, LIMITES, 1, java.time.Duration.ofMillis(50));
        java.util.concurrent.ExecutorService hilo = java.util.concurrent.Executors.newSingleThreadExecutor();
        try {
            var primera = hilo.submit(() -> servicio.ejecutar(solicitud("pan", List.of())));
            assertThat(dentro.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            int aperturasConUnaEnCurso = tx.aperturas;
            assertThatThrownBy(() -> servicio.ejecutar(solicitud("pan", List.of())))
                    .isInstanceOf(mx.rutaluvianos.catalogo.application.soporte.BusquedaSaturada.class);
            assertThat(tx.aperturas).as("la que no tuvo turno no abrió transacción").isEqualTo(aperturasConUnaEnCurso);
            soltar.countDown();
            primera.get(5, java.util.concurrent.TimeUnit.SECONDS);
            assertThat(servicio.ejecutar(solicitud("pan", List.of())).total()).as("el turno volvió").isZero();
        } finally {
            soltar.countDown();
            hilo.shutdownNow();
        }
    }

    @Test
    void si_la_busqueda_falla_el_turno_tambien_se_devuelve() {
        Transaccion tx = new Transaccion();
        Busqueda rota = new Busqueda(Set.of()) {
            @Override
            public PaginaDeProductos buscar(ConsultaDeBusqueda consulta) {
                throw new mx.rutaluvianos.catalogo.application.soporte.BusquedaNoDisponible("57014");
            }
        };
        ServicioBuscarProductos servicio = new ServicioBuscarProductos(tx, rota, LIMITES, 1, java.time.Duration.ofMillis(20));
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> servicio.ejecutar(solicitud("pan", List.of())))
                    .isInstanceOf(mx.rutaluvianos.catalogo.application.soporte.BusquedaNoDisponible.class);
        }
    }
}
