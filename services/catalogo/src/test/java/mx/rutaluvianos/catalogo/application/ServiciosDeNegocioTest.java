package mx.rutaluvianos.catalogo.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.adapter.out.limitedetasa.LimitadorDeTasaEnMemoria;
import mx.rutaluvianos.catalogo.application.caso.ServicioAdministrarNegocios;
import mx.rutaluvianos.catalogo.application.caso.ServicioConsultarFichaDeNegocio;
import mx.rutaluvianos.catalogo.application.caso.ServicioConsultarNegociosDelDueno;
import mx.rutaluvianos.catalogo.application.caso.ServicioCrearNegocio;
import mx.rutaluvianos.catalogo.application.caso.ServicioEditarNegocio;
import mx.rutaluvianos.catalogo.application.caso.ServicioSolicitarRevisionDeNegocio;
import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.DatosDeNegocio;
import mx.rutaluvianos.catalogo.application.dto.TopeDeTasa;
import mx.rutaluvianos.catalogo.application.dto.TramoSolicitado;
import mx.rutaluvianos.catalogo.application.port.salida.RegistroDeAuditoria;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioCategorias;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioCategoriasAutorizadas;
import mx.rutaluvianos.catalogo.application.port.salida.Transaccion;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDeAdministracion;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDeAdministracionDeNegocio;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDelDueno;
import mx.rutaluvianos.catalogo.application.soporte.AuditoriaNoRegistrada;
import mx.rutaluvianos.catalogo.application.soporte.FiltroDeRechazosAuditadosConTope;
import mx.rutaluvianos.catalogo.application.soporte.OperacionAuditadaDeAdministracionDeNegocioTransaccional;
import mx.rutaluvianos.catalogo.application.soporte.OperacionAuditadaTransaccional;
import mx.rutaluvianos.catalogo.domain.error.CategoriaNoAutorizable;
import mx.rutaluvianos.catalogo.domain.error.CategoriaNoEncontrada;
import mx.rutaluvianos.catalogo.domain.error.CategoriaNoPermitida;
import mx.rutaluvianos.catalogo.domain.error.CategoriaYaAutorizada;
import mx.rutaluvianos.catalogo.domain.error.CuentaNoVerificada;
import mx.rutaluvianos.catalogo.domain.error.DatosDeNegocioIncompletos;
import mx.rutaluvianos.catalogo.domain.error.DecisionSobreNegocioPropio;
import mx.rutaluvianos.catalogo.domain.error.NegocioNoEditable;
import mx.rutaluvianos.catalogo.domain.error.NegocioNoEncontrado;
import mx.rutaluvianos.catalogo.domain.error.NombreDeCatalogoInvalido;
import mx.rutaluvianos.catalogo.domain.error.SegundoPasoRequerido;
import mx.rutaluvianos.catalogo.domain.error.SinPermiso;
import mx.rutaluvianos.catalogo.domain.error.SinPermisoDeAdministracion;
import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;
import mx.rutaluvianos.catalogo.domain.error.TransicionDeNegocioInvalida;
import mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeApertura;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeNegocio;
import mx.rutaluvianos.catalogo.domain.estado.OrigenDeAuditoria;
import mx.rutaluvianos.catalogo.domain.estado.ResultadoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.modelo.Categoria;
import mx.rutaluvianos.catalogo.domain.modelo.Negocio;
import mx.rutaluvianos.catalogo.domain.valor.Actor;
import mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.valor.NombreDeCatalogo;
import mx.rutaluvianos.catalogo.soporte.RelojFijo;

/**
 * Los casos de uso del negocio con puertos falsos (sin base), escritos desde docs/87 (N1 a N25): quién puede qué, cada
 * paso del ciclo, la auditoría con antes y después, la auditoría que cancela y el tope de rechazos. El doble de la
 * transacción imita lo importante: si el trabajo lanza, lo escrito dentro se descarta.
 */
class ServiciosDeNegocioTest {

    private static final Instant AHORA = Instant.parse("2026-12-22T10:00:00Z");
    private static final String TELEFONO = "2321234567";

    private final RelojFijo reloj = new RelojFijo(AHORA);
    private final RepositorioDeNegociosEnMemoria negocios = new RepositorioDeNegociosEnMemoria();
    private final Map<UUID, Categoria> categorias = new LinkedHashMap<>();
    private final Set<String> autorizadasGuardadas = new HashSet<>();
    private final List<EventoDeAuditoria> rastro = new ArrayList<>();
    private final List<String> contextosFijados = new ArrayList<>();
    private boolean falloLaAuditoria;

    private Categoria abierta;
    private Categoria cerrada;
    private Categoria prohibida;

    private final UUID duena = UUID.randomUUID();
    private final UUID otra = UUID.randomUUID();
    private final UUID adminId = UUID.randomUUID();

