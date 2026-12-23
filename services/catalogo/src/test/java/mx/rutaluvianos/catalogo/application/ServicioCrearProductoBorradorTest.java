package mx.rutaluvianos.catalogo.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.application.caso.ServicioCrearProductoBorrador;
import mx.rutaluvianos.catalogo.application.caso.ServicioListarProductosDelNegocio;
import mx.rutaluvianos.catalogo.adapter.out.limitedetasa.LimitadorDeTasaEnMemoria;
import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.TopeDeTasa;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeProductoBorrador;
import mx.rutaluvianos.catalogo.application.port.salida.RegistroDeAuditoria;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioNegocios;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioProductos;
import mx.rutaluvianos.catalogo.application.port.salida.Transaccion;
import mx.rutaluvianos.catalogo.application.soporte.AuditoriaNoRegistrada;
import mx.rutaluvianos.catalogo.application.soporte.OperacionAuditadaTransaccional;
import mx.rutaluvianos.catalogo.soporte.RelojFijo;
import mx.rutaluvianos.catalogo.domain.error.NegocioNoEncontrado;
import mx.rutaluvianos.catalogo.domain.error.NombreDeProductoInvalido;
import mx.rutaluvianos.catalogo.domain.error.SinPermiso;
import mx.rutaluvianos.catalogo.domain.estado.OrigenDeAuditoria;
import mx.rutaluvianos.catalogo.domain.estado.ResultadoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.estado.RolDeNegocio;
import mx.rutaluvianos.catalogo.domain.modelo.Producto;
import mx.rutaluvianos.catalogo.domain.valor.Actor;
import mx.rutaluvianos.catalogo.domain.valor.AsignacionDeRol;
import mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria;

/**
 * Los casos de uso con puertos falsos (sin base): el permiso va ANTES de tocar nada, el rechazo deja rastro y, si la
 * auditoría falla, la operación se deshace. El doble de {@code Transaccion} imita lo importante: si el trabajo lanza,
 * lo escrito dentro se descarta.
 */
class ServicioCrearProductoBorradorTest {

    private static final Instant AHORA = Instant.parse("2026-12-22T10:00:00Z");
    private final UUID negocio = UUID.randomUUID();
    private final UUID usuario = UUID.randomUUID();

    private final List<Producto> guardados = new ArrayList<>();
    private final List<EventoDeAuditoria> rastro = new ArrayList<>();
    private final List<UUID> negociosFijados = new ArrayList<>();
    private int transaccionesAbiertas;
    private boolean negocioExiste = true;
    private boolean falloLaAuditoria;

    private final Transaccion transaccion = new Transaccion() {
        @Override
        public <T> T ejecutar(Supplier<T> trabajo) {
            return correr(trabajo);
        }

        @Override
        public <T> T ejecutarEnNegocio(UUID negocioId, Supplier<T> trabajo) {
            negociosFijados.add(negocioId);
            return correr(trabajo);
        }

        private <T> T correr(Supplier<T> trabajo) {
            transaccionesAbiertas++;
            int productos = guardados.size();
            int eventos = rastro.size();
            try {
                return trabajo.get();
            } catch (RuntimeException e) {
                // Imita el rollback: lo escrito dentro de la transaccion se descarta.
                while (guardados.size() > productos) {
                    guardados.removeLast();
                }
                while (rastro.size() > eventos) {
                    rastro.removeLast();
                }
                throw e;
            }
        }
    };

    private final RegistroDeAuditoria auditoria = evento -> {
        if (falloLaAuditoria) {
            throw new AuditoriaNoRegistrada(evento.accion(), "java.sql.SQLException", "XX000");
        }
        rastro.add(evento);
    };
    private final RepositorioNegocios negocios = new RepositorioDeNegociosEnMemoria(() -> negocioExiste);
    private final RepositorioProductos productos = new RepositorioProductos() {
        @Override
        public void guardar(Producto producto) {
            guardados.add(producto);
        }

        @Override
        public List<Producto> listarDelNegocio(UUID negocioId, int maximo) {
            return guardados.stream().filter(p -> p.negocioId().equals(negocioId)).limit(maximo).toList();
        }
    };

    private final RelojFijo relojDelLimite = new RelojFijo(AHORA);
    private ServicioCrearProductoBorrador servicio;

    @BeforeEach
    void armar() {
        servicio = new ServicioCrearProductoBorrador(new OperacionAuditadaTransaccional(transaccion, auditoria),
                negocios, productos, UUID::randomUUID, () -> AHORA,
                new LimitadorDeTasaEnMemoria(relojDelLimite, 1000), new TopeDeTasa(1, java.time.Duration.ofMinutes(10)),
                new TopeDeTasa(20, java.time.Duration.ofHours(1)));
    }