    /** Un doble que implementa todas las formas de transacción y deshace lo escrito si el trabajo falla. */
    private final class Mundo
            implements Transaccion, TransaccionDeAdministracion, TransaccionDeAdministracionDeNegocio, TransaccionDelDueno {

        @Override
        public <T> T ejecutar(Supplier<T> trabajo) {
            return correr("libre", trabajo);
        }

        @Override
        public <T> T ejecutarEnNegocio(UUID negocioId, Supplier<T> trabajo) {
            return correr("negocio:%s".formatted(negocioId), trabajo);
        }

        @Override
        public <T> T ejecutarComoAdmin(Supplier<T> trabajo) {
            return correr("admin", trabajo);
        }

        @Override
        public <T> T ejecutarComoAdminEnNegocio(UUID negocioId, Supplier<T> trabajo) {
            return correr("admin+negocio:%s".formatted(negocioId), trabajo);
        }

        @Override
        public <T> T ejecutarComoDueno(UUID usuarioId, Supplier<T> trabajo) {
            return correr("dueno:%s".formatted(usuarioId), trabajo);
        }

        private <T> T correr(String contexto, Supplier<T> trabajo) {
            contextosFijados.add(contexto);
            Map<UUID, Negocio> negociosAntes = new LinkedHashMap<>(negocios.guardados);
            Set<String> autorizadasAntes = new HashSet<>(autorizadasGuardadas);
            int eventos = rastro.size();
            try {
                return trabajo.get();
            } catch (RuntimeException e) {
                negocios.guardados.clear();
                negocios.guardados.putAll(negociosAntes);
                autorizadasGuardadas.clear();
                autorizadasGuardadas.addAll(autorizadasAntes);
                while (rastro.size() > eventos) {
                    rastro.removeLast();
                }
                throw e;
            }
        }
    }

    private final Mundo mundo = new Mundo();

    private final RegistroDeAuditoria auditoria = evento -> {
        if (falloLaAuditoria) {
            throw new AuditoriaNoRegistrada(evento.accion(), "java.sql.SQLException", "XX000");
        }
        rastro.add(evento);
    };

    private final RepositorioCategorias repositorioDeCategorias = new RepositorioCategorias() {
        @Override
        public Optional<Categoria> buscar(UUID id) {
            return Optional.ofNullable(categorias.get(id));
        }

        @Override
        public List<Categoria> listarTodas() {
            return List.copyOf(categorias.values());
        }

        @Override
        public List<Categoria> listarHijas(UUID padreId) {
            return List.of();
        }

        @Override
        public boolean existeNombre(UUID padreId, String nombreNormalizado, UUID exceptoId) {
            return false;
        }

        @Override
        public void guardar(Categoria categoria) {
            categorias.put(categoria.id(), categoria);
        }

        @Override
        public Categoria actualizar(Categoria categoria) {
            categorias.put(categoria.id(), categoria);
            return categoria;
        }
    };

    private final RepositorioCategoriasAutorizadas autorizadas = new RepositorioCategoriasAutorizadas() {
        @Override
        public Set<UUID> idsDe(UUID negocioId) {
            Set<UUID> ids = new HashSet<>();
            autorizadasGuardadas.stream().filter(k -> k.startsWith(negocioId + "|"))
                    .forEach(k -> ids.add(UUID.fromString(k.substring(k.indexOf('|') + 1))));
            return ids;
        }

        @Override
        public boolean existe(UUID negocioId, UUID categoriaId) {
            return autorizadasGuardadas.contains("%s|%s".formatted(negocioId, categoriaId));
        }

        @Override
        public void guardar(mx.rutaluvianos.catalogo.domain.modelo.CategoriaAutorizada autorizada) {
            autorizadasGuardadas.add("%s|%s".formatted(autorizada.negocioId(), autorizada.categoriaId()));
        }
    };

    private FiltroDeRechazosAuditadosConTope rechazos;
    private ServicioCrearNegocio crear;
    private ServicioEditarNegocio editar;
    private ServicioSolicitarRevisionDeNegocio solicitar;
    private ServicioConsultarNegociosDelDueno consultar;
    private ServicioAdministrarNegocios administrar;
    private ServicioConsultarFichaDeNegocio ficha;

    @BeforeEach
    void armar() {
        abierta = categoria(EstadoDeApertura.ABIERTA);
        cerrada = categoria(EstadoDeApertura.CERRADA);
        prohibida = categoria(EstadoDeApertura.PROHIBIDA);
        rechazos = new FiltroDeRechazosAuditadosConTope(new LimitadorDeTasaEnMemoria(reloj, 1000),
                new TopeDeTasa(1, Duration.ofMinutes(10)), new TopeDeTasa(20, Duration.ofHours(1)));
        var operacion = new OperacionAuditadaTransaccional(mundo, auditoria);
        var operacionAdmin = new OperacionAuditadaDeAdministracionDeNegocioTransaccional(mundo, mundo, auditoria);
        crear = new ServicioCrearNegocio(operacion, negocios, repositorioDeCategorias, UUID::randomUUID, reloj, rechazos);
        editar = new ServicioEditarNegocio(operacion, negocios, repositorioDeCategorias, autorizadas, UUID::randomUUID,
                reloj, rechazos);
        solicitar = new ServicioSolicitarRevisionDeNegocio(operacion, negocios, repositorioDeCategorias, autorizadas,
                reloj, rechazos);
        consultar = new ServicioConsultarNegociosDelDueno(mundo, mundo, negocios, 50);
        administrar = new ServicioAdministrarNegocios(operacionAdmin, mundo, negocios, repositorioDeCategorias, autorizadas,
                UUID::randomUUID, reloj, rechazos, 50);
        ficha = new ServicioConsultarFichaDeNegocio(mundo, negocios, repositorioDeCategorias);
    }

    private Categoria categoria(EstadoDeApertura estado) {
        Categoria c = new Categoria(UUID.randomUUID(), null, NombreDeCatalogo.de("Cat " + UUID.randomUUID()), estado, 0L,
                AHORA, AHORA);
        categorias.put(c.id(), c);
        return c;
    }

    // ---------------------------------------------------------------- ayudas

    private ContextoDeLlamada persona(UUID usuario, boolean cuentaActiva) {
        return new ContextoDeLlamada(new Actor(usuario, List.of(), false, false, cuentaActiva), OrigenDeAuditoria.WEB,
                "203.0.113.5", "pruebas");
    }

    private ContextoDeLlamada persona(UUID usuario) {
        return persona(usuario, true);
    }

    private ContextoDeLlamada admin(UUID usuario) {
        return new ContextoDeLlamada(new Actor(usuario, List.of(), true, true, true), OrigenDeAuditoria.WEB, "203.0.113.9",
                "pruebas");
    }

    private ContextoDeLlamada admin() {
        return admin(adminId);
    }

    private DatosDeNegocio completos(UUID categoriaId) {
        return new DatosDeNegocio("Abarrotes Doña Mary", "Todo para la casa", TELEFONO, categoriaId, null,
                "Calle Juárez 12, Centro", new BigDecimal("19.4326"), new BigDecimal("-99.1332"), null,
                List.of(new TramoSolicitado("LUNES", "08:00", "20:00")));
    }

    private DatosDeNegocio soloNombre(String nombre) {
        return new DatosDeNegocio(nombre, null, null, null, null, null, null, null, null, null);
    }

    private Negocio borradorCompleto() {
        return crear.ejecutar(persona(duena), completos(abierta.id()));
    }

    private Negocio enRevision() {
        Negocio n = borradorCompleto();
        return solicitar.ejecutar(persona(duena), n.id());
    }

    private Negocio activo() {
        Negocio n = enRevision();
        return administrar.aprobar(admin(), n.id(), null);
    }

    private List<EventoDeAuditoria> eventos(String accion, ResultadoDeAuditoria resultado) {
        return rastro.stream().filter(e -> e.accion().equals(accion) && e.resultado() == resultado).toList();
    }

    // ---------------------------------------------------------------- N1 a N4: crear

    @Test
    void n1_crear_deja_un_borrador_de_quien_llama_y_una_fila_de_auditoria_con_el_despues() {
        Negocio n = crear.ejecutar(persona(duena), completos(abierta.id()));
        assertThat(n.estado()).isEqualTo(EstadoDeNegocio.BORRADOR);
        assertThat(n.usuarioDuenoId()).isEqualTo(duena);
        assertThat(negocios.guardados).containsKey(n.id());
        assertThat(rastro).hasSize(1);
        EventoDeAuditoria e = rastro.getFirst();
        assertThat(e.accion()).isEqualTo("CREAR_NEGOCIO");
        assertThat(e.resultado()).isEqualTo(ResultadoDeAuditoria.OK);
        assertThat(e.usuarioId()).isEqualTo(duena);
        assertThat(e.negocioId()).isEqualTo(n.id());
        assertThat(e.datosAntes()).isNull();
        assertThat(e.datosDespues()).containsEntry("estado", "BORRADOR");
    }

    @Test
    void n1_la_transaccion_se_abre_con_el_negocio_nuevo_como_negocio_activo() {
        Negocio n = crear.ejecutar(persona(duena), soloNombre("Mi tienda"));
        assertThat(contextosFijados).containsExactly("negocio:%s".formatted(n.id()));
    }

    @Test
    void n2_una_cuenta_sin_verificar_no_crea_nada_y_el_rechazo_deja_rastro() {
        assertThatThrownBy(() -> crear.ejecutar(persona(duena, false), soloNombre("Mi tienda")))
                .isInstanceOf(CuentaNoVerificada.class);
        assertThat(negocios.guardados).isEmpty();
        assertThat(eventos("CREAR_NEGOCIO", ResultadoDeAuditoria.NEGADO)).hasSize(1);
        assertThat(eventos("CREAR_NEGOCIO", ResultadoDeAuditoria.OK)).isEmpty();
    }

    @Test
    void n3_dos_negocios_con_el_mismo_nombre_se_permiten() {
        Negocio a = crear.ejecutar(persona(duena), soloNombre("Misma tienda"));
        Negocio b = crear.ejecutar(persona(otra), soloNombre("Misma tienda"));
        assertThat(a.id()).isNotEqualTo(b.id());
        assertThat(negocios.guardados).hasSize(2);
    }

    @Test
    void n4_un_nombre_vacio_se_rechaza_y_no_guarda() {
        assertThatThrownBy(() -> crear.ejecutar(persona(duena), soloNombre("   ")))
                .isInstanceOf(NombreDeCatalogoInvalido.class);
        assertThat(negocios.guardados).isEmpty();
    }

    @Test
    void n4_sin_nombre_no_se_crea() {
        assertThatThrownBy(() -> crear.ejecutar(persona(duena), soloNombre(null))).isInstanceOf(NombreDeCatalogoInvalido.class);
        assertThat(negocios.guardados).isEmpty();
    }

    @Test
    void n8_crear_con_una_categoria_cerrada_prohibida_o_inexistente_da_403_y_no_guarda() {
        for (UUID categoria : List.of(cerrada.id(), prohibida.id(), UUID.randomUUID())) {
            assertThatThrownBy(() -> crear.ejecutar(persona(duena), completos(categoria)))
                    .isInstanceOf(CategoriaNoPermitida.class);
        }
        assertThat(negocios.guardados).isEmpty();
    }

    @Test
    void n9_un_pin_fuera_de_mexico_se_rechaza() {
        DatosDeNegocio afuera = new DatosDeNegocio("X", null, null, null, null, "Calle 1", new BigDecimal("40.7"),
                new BigDecimal("-74.0"), null, null);
        assertThatThrownBy(() -> crear.ejecutar(persona(duena), afuera)).isInstanceOf(SolicitudDeCatalogoInvalida.class);
        assertThat(negocios.guardados).isEmpty();
    }