    private ContextoDeLlamada como(RolDeNegocio rol, UUID enNegocio) {
        return new ContextoDeLlamada(new Actor(usuario, List.of(new AsignacionDeRol(rol, enNegocio))),
                OrigenDeAuditoria.WEB, "10.0.0.5", "agente");
    }

    @Test
    void el_dueno_crea_el_borrador_y_queda_auditado_con_el_permiso_usado() {
        Producto p = servicio.ejecutar(como(RolDeNegocio.DUENO, negocio), new SolicitudDeProductoBorrador(negocio, "Refresco", null));
        assertThat(guardados).containsExactly(p);
        assertThat(negociosFijados).containsExactly(negocio);
        assertThat(rastro).hasSize(1);
        EventoDeAuditoria e = rastro.getFirst();
        assertThat(e.resultado()).isEqualTo(ResultadoDeAuditoria.OK);
        assertThat(e.usuarioId()).isEqualTo(usuario);
        assertThat(e.negocioId()).isEqualTo(negocio);
        assertThat(e.entidadId()).isEqualTo(p.id());
        assertThat(e.permisoUsado().ref()).isEqualTo("dueno:%s".formatted(negocio));
        assertThat(e.datosDespues()).containsEntry("estado", "BORRADOR");
    }

    @Test
    void sin_permiso_no_se_abre_la_transaccion_del_negocio_ni_se_toca_nada_y_el_rechazo_deja_rastro() {
        UUID ajeno = UUID.randomUUID();
        assertThatThrownBy(() -> servicio.ejecutar(como(RolDeNegocio.DUENO, negocio), new SolicitudDeProductoBorrador(ajeno, "Colado", null)))
                .isInstanceOf(SinPermiso.class);
        assertThat(negociosFijados).as("nunca se fijo el negocio ajeno").isEmpty();
        assertThat(guardados).isEmpty();
        assertThat(rastro).hasSize(1);
        assertThat(rastro.getFirst().resultado()).isEqualTo(ResultadoDeAuditoria.NEGADO);
        assertThat(rastro.getFirst().negocioId()).isEqualTo(ajeno);
        assertThat(rastro.getFirst().usuarioId()).isEqualTo(usuario);
        assertThat(rastro.getFirst().entidadId()).isNull();
    }

    @Test
    void el_empleado_no_puede_crear() {
        assertThatThrownBy(() -> servicio.ejecutar(como(RolDeNegocio.EMPLEADO, negocio), new SolicitudDeProductoBorrador(negocio, "x", null)))
                .isInstanceOf(SinPermiso.class);
        assertThat(guardados).isEmpty();
    }

    @Test
    void con_rol_pero_sin_negocio_es_404_y_tambien_deja_rastro() {
        negocioExiste = false;
        assertThatThrownBy(() -> servicio.ejecutar(como(RolDeNegocio.DUENO, negocio), new SolicitudDeProductoBorrador(negocio, "x", null)))
                .isInstanceOf(NegocioNoEncontrado.class);
        assertThat(guardados).isEmpty();
        assertThat(rastro).hasSize(1);
        assertThat(rastro.getFirst().resultado()).isEqualTo(ResultadoDeAuditoria.NEGADO);
    }

    @Test
    void un_nombre_malo_no_guarda_nada() {
        assertThatThrownBy(() -> servicio.ejecutar(como(RolDeNegocio.DUENO, negocio), new SolicitudDeProductoBorrador(negocio, " ", null)))
                .isInstanceOf(NombreDeProductoInvalido.class);
        assertThat(guardados).isEmpty();
    }

    @Test
    void si_la_auditoria_falla_la_operacion_se_cancela_y_no_queda_el_producto() {
        falloLaAuditoria = true;
        assertThatThrownBy(() -> servicio.ejecutar(como(RolDeNegocio.DUENO, negocio), new SolicitudDeProductoBorrador(negocio, "Fantasma", null)))
                .isInstanceOf(AuditoriaNoRegistrada.class);
        assertThat(guardados).isEmpty();
        assertThat(rastro).isEmpty();
    }

    @Test
    void si_falla_la_auditoria_de_un_rechazo_el_rechazo_original_es_lo_que_sale() {
        falloLaAuditoria = true;
        assertThatThrownBy(() -> servicio.ejecutar(como(RolDeNegocio.EMPLEADO, negocio), new SolicitudDeProductoBorrador(negocio, "x", null)))
                .isInstanceOf(SinPermiso.class)
                .satisfies(e -> assertThat(e.getSuppressed()).hasSize(1).allMatch(AuditoriaNoRegistrada.class::isInstance));
    }