    // ---------------------------------------------------------------- N5, N6, N18: editar

    @Test
    void n5_el_dueno_edita_y_queda_auditado_con_antes_y_despues() {
        Negocio n = borradorCompleto();
        rastro.clear();
        Negocio editado = editar.ejecutar(persona(duena), n.id(),
                new DatosDeNegocio("Nuevo nombre", null, "2329876543", null, null, null, null, null, null,
                        List.of(new TramoSolicitado("MARTES", "09:00", "18:00"))), null);
        assertThat(editado.nombre().texto()).isEqualTo("Nuevo nombre");
        assertThat(editado.version()).isEqualTo(n.version() + 1);
        EventoDeAuditoria e = rastro.getFirst();
        assertThat(e.accion()).isEqualTo("EDITAR_NEGOCIO");
        assertThat(e.datosAntes()).containsEntry("nombre", "Abarrotes Doña Mary");
        assertThat(e.datosDespues()).containsEntry("nombre", "Nuevo nombre");
        assertThat(e.datosAntes().toString()).doesNotContain(TELEFONO);
        assertThat(e.datosDespues().toString()).doesNotContain("2329876543");
    }

    @Test
    void n6_otra_persona_recibe_el_mismo_403_exista_o_no_el_negocio() {
        Negocio n = borradorCompleto();
        Throwable existente = catchThrowable(() -> editar.ejecutar(persona(otra), n.id(), soloNombre("Robado"), null));
        Throwable inexistente = catchThrowable(() -> editar.ejecutar(persona(otra), UUID.randomUUID(), soloNombre("X"), null));
        assertThat(existente).isInstanceOf(SinPermiso.class);
        assertThat(inexistente).isInstanceOf(SinPermiso.class);
        assertThat(existente.getMessage()).isEqualTo(inexistente.getMessage());
        assertThat(negocios.guardados.get(n.id()).nombre().texto()).isEqualTo("Abarrotes Doña Mary");
        Throwable solicitudAjena = catchThrowable(() -> consultar.solicitud(persona(otra), n.id()));
        Throwable solicitudInexistente = catchThrowable(() -> consultar.solicitud(persona(otra), UUID.randomUUID()));
        assertThat(solicitudAjena).isInstanceOf(SinPermiso.class);
        assertThat(solicitudInexistente).isInstanceOf(SinPermiso.class);
        assertThat(solicitudAjena.getMessage()).isEqualTo(solicitudInexistente.getMessage());
    }

    private static Throwable catchThrowable(Runnable accion) {
        try {
            accion.run();
        } catch (Throwable t) {
            return t;
        }
        return null;
    }

    @Test
    void n6_quien_no_es_el_dueno_no_valida_el_cuerpo_ni_averigua_el_estado() {
        Negocio n = enRevision();
        Throwable ajena = catchThrowable(() -> editar.ejecutar(persona(otra), n.id(), soloNombre("   "), null));
        assertThat(ajena).isInstanceOf(SinPermiso.class);
    }

    @Test
    void n10_en_revision_el_dueno_no_edita() {
        Negocio n = enRevision();
        assertThatThrownBy(() -> editar.ejecutar(persona(duena), n.id(), soloNombre("Otro"), null))
                .isInstanceOf(NegocioNoEditable.class);
    }

    @Test
    void una_version_vieja_es_409() {
        Negocio n = borradorCompleto();
        editar.ejecutar(persona(duena), n.id(), soloNombre("Primero"), null);
        assertThatThrownBy(() -> editar.ejecutar(persona(duena), n.id(), soloNombre("Segundo"), n.version()))
                .isInstanceOf(VersionDesactualizada.class);
    }

    @Test
    void n18_un_activo_que_cambia_el_domicilio_vuelve_a_revision_y_se_audita_aparte() {
        Negocio n = activo();
        rastro.clear();
        Negocio editado = editar.ejecutar(persona(duena), n.id(), new DatosDeNegocio(null, null, null, null, null,
                "Otra calle 9", new BigDecimal("19.5"), new BigDecimal("-99.2"), null, null), null);
        assertThat(editado.estado()).isEqualTo(EstadoDeNegocio.EN_REVISION);
        assertThat(rastro.getFirst().accion()).isEqualTo("DEVOLVER_NEGOCIO_A_REVISION");
        assertThat(rastro.getFirst().datosAntes()).containsEntry("estado", "ACTIVO");
        assertThat(rastro.getFirst().datosDespues()).containsEntry("estado", "EN_REVISION");
    }

    @Test
    void n18_un_activo_que_cambia_de_categoria_a_una_cerrada_sin_autorizacion_es_403_y_no_cambia() {
        Negocio n = activo();
        assertThatThrownBy(() -> editar.ejecutar(persona(duena), n.id(),
                new DatosDeNegocio(null, null, null, cerrada.id(), null, null, null, null, null, null), null))
                .isInstanceOf(CategoriaNoPermitida.class);
        assertThat(negocios.guardados.get(n.id()).estado()).isEqualTo(EstadoDeNegocio.ACTIVO);
    }

    @Test
    void n18_un_cambio_de_telefono_u_horario_de_un_activo_no_lo_devuelve_a_revision() {
        Negocio n = activo();
        Negocio editado = editar.ejecutar(persona(duena), n.id(), new DatosDeNegocio(null, null, "2325550000", null, null,
                null, null, null, null, List.of(new TramoSolicitado("DOMINGO", "10:00", "14:00"))), null);
        assertThat(editado.estado()).isEqualTo(EstadoDeNegocio.ACTIVO);
    }

    @Test
    void n20_con_la_autorizacion_del_admin_el_dueno_puede_elegir_la_cerrada() {
        Negocio n = borradorCompleto();
        administrar.autorizarCategoria(admin(), n.id(), cerrada.id(), "Licencia sanitaria 123");
        Negocio editado = editar.ejecutar(persona(duena), n.id(),
                new DatosDeNegocio(null, null, null, cerrada.id(), null, null, null, null, null, null), null);
        assertThat(editado.categoriaPrincipalId()).isEqualTo(cerrada.id());
    }

    // ---------------------------------------------------------------- N7, N10: solicitud

    @Test
    void n7_la_solicitud_incompleta_dice_que_falta_y_no_cambia_nada() {
        Negocio n = crear.ejecutar(persona(duena), soloNombre("Solo nombre"));
        assertThatThrownBy(() -> solicitar.ejecutar(persona(duena), n.id())).isInstanceOf(DatosDeNegocioIncompletos.class)
                .satisfies(e -> assertThat(((DatosDeNegocioIncompletos) e).faltan())
                        .containsExactly("categoría", "domicilio con pin", "teléfono", "horario"));
        assertThat(negocios.guardados.get(n.id()).estado()).isEqualTo(EstadoDeNegocio.BORRADOR);
    }

    @Test
    void n10_la_solicitud_completa_pasa_a_revision_y_queda_auditada() {
        Negocio n = borradorCompleto();
        rastro.clear();
        Negocio r = solicitar.ejecutar(persona(duena), n.id());
        assertThat(r.estado()).isEqualTo(EstadoDeNegocio.EN_REVISION);
        assertThat(rastro).hasSize(1);
        assertThat(rastro.getFirst().datosAntes()).containsEntry("estado", "BORRADOR");
        assertThat(rastro.getFirst().datosDespues()).containsEntry("estado", "EN_REVISION");
    }

    @Test
    void n6_otra_persona_no_pide_la_solicitud_ajena() {
        Negocio n = borradorCompleto();
        assertThatThrownBy(() -> solicitar.ejecutar(persona(otra), n.id())).isInstanceOf(SinPermiso.class);
        assertThat(negocios.guardados.get(n.id()).estado()).isEqualTo(EstadoDeNegocio.BORRADOR);
    }

    @Test
    void n17_pedir_la_solicitud_dos_veces_es_409() {
        Negocio n = enRevision();
        assertThatThrownBy(() -> solicitar.ejecutar(persona(duena), n.id())).isInstanceOf(TransicionDeNegocioInvalida.class);
    }

    @Test
    void la_categoria_que_se_cerro_despues_de_elegirla_bloquea_la_solicitud() {
        Negocio n = borradorCompleto();
        categorias.put(abierta.id(), new Categoria(abierta.id(), null, abierta.nombre(), EstadoDeApertura.CERRADA, 1L,
                AHORA, AHORA));
        assertThatThrownBy(() -> solicitar.ejecutar(persona(duena), n.id())).isInstanceOf(CategoriaNoPermitida.class);
        assertThat(negocios.guardados.get(n.id()).estado()).isEqualTo(EstadoDeNegocio.BORRADOR);
    }

    // ---------------------------------------------------------------- N11 a N17, N23: admin

    @Test
    void n11_aprobar_deja_activo_con_auditoria_y_la_ficha_ya_lo_muestra() {
        Negocio n = enRevision();
        assertThatThrownBy(() -> ficha.ejecutar(n.id())).isInstanceOf(NegocioNoEncontrado.class);
        rastro.clear();
        Negocio a = administrar.aprobar(admin(), n.id(), null);
        assertThat(a.estado()).isEqualTo(EstadoDeNegocio.ACTIVO);
        assertThat(rastro).hasSize(1);
        assertThat(rastro.getFirst().accion()).isEqualTo("APROBAR_NEGOCIO");
        assertThat(rastro.getFirst().usuarioId()).isEqualTo(adminId);
        assertThat(rastro.getFirst().datosAntes()).containsEntry("estado", "EN_REVISION");
        assertThat(rastro.getFirst().datosDespues()).containsEntry("estado", "ACTIVO");
        assertThat(ficha.ejecutar(n.id()).categoriaNombre()).isEqualTo(abierta.nombre().texto());
    }

    @Test
    void n11_la_decision_se_toma_con_el_admin_y_ese_negocio_fijados() {
        Negocio n = enRevision();
        contextosFijados.clear();
        administrar.aprobar(admin(), n.id(), null);
        assertThat(contextosFijados).containsExactly("admin+negocio:%s".formatted(n.id()));
    }

    @Test
    void n12_quien_no_es_admin_no_aprueba_rechaza_suspende_ni_reactiva_ni_autoriza_y_no_se_toca_nada() {
        Negocio n = enRevision();
        List<Runnable> intentos = List.of(
                () -> administrar.aprobar(persona(duena), n.id(), null),
                () -> administrar.rechazar(persona(duena), n.id(), "motivo", null),
                () -> administrar.suspender(persona(duena), n.id(), "motivo", null),
                () -> administrar.reactivar(persona(duena), n.id(), null),
                () -> administrar.autorizarCategoria(persona(duena), n.id(), cerrada.id(), "evidencia"),
                () -> administrar.listar(persona(duena), null));
        for (Runnable intento : intentos) {
            assertThat(catchThrowable(intento)).isInstanceOf(SinPermisoDeAdministracion.class);
        }
        assertThat(negocios.guardados.get(n.id()).estado()).isEqualTo(EstadoDeNegocio.EN_REVISION);
        assertThat(autorizadasGuardadas).isEmpty();
    }