    @Test
    void listar_exige_rol_de_lectura_en_ese_negocio_y_fija_el_negocio_activo() {
        servicio.ejecutar(como(RolDeNegocio.DUENO, negocio), new SolicitudDeProductoBorrador(negocio, "Uno", null));
        ServicioListarProductosDelNegocio listar = new ServicioListarProductosDelNegocio(transaccion, productos, 5);
        negociosFijados.clear();
        assertThat(listar.ejecutar(como(RolDeNegocio.EMPLEADO, negocio), negocio)).hasSize(1);
        assertThat(negociosFijados).containsExactly(negocio);
        negociosFijados.clear();
        assertThatThrownBy(() -> listar.ejecutar(como(RolDeNegocio.DUENO, UUID.randomUUID()), negocio)).isInstanceOf(SinPermiso.class);
        assertThat(negociosFijados).isEmpty();
        assertThatThrownBy(() -> new ServicioListarProductosDelNegocio(transaccion, productos, 0)).isInstanceOf(IllegalArgumentException.class);
    }

    // ------------------------------------------------ H-01: la auditoria de rechazos tiene tope ----------------------

    private void negarAjeno(UUID quien, UUID negocioAjeno) {
        ContextoDeLlamada contexto = new ContextoDeLlamada(
                new Actor(quien, List.of(new AsignacionDeRol(RolDeNegocio.DUENO, UUID.randomUUID()))),
                OrigenDeAuditoria.WEB, "10.0.0.5", "agente");
        assertThatThrownBy(() -> servicio.ejecutar(contexto, new SolicitudDeProductoBorrador(negocioAjeno, "x", null)))
                .isInstanceOf(SinPermiso.class);
    }

    @Test
    void el_mismo_rechazo_repetido_se_audita_una_sola_vez_por_ventana_y_el_resto_solo_se_cuenta() {
        UUID ajeno = UUID.randomUUID();
        for (int i = 0; i < 500; i++) {
            negarAjeno(usuario, ajeno);
        }
        assertThat(rastro).as("500 rechazos iguales, una fila").hasSize(1);
        assertThat(servicio.rechazosSinAnotar()).isEqualTo(499);
        assertThat(guardados).isEmpty();
    }

    @Test
    void pasada_la_ventana_el_mismo_rechazo_vuelve_a_auditarse_una_vez() {
        UUID ajeno = UUID.randomUUID();
        negarAjeno(usuario, ajeno);
        relojDelLimite.avanzar(java.time.Duration.ofMinutes(9));
        negarAjeno(usuario, ajeno);
        assertThat(rastro).hasSize(1);
        relojDelLimite.avanzar(java.time.Duration.ofMinutes(2));
        negarAjeno(usuario, ajeno);
        negarAjeno(usuario, ajeno);
        assertThat(rastro).hasSize(2);
    }

    @Test
    void un_usuario_que_prueba_negocios_distintos_tiene_un_maximo_de_rechazos_anotados() {
        for (int i = 0; i < 200; i++) {
            negarAjeno(usuario, UUID.randomUUID());
        }
        assertThat(rastro).as("tope de 20 rechazos anotados por usuario y ventana").hasSize(20);
        assertThat(servicio.rechazosSinAnotar()).isEqualTo(180);
    }

    @Test
    void el_tope_de_un_usuario_no_le_quita_la_auditoria_a_otro() {
        for (int i = 0; i < 100; i++) {
            negarAjeno(usuario, UUID.randomUUID());
        }
        UUID otroUsuario = UUID.randomUUID();
        negarAjeno(otroUsuario, UUID.randomUUID());
        assertThat(rastro).hasSize(21);
        assertThat(rastro.getLast().usuarioId()).isEqualTo(otroUsuario);
    }

    @Test
    void los_exitos_siempre_se_auditan_aunque_el_usuario_este_en_su_tope_de_rechazos() {
        for (int i = 0; i < 100; i++) {
            negarAjeno(usuario, UUID.randomUUID());
        }
        int antes = rastro.size();
        servicio.ejecutar(como(RolDeNegocio.DUENO, negocio), new SolicitudDeProductoBorrador(negocio, "Bueno", null));
        assertThat(rastro).hasSize(antes + 1);
        assertThat(rastro.getLast().resultado()).isEqualTo(ResultadoDeAuditoria.OK);
    }
}