    @Test
    void n13_un_admin_sin_segundo_paso_no_decide() {
        Negocio n = enRevision();
        ContextoDeLlamada sinSegundoPaso = new ContextoDeLlamada(new Actor(adminId, List.of(), true, false, true),
                OrigenDeAuditoria.WEB, null, null);
        assertThatThrownBy(() -> administrar.aprobar(sinSegundoPaso, n.id(), null)).isInstanceOf(SegundoPasoRequerido.class);
        assertThat(negocios.guardados.get(n.id()).estado()).isEqualTo(EstadoDeNegocio.EN_REVISION);
    }

    @Test
    void n12_el_rechazo_de_un_intento_sin_permiso_deja_rastro_negado() {
        Negocio n = enRevision();
        rastro.clear();
        assertThatThrownBy(() -> administrar.aprobar(persona(otra), n.id(), null)).isInstanceOf(SinPermisoDeAdministracion.class);
        assertThat(eventos("APROBAR_NEGOCIO", ResultadoDeAuditoria.NEGADO)).hasSize(1);
        assertThat(eventos("APROBAR_NEGOCIO", ResultadoDeAuditoria.NEGADO).getFirst().datosDespues().toString())
                .contains("SinPermisoDeAdministracion");
    }

    @Test
    void n23_un_admin_no_aprueba_rechaza_suspende_reactiva_ni_autoriza_su_propio_negocio() {
        Negocio propio = crear.ejecutar(admin(adminId), completos(abierta.id()));
        solicitar.ejecutar(admin(adminId), propio.id());
        List<Runnable> intentos = List.of(
                () -> administrar.aprobar(admin(adminId), propio.id(), null),
                () -> administrar.rechazar(admin(adminId), propio.id(), "motivo", null),
                () -> administrar.suspender(admin(adminId), propio.id(), "motivo", null),
                () -> administrar.reactivar(admin(adminId), propio.id(), null),
                () -> administrar.autorizarCategoria(admin(adminId), propio.id(), cerrada.id(), "evidencia"));
        for (Runnable intento : intentos) {
            assertThat(catchThrowable(intento)).isInstanceOf(DecisionSobreNegocioPropio.class);
        }
        assertThat(negocios.guardados.get(propio.id()).estado()).isEqualTo(EstadoDeNegocio.EN_REVISION);
        assertThat(administrar.aprobar(admin(UUID.randomUUID()), propio.id(), null).estado()).isEqualTo(EstadoDeNegocio.ACTIVO);
    }

    @Test
    void n14_rechazar_sin_motivo_es_400_y_no_cambia() {
        Negocio n = enRevision();
        for (String motivo : new String[] {null, "", "   "}) {
            assertThatThrownBy(() -> administrar.rechazar(admin(), n.id(), motivo, null))
                    .isInstanceOf(SolicitudDeCatalogoInvalida.class);
        }
        assertThat(negocios.guardados.get(n.id()).estado()).isEqualTo(EstadoDeNegocio.EN_REVISION);
    }

    @Test
    void n14_rechazar_con_motivo_vuelve_a_borrador_y_el_dueno_lo_ve() {
        Negocio n = enRevision();
        Negocio r = administrar.rechazar(admin(), n.id(), "La dirección no coincide", null);
        assertThat(r.estado()).isEqualTo(EstadoDeNegocio.BORRADOR);
        assertThat(consultar.solicitud(persona(duena), n.id()).motivoRechazo()).isEqualTo("La dirección no coincide");
        assertThat(consultar.listar(persona(duena)).getFirst().motivoRechazo()).isEqualTo("La dirección no coincide");
        assertThat(eventos("RECHAZAR_NEGOCIO", ResultadoDeAuditoria.OK)).hasSize(1);
    }

    @Test
    void n15_suspender_con_motivo_saca_de_la_ficha_y_sin_motivo_es_400() {
        Negocio n = activo();
        assertThat(ficha.ejecutar(n.id()).nombreComercial()).isEqualTo("Abarrotes Doña Mary");
        assertThatThrownBy(() -> administrar.suspender(admin(), n.id(), "  ", null))
                .isInstanceOf(SolicitudDeCatalogoInvalida.class);
        assertThat(negocios.guardados.get(n.id()).estado()).isEqualTo(EstadoDeNegocio.ACTIVO);
        Negocio s = administrar.suspender(admin(), n.id(), "Quejas repetidas", null);
        assertThat(s.estado()).isEqualTo(EstadoDeNegocio.SUSPENDIDO);
        assertThatThrownBy(() -> ficha.ejecutar(n.id())).isInstanceOf(NegocioNoEncontrado.class);
    }

    @Test
    void n16_reactivar_un_suspendido_lo_deja_activo_y_en_la_ficha() {
        Negocio n = activo();
        administrar.suspender(admin(), n.id(), "Quejas", null);
        Negocio r = administrar.reactivar(admin(), n.id(), null);
        assertThat(r.estado()).isEqualTo(EstadoDeNegocio.ACTIVO);
        assertThat(ficha.ejecutar(n.id()).id()).isEqualTo(n.id());
        assertThat(eventos("REACTIVAR_NEGOCIO", ResultadoDeAuditoria.OK)).hasSize(1);
    }

    @Test
    void n17_una_transicion_no_permitida_es_409_deja_rastro_y_no_cambia_nada() {
        Negocio borrador = borradorCompleto();
        rastro.clear();
        assertThatThrownBy(() -> administrar.aprobar(admin(), borrador.id(), null)).isInstanceOf(TransicionDeNegocioInvalida.class);
        assertThat(negocios.guardados.get(borrador.id()).estado()).isEqualTo(EstadoDeNegocio.BORRADOR);
        assertThat(eventos("APROBAR_NEGOCIO", ResultadoDeAuditoria.NEGADO)).hasSize(1);
        assertThat(eventos("APROBAR_NEGOCIO", ResultadoDeAuditoria.OK)).isEmpty();
    }

    @Test
    void n19_la_version_vieja_es_409() {
        Negocio n = enRevision();
        long vieja = n.version();
        administrar.rechazar(admin(), n.id(), "motivo", vieja);
        assertThatThrownBy(() -> administrar.aprobar(admin(), n.id(), vieja)).isInstanceOf(VersionDesactualizada.class);
    }

    @Test
    void un_negocio_que_no_existe_es_404_para_el_admin() {
        assertThatThrownBy(() -> administrar.aprobar(admin(), UUID.randomUUID(), null)).isInstanceOf(NegocioNoEncontrado.class);
    }

    @Test
    void n11_el_admin_lista_por_estado_con_tope() {
        enRevision();
        activo();
        assertThat(administrar.listar(admin(), EstadoDeNegocio.ACTIVO)).hasSize(1);
        assertThat(administrar.listar(admin(), null)).hasSize(2);
        assertThat(contextosFijados).contains("admin");
    }

    // ---------------------------------------------------------------- N20: categorías autorizadas

    @Test
    void n20_autorizar_una_cerrada_con_evidencia_queda_ligada_y_auditada() {
        Negocio n = borradorCompleto();
        rastro.clear();
        var a = administrar.autorizarCategoria(admin(), n.id(), cerrada.id(), "Licencia sanitaria 123");
        assertThat(a.negocioId()).isEqualTo(n.id());
        assertThat(a.autorizadoPor()).isEqualTo(adminId);
        assertThat(autorizadas.existe(n.id(), cerrada.id())).isTrue();
        assertThat(rastro).hasSize(1);
        assertThat(rastro.getFirst().accion()).isEqualTo("AUTORIZAR_CATEGORIA_DE_NEGOCIO");
        assertThat(rastro.getFirst().negocioId()).isEqualTo(n.id());
    }

    @Test
    void n20_prohibida_y_abierta_son_409_y_no_se_guarda_nada() {
        Negocio n = borradorCompleto();
        assertThatThrownBy(() -> administrar.autorizarCategoria(admin(), n.id(), prohibida.id(), "evidencia"))
                .isInstanceOf(CategoriaNoAutorizable.class);
        assertThatThrownBy(() -> administrar.autorizarCategoria(admin(), n.id(), abierta.id(), "evidencia"))
                .isInstanceOf(CategoriaNoAutorizable.class);
        assertThat(autorizadasGuardadas).isEmpty();
    }

    @Test
    void n20_sin_evidencia_es_400_y_una_categoria_que_no_existe_es_404() {
        Negocio n = borradorCompleto();
        for (String evidencia : new String[] {null, "", "   "}) {
            assertThatThrownBy(() -> administrar.autorizarCategoria(admin(), n.id(), cerrada.id(), evidencia))
                    .isInstanceOf(SolicitudDeCatalogoInvalida.class);
        }
        assertThatThrownBy(() -> administrar.autorizarCategoria(admin(), n.id(), UUID.randomUUID(), "evidencia"))
                .isInstanceOf(CategoriaNoEncontrada.class);
        assertThatThrownBy(() -> administrar.autorizarCategoria(admin(), n.id(), null, "evidencia"))
                .isInstanceOf(CategoriaNoEncontrada.class);
        assertThat(autorizadasGuardadas).isEmpty();
    }

    @Test
    void n20_autorizar_dos_veces_la_misma_es_409() {
        Negocio n = borradorCompleto();
        administrar.autorizarCategoria(admin(), n.id(), cerrada.id(), "evidencia");
        assertThatThrownBy(() -> administrar.autorizarCategoria(admin(), n.id(), cerrada.id(), "otra"))
                .isInstanceOf(CategoriaYaAutorizada.class);
    }

    // ---------------------------------------------------------------- N21, N22: lecturas

    @Test
    void n21_la_ficha_de_un_negocio_que_no_existe_y_la_de_uno_que_no_es_activo_dan_el_mismo_404() {
        Negocio borrador = borradorCompleto();
        Negocio revision = enRevision();
        Negocio suspendido = activo();
        administrar.suspender(admin(), suspendido.id(), "motivo", null);
        Throwable inexistente = catchThrowable(() -> ficha.ejecutar(UUID.randomUUID()));
        assertThat(inexistente).isInstanceOf(NegocioNoEncontrado.class);
        for (UUID id : List.of(borrador.id(), revision.id(), suspendido.id())) {
            Throwable t = catchThrowable(() -> ficha.ejecutar(id));
            assertThat(t).isInstanceOf(NegocioNoEncontrado.class);
            assertThat(t.getMessage()).isEqualTo(inexistente.getMessage());
        }
    }

    @Test
    void n22_cada_dueno_lista_solo_los_suyos_con_su_persona_fijada() {
        crear.ejecutar(persona(duena), soloNombre("De ella 1"));
        crear.ejecutar(persona(duena), soloNombre("De ella 2"));
        crear.ejecutar(persona(otra), soloNombre("De la otra"));
        contextosFijados.clear();
        assertThat(consultar.listar(persona(duena))).extracting(r -> r.nombreComercial())
                .containsExactlyInAnyOrder("De ella 1", "De ella 2");
        assertThat(consultar.listar(persona(otra))).extracting(r -> r.nombreComercial()).containsExactly("De la otra");
        assertThat(contextosFijados).containsExactly("dueno:%s".formatted(duena), "dueno:%s".formatted(otra));
    }

    // ---------------------------------------------------------------- N24, N25: auditoría

    @Test
    void n24_si_la_auditoria_falla_el_cambio_se_cancela_en_cada_operacion() {
        Negocio borrador = borradorCompleto();
        Negocio revision = enRevision();
        Negocio nuevaRevision = crear.ejecutar(persona(otra), completos(abierta.id()));
        solicitar.ejecutar(persona(otra), nuevaRevision.id());
        Negocio activo = activo();
        falloLaAuditoria = true;

        assertThatThrownBy(() -> crear.ejecutar(persona(duena), soloNombre("Nuevo"))).isInstanceOf(AuditoriaNoRegistrada.class);
        assertThatThrownBy(() -> editar.ejecutar(persona(duena), activo.id(), soloNombre("Cambiado"), null))
                .isInstanceOf(AuditoriaNoRegistrada.class);
        assertThatThrownBy(() -> administrar.suspender(admin(), activo.id(), "motivo", null))
                .isInstanceOf(AuditoriaNoRegistrada.class);
        assertThatThrownBy(() -> administrar.aprobar(admin(), nuevaRevision.id(), null))
                .isInstanceOf(AuditoriaNoRegistrada.class);
        assertThatThrownBy(() -> administrar.rechazar(admin(), nuevaRevision.id(), "motivo", null))
                .isInstanceOf(AuditoriaNoRegistrada.class);
        assertThatThrownBy(() -> administrar.autorizarCategoria(admin(), borrador.id(), cerrada.id(), "evidencia"))
                .isInstanceOf(AuditoriaNoRegistrada.class);

        assertThat(negocios.guardados.get(activo.id()).estado()).isEqualTo(EstadoDeNegocio.ACTIVO);
        assertThat(negocios.guardados.get(activo.id()).nombre().texto()).isEqualTo("Abarrotes Doña Mary");
        assertThat(negocios.guardados.get(nuevaRevision.id()).estado()).isEqualTo(EstadoDeNegocio.EN_REVISION);
        assertThat(negocios.guardados.get(revision.id()).estado()).isEqualTo(EstadoDeNegocio.EN_REVISION);
        assertThat(negocios.guardados).hasSize(4);
        assertThat(autorizadasGuardadas).isEmpty();
    }

    @Test
    void n24_cada_cambio_deja_exactamente_una_fila_ok() {
        Negocio n = crear.ejecutar(persona(duena), completos(abierta.id()));
        editar.ejecutar(persona(duena), n.id(), soloNombre("Otro nombre"), null);
        solicitar.ejecutar(persona(duena), n.id());
        administrar.aprobar(admin(), n.id(), null);
        administrar.suspender(admin(), n.id(), "motivo", null);
        administrar.reactivar(admin(), n.id(), null);
        administrar.autorizarCategoria(admin(), n.id(), cerrada.id(), "evidencia");
        assertThat(rastro).extracting(EventoDeAuditoria::accion).containsExactly("CREAR_NEGOCIO", "EDITAR_NEGOCIO",
                "SOLICITAR_REVISION_DE_NEGOCIO", "APROBAR_NEGOCIO", "SUSPENDER_NEGOCIO", "REACTIVAR_NEGOCIO",
                "AUTORIZAR_CATEGORIA_DE_NEGOCIO");
        assertThat(rastro).allSatisfy(e -> assertThat(e.resultado()).isEqualTo(ResultadoDeAuditoria.OK));
    }

    @Test
    void n25_mil_rechazos_de_un_mismo_usuario_no_inflan_la_auditoria() {
        Negocio n = borradorCompleto();
        rastro.clear();
        for (int i = 0; i < 1000; i++) {
            assertThatThrownBy(() -> administrar.aprobar(persona(otra), n.id(), null))
                    .isInstanceOf(SinPermisoDeAdministracion.class);
        }
        assertThat(rastro.size()).isLessThanOrEqualTo(20).isGreaterThanOrEqualTo(1);
        assertThat(rechazos.sinAnotar()).isGreaterThanOrEqualTo(980);
    }

    @Test
    void n25_mil_rechazos_distintos_de_un_mismo_usuario_se_topan_por_usuario() {
        Map<UUID, Integer> intentos = new HashMap<>();
        for (int i = 0; i < 1000; i++) {
            UUID negocioInexistente = UUID.randomUUID();
            intentos.merge(negocioInexistente, 1, Integer::sum);
            assertThatThrownBy(() -> editar.ejecutar(persona(otra), negocioInexistente, soloNombre("x"), null))
                    .isInstanceOf(SinPermiso.class);
        }
        assertThat(rastro.size()).isLessThanOrEqualTo(20);
        assertThat(rastro).allSatisfy(e -> assertThat(e.resultado()).isEqualTo(ResultadoDeAuditoria.NEGADO));
    }
}
