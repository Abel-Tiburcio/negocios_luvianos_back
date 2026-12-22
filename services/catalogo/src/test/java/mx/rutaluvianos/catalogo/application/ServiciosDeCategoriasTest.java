package mx.rutaluvianos.catalogo.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.adapter.out.limitedetasa.LimitadorDeTasaEnMemoria;
import mx.rutaluvianos.catalogo.application.caso.ServicioAdministrarAtributos;
import mx.rutaluvianos.catalogo.application.caso.ServicioAdministrarCategorias;
import mx.rutaluvianos.catalogo.application.caso.ServicioConsultarCategorias;
import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeAtributo;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeCambioDeAtributo;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeCambioDeCategoria;
import mx.rutaluvianos.catalogo.application.dto.SolicitudDeCategoria;
import mx.rutaluvianos.catalogo.application.dto.TopeDeTasa;
import mx.rutaluvianos.catalogo.application.port.salida.RegistroDeAuditoria;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioAtributosDeCategoria;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioCategorias;
import mx.rutaluvianos.catalogo.application.port.salida.Transaccion;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDeAdministracion;
import mx.rutaluvianos.catalogo.application.soporte.AuditoriaNoRegistrada;
import mx.rutaluvianos.catalogo.application.soporte.FiltroDeRechazosAuditadosConTope;
import mx.rutaluvianos.catalogo.application.soporte.OperacionAuditadaDeAdministracionTransaccional;
import mx.rutaluvianos.catalogo.domain.error.AperturaNoPermitida;
import mx.rutaluvianos.catalogo.domain.error.AtributoNoEncontrado;
import mx.rutaluvianos.catalogo.domain.error.CategoriaDemasiadoProfunda;
import mx.rutaluvianos.catalogo.domain.error.CategoriaNoEncontrada;
import mx.rutaluvianos.catalogo.domain.error.CategoriaProhibidaNoCambia;
import mx.rutaluvianos.catalogo.domain.error.NombreDeCatalogoInvalido;
import mx.rutaluvianos.catalogo.domain.error.NombreRepetido;
import mx.rutaluvianos.catalogo.domain.error.SegundoPasoRequerido;
import mx.rutaluvianos.catalogo.domain.error.SinPermisoDeAdministracion;
import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;
import mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeApertura;
import mx.rutaluvianos.catalogo.domain.estado.NivelDeAtributo;
import mx.rutaluvianos.catalogo.domain.estado.OrigenDeAuditoria;
import mx.rutaluvianos.catalogo.domain.estado.ResultadoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.modelo.AtributoDeCategoria;
import mx.rutaluvianos.catalogo.domain.modelo.Categoria;
import mx.rutaluvianos.catalogo.domain.valor.Actor;
import mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.valor.NombreDeCatalogo;
import mx.rutaluvianos.catalogo.soporte.RelojFijo;

/**
 * Los casos de uso de categorías y atributos con puertos falsos (sin base): admin con segundo paso antes de tocar
 * nada (K5, K6), reglas de K3, K4, K7 a K10 y K16, y la auditoría (K17): una fila por cambio con el antes y el después,
 * el rechazo también deja rastro (con tope) y si la auditoría falla el cambio se deshace.
 */
class ServiciosDeCategoriasTest {

    private static final Instant AHORA = Instant.parse("2026-12-22T10:00:00Z");

    private final UUID adminId = UUID.randomUUID();
    private final Map<UUID, Categoria> filasDeCategorias = new LinkedHashMap<>();
    private final Map<UUID, AtributoDeCategoria> filasDeAtributos = new LinkedHashMap<>();
    private final List<EventoDeAuditoria> rastro = new ArrayList<>();
    private int transaccionesDeAdmin;
    private int transaccionesNormales;
    private boolean falloLaAuditoria;
    private int consultasDeLectura;

    private final Transaccion transaccion = new Transaccion() {
        @Override
        public <T> T ejecutar(Supplier<T> trabajo) {
            transaccionesNormales++;
            return correr(trabajo);
        }

        @Override
        public <T> T ejecutarEnNegocio(UUID negocioId, Supplier<T> trabajo) {
            throw new AssertionError("Las categorias no son de ningun negocio");
        }
    };

    private final TransaccionDeAdministracion administracion = new TransaccionDeAdministracion() {
        @Override
        public <T> T ejecutarComoAdmin(Supplier<T> trabajo) {
            transaccionesDeAdmin++;
            return correr(trabajo);
        }
    };

    /** Imita el rollback: si el trabajo lanza, lo escrito dentro se descarta. */
    private <T> T correr(Supplier<T> trabajo) {
        Map<UUID, Categoria> categoriasAntes = new LinkedHashMap<>(filasDeCategorias);
        Map<UUID, AtributoDeCategoria> atributosAntes = new LinkedHashMap<>(filasDeAtributos);
        int eventos = rastro.size();
        try {
            return trabajo.get();
        } catch (RuntimeException e) {
            filasDeCategorias.clear();
            filasDeCategorias.putAll(categoriasAntes);
            filasDeAtributos.clear();
            filasDeAtributos.putAll(atributosAntes);
            while (rastro.size() > eventos) {
                rastro.removeLast();
            }
            throw e;
        }
    }

    private final RegistroDeAuditoria auditoria = evento -> {
        if (falloLaAuditoria) {
            throw new AuditoriaNoRegistrada(evento.accion(), "java.sql.SQLException", "XX000");
        }
        rastro.add(evento);
    };

    private final RepositorioCategorias categorias = new RepositorioCategorias() {
        @Override
        public Optional<Categoria> buscar(UUID id) {
            return Optional.ofNullable(filasDeCategorias.get(id));
        }

        @Override
        public List<Categoria> listarTodas() {
            consultasDeLectura++;
            return List.copyOf(filasDeCategorias.values());
        }

        @Override
        public List<Categoria> listarHijas(UUID padreId) {
            return filasDeCategorias.values().stream().filter(c -> padreId.equals(c.padreId())).toList();
        }

        @Override
        public boolean existeNombre(UUID padreId, String nombreNormalizado, UUID exceptoId) {
            return filasDeCategorias.values().stream().anyMatch(c -> java.util.Objects.equals(c.padreId(), padreId)
                    && c.nombre().normalizado().equals(nombreNormalizado) && !c.id().equals(exceptoId));
        }

        @Override
        public void guardar(Categoria categoria) {
            filasDeCategorias.put(categoria.id(), categoria);
        }

        @Override
        public Categoria actualizar(Categoria categoria) {
            Categoria guardada = new Categoria(categoria.id(), categoria.padreId(), categoria.nombre(),
                    categoria.estado(), categoria.version() + 1, categoria.creadoEn(), categoria.actualizadoEn());
            filasDeCategorias.put(guardada.id(), guardada);
            return guardada;
        }
    };

    private final RepositorioAtributosDeCategoria atributos = new RepositorioAtributosDeCategoria() {
        @Override
        public Optional<AtributoDeCategoria> buscar(UUID id) {
            return Optional.ofNullable(filasDeAtributos.get(id));
        }

        @Override
        public List<AtributoDeCategoria> listarTodos() {
            consultasDeLectura++;
            return List.copyOf(filasDeAtributos.values());
        }

        @Override
        public List<AtributoDeCategoria> listarDe(Collection<UUID> categoriaIds) {
            return filasDeAtributos.values().stream().filter(a -> categoriaIds.contains(a.categoriaId())).toList();
        }

        @Override
        public void guardar(AtributoDeCategoria atributo) {
            filasDeAtributos.put(atributo.id(), atributo);
        }

        @Override
        public AtributoDeCategoria actualizar(AtributoDeCategoria atributo) {
            AtributoDeCategoria guardado = new AtributoDeCategoria(atributo.id(), atributo.categoriaId(),
                    atributo.nombre(), atributo.nivel(), atributo.obligatorio(), atributo.visibleEnFiltro(),
                    atributo.version() + 1, atributo.creadoEn(), atributo.actualizadoEn());
            filasDeAtributos.put(guardado.id(), guardado);
            return guardado;
        }
    };

    private ServicioAdministrarCategorias servicioDeCategorias;
    private ServicioAdministrarAtributos servicioDeAtributos;
    private ServicioConsultarCategorias consulta;
    private FiltroDeRechazosAuditadosConTope filtro;

    @BeforeEach
    void armar() {
        filtro = new FiltroDeRechazosAuditadosConTope(new LimitadorDeTasaEnMemoria(new RelojFijo(AHORA), 1000),
                new TopeDeTasa(1, Duration.ofMinutes(10)), new TopeDeTasa(20, Duration.ofHours(1)));
        var operacion = new OperacionAuditadaDeAdministracionTransaccional(administracion, transaccion, auditoria);
        servicioDeCategorias = new ServicioAdministrarCategorias(operacion, categorias, UUID::randomUUID, () -> AHORA, filtro);
        servicioDeAtributos = new ServicioAdministrarAtributos(operacion, categorias, atributos, UUID::randomUUID,
                () -> AHORA, filtro);
        consulta = new ServicioConsultarCategorias(transaccion, categorias, atributos);
    }

    private ContextoDeLlamada admin() {
        return new ContextoDeLlamada(new Actor(adminId, List.of(), true, true), OrigenDeAuditoria.WEB, "10.0.0.5", "agente");
    }

    private Categoria crear(String nombre, UUID padre, EstadoDeApertura estado) {
        if (estado == EstadoDeApertura.PROHIBIDA) {
            // Una prohibida solo existe porque la migracion la sembro: se siembra igual, sin pasar por el caso de uso.
            Categoria sembrada = new Categoria(UUID.randomUUID(), padre, NombreDeCatalogo.de(nombre), estado, 0L,
                    java.time.Instant.parse("2026-12-22T00:00:00Z"), java.time.Instant.parse("2026-12-22T00:00:00Z"));
            filasDeCategorias.put(sembrada.id(), sembrada);
            return sembrada;
        }
        return servicioDeCategorias.crear(admin(), new SolicitudDeCategoria(nombre, padre, estado));
    }

    private EventoDeAuditoria ultimoEvento() {
        return rastro.getLast();
    }

    // ------------------------------------------------------------------------ K5 y K6 (la segunda puerta)

    @Test
    void k5_k6_sin_ser_admin_con_segundo_paso_no_se_abre_ninguna_transaccion_ni_se_toca_nada() {
        Categoria existente = crear("Hogar", null, EstadoDeApertura.ABIERTA);
        int abiertas = transaccionesDeAdmin;
        List<ContextoDeLlamada> intrusos = List.of(
                new ContextoDeLlamada(new Actor(adminId, List.of(), false, false), OrigenDeAuditoria.WEB, null, null),
                new ContextoDeLlamada(new Actor(adminId, List.of(), false, true), OrigenDeAuditoria.WEB, null, null),
                new ContextoDeLlamada(new Actor(adminId, List.of(), true, false), OrigenDeAuditoria.WEB, null, null));
        for (ContextoDeLlamada intruso : intrusos) {
            Class<? extends Throwable> esperado = intruso.actor().esAdmin() ? SegundoPasoRequerido.class
                    : SinPermisoDeAdministracion.class;
            assertThatThrownBy(() -> servicioDeCategorias.crear(intruso, new SolicitudDeCategoria("Nueva", null, null)))
                    .isInstanceOf(esperado);
            assertThatThrownBy(() -> servicioDeCategorias.cambiar(intruso,
                    new SolicitudDeCambioDeCategoria(existente.id(), "Otro", EstadoDeApertura.CERRADA, 0L)))
                    .isInstanceOf(esperado);
            assertThatThrownBy(() -> servicioDeAtributos.agregar(intruso,
                    new SolicitudDeAtributo(existente.id(), "Marca", NivelDeAtributo.PRODUCTO, null, null)))
                    .isInstanceOf(esperado);
            assertThatThrownBy(() -> consulta.completo(intruso)).isInstanceOf(esperado);
            assertThatThrownBy(() -> consulta.una(intruso, existente.id())).isInstanceOf(esperado);
        }
        assertThat(transaccionesDeAdmin).as("ninguna transaccion de administrador nueva").isEqualTo(abiertas);
        assertThat(filasDeCategorias).hasSize(1);
        assertThat(filasDeCategorias.get(existente.id())).isEqualTo(existente);
        assertThat(filasDeAtributos).isEmpty();
    }

    // ------------------------------------------------------------------------ K4

    @Test
    void k4_crear_deja_la_categoria_y_una_fila_de_auditoria_con_el_despues() {
        Categoria hogar = crear("  Hogar ", null, EstadoDeApertura.ABIERTA);
        assertThat(filasDeCategorias).containsValue(hogar);
        assertThat(hogar.nombre().texto()).isEqualTo("Hogar");
        assertThat(transaccionesDeAdmin).isEqualTo(1);
        assertThat(rastro).hasSize(1);
        EventoDeAuditoria e = ultimoEvento();
        assertThat(e.accion()).isEqualTo("CREAR_CATEGORIA");
        assertThat(e.entidad()).isEqualTo("categoria");
        assertThat(e.entidadId()).isEqualTo(hogar.id());
        assertThat(e.usuarioId()).isEqualTo(adminId);
        assertThat(e.negocioId()).as("tabla global: sin negocio").isNull();
        assertThat(e.resultado()).isEqualTo(ResultadoDeAuditoria.OK);
        assertThat(e.permisoUsado().ref()).isEqualTo("admin");
        assertThat(e.datosAntes()).isNull();
        assertThat(e.datosDespues()).containsEntry("nombre", "Hogar").containsEntry("estadoApertura", "ABIERTA")
                .containsEntry("padreId", null);
        assertThat(e.ip()).isEqualTo("10.0.0.5");
    }

    @Test
    void sin_estado_la_categoria_nace_cerrada_lo_mas_seguro() {
        assertThat(crear("Nueva", null, null).estado()).isEqualTo(EstadoDeApertura.CERRADA);
    }

    @Test
    void k4_el_nombre_no_se_repite_bajo_el_mismo_padre_sin_acentos_ni_mayusculas() {
        Categoria alimentos = crear("Alimentos", null, EstadoDeApertura.ABIERTA);
        crear("Panadería", alimentos.id(), EstadoDeApertura.ABIERTA);
        for (String repetido : List.of("Panadería", "panaderia", "PANADERÍA ", "  panadería")) {
            assertThatThrownBy(() -> crear(repetido, alimentos.id(), EstadoDeApertura.ABIERTA))
                    .as(repetido).isInstanceOf(NombreRepetido.class);
        }
        assertThat(filasDeCategorias).hasSize(2);
        // En otro padre (o en el nivel 1) el mismo nombre es otro nombre.
        Categoria hogar = crear("Hogar", null, EstadoDeApertura.ABIERTA);
        assertThat(crear("Panadería", hogar.id(), EstadoDeApertura.ABIERTA).nombre().texto()).isEqualTo("Panadería");
        assertThat(crear("Panadería", null, EstadoDeApertura.ABIERTA).padreId()).isNull();
        assertThatThrownBy(() -> crear("panaderia", null, null)).isInstanceOf(NombreRepetido.class);
    }

    @Test
    void k3_no_se_crea_una_hija_de_una_hija_y_el_padre_debe_existir() {
        Categoria raiz = crear("Hogar", null, EstadoDeApertura.ABIERTA);
        Categoria hija = crear("Limpieza", raiz.id(), EstadoDeApertura.ABIERTA);
        assertThatThrownBy(() -> crear("Trapeadores", hija.id(), EstadoDeApertura.ABIERTA))
                .isInstanceOf(CategoriaDemasiadoProfunda.class);
        assertThatThrownBy(() -> crear("Huerfana", UUID.randomUUID(), EstadoDeApertura.ABIERTA))
                .isInstanceOf(CategoriaNoEncontrada.class);
        assertThat(filasDeCategorias).hasSize(2);
    }

    @Test
    void k11_un_nombre_malo_no_crea_nada_y_deja_rechazo_en_la_auditoria() {
        assertThatThrownBy(() -> crear("", null, null)).isInstanceOf(NombreDeCatalogoInvalido.class);
        assertThatThrownBy(() -> crear("a\u0000b", null, null)).isInstanceOf(NombreDeCatalogoInvalido.class);
        assertThat(filasDeCategorias).isEmpty();
        assertThat(rastro).hasSize(1);
        assertThat(ultimoEvento().resultado()).isEqualTo(ResultadoDeAuditoria.NEGADO);
    }

    // ------------------------------------------------------------------------ K7, K8, K9, K16

    @Test
    void h01_crear_una_prohibida_por_el_caso_de_uso_es_rechazado_y_no_guarda_nada_pero_queda_anotado() {
        int antes = filasDeCategorias.size();
        assertThatThrownBy(() -> servicioDeCategorias.crear(admin(),
                new SolicitudDeCategoria("Pirotecnia nueva", null, EstadoDeApertura.PROHIBIDA)))
                .isInstanceOf(AperturaNoPermitida.class);
        assertThat(filasDeCategorias).hasSize(antes);
        assertThat(rastro).hasSize(1);
        assertThat(ultimoEvento().resultado()).isEqualTo(ResultadoDeAuditoria.NEGADO);
    }

    @Test
    void k7_una_prohibida_no_se_abre_ni_se_cierra_ni_se_renombra_y_el_intento_queda_anotado() {
        Categoria armas = crear("Armas", null, EstadoDeApertura.PROHIBIDA);
        rastro.clear();
        for (EstadoDeApertura destino : new EstadoDeApertura[] {EstadoDeApertura.ABIERTA, EstadoDeApertura.CERRADA}) {
            assertThatThrownBy(() -> servicioDeCategorias.cambiar(admin(),
                    new SolicitudDeCambioDeCategoria(armas.id(), null, destino, armas.version())))
                    .isInstanceOf(CategoriaProhibidaNoCambia.class);
        }
        assertThatThrownBy(() -> servicioDeCategorias.cambiar(admin(),
                new SolicitudDeCambioDeCategoria(armas.id(), "Cuchillos", null, armas.version())))
                .isInstanceOf(CategoriaProhibidaNoCambia.class);
        assertThat(filasDeCategorias.get(armas.id())).isEqualTo(armas);
        // El mismo rechazo se anota una sola vez por ventana: el tope protege a la auditoria inmutable.
        assertThat(rastro).hasSize(1);
        EventoDeAuditoria e = ultimoEvento();
        assertThat(e.resultado()).isEqualTo(ResultadoDeAuditoria.NEGADO);
        assertThat(e.accion()).isEqualTo("CAMBIAR_CATEGORIA");
        assertThat(e.entidadId()).isEqualTo(armas.id());
        assertThat(e.datosDespues()).containsEntry("motivo", "CategoriaProhibidaNoCambia");
        assertThat(filtro.sinAnotar()).isEqualTo(2);
    }

    @Test
    void k8_abrir_una_cerrada_queda_auditado_con_el_antes_y_el_despues() {
        Categoria alcohol = crear("Alcohol", null, EstadoDeApertura.CERRADA);
        Categoria abierta = servicioDeCategorias.cambiar(admin(),
                new SolicitudDeCambioDeCategoria(alcohol.id(), null, EstadoDeApertura.ABIERTA, alcohol.version()));
        assertThat(abierta.estado()).isEqualTo(EstadoDeApertura.ABIERTA);
        assertThat(abierta.version()).isEqualTo(alcohol.version() + 1);
        EventoDeAuditoria e = ultimoEvento();
        assertThat(e.accion()).isEqualTo("CAMBIAR_CATEGORIA");
        assertThat(e.resultado()).isEqualTo(ResultadoDeAuditoria.OK);
        assertThat(e.entidadId()).isEqualTo(alcohol.id());
        assertThat(e.datosAntes()).containsEntry("estadoApertura", "CERRADA").containsEntry("version", 0L);
        assertThat(e.datosDespues()).containsEntry("estadoApertura", "ABIERTA").containsEntry("version", 1L);
    }

    @Test
    void k9_cerrar_una_abierta_solo_cambia_el_estado() {
        Categoria hogar = crear("Hogar", null, EstadoDeApertura.ABIERTA);
        Categoria cerrada = servicioDeCategorias.cambiar(admin(),
                new SolicitudDeCambioDeCategoria(hogar.id(), null, EstadoDeApertura.CERRADA, hogar.version()));
        assertThat(cerrada.estado()).isEqualTo(EstadoDeApertura.CERRADA);
        assertThat(cerrada.nombre()).isEqualTo(hogar.nombre());
        assertThat(ultimoEvento().datosAntes()).containsEntry("estadoApertura", "ABIERTA");
    }

    @Test
    void renombrar_respeta_la_unicidad_y_permite_conservar_el_propio_nombre() {
        Categoria alimentos = crear("Alimentos", null, EstadoDeApertura.ABIERTA);
        Categoria abarrotes = crear("Abarrotes", alimentos.id(), EstadoDeApertura.ABIERTA);
        crear("Botanas", alimentos.id(), EstadoDeApertura.ABIERTA);
        assertThatThrownBy(() -> servicioDeCategorias.cambiar(admin(),
                new SolicitudDeCambioDeCategoria(abarrotes.id(), "BOTANAS", null, abarrotes.version())))
                .isInstanceOf(NombreRepetido.class);
        // Cambiar solo acentos/mayusculas de su propio nombre no choca consigo misma.
        Categoria renombrada = servicioDeCategorias.cambiar(admin(),
                new SolicitudDeCambioDeCategoria(abarrotes.id(), "ABARROTES", null, abarrotes.version()));
        assertThat(renombrada.nombre().texto()).isEqualTo("ABARROTES");
    }

    @Test
    void k16_una_version_vieja_o_ausente_no_cambia_nada() {
        Categoria hogar = crear("Hogar", null, EstadoDeApertura.ABIERTA);
        Categoria cambiada = servicioDeCategorias.cambiar(admin(),
                new SolicitudDeCambioDeCategoria(hogar.id(), null, EstadoDeApertura.CERRADA, hogar.version()));
        assertThatThrownBy(() -> servicioDeCategorias.cambiar(admin(),
                new SolicitudDeCambioDeCategoria(hogar.id(), null, EstadoDeApertura.ABIERTA, hogar.version())))
                .isInstanceOf(VersionDesactualizada.class);
        assertThat(filasDeCategorias.get(hogar.id())).isEqualTo(cambiada);
        assertThatThrownBy(() -> servicioDeCategorias.cambiar(admin(),
                new SolicitudDeCambioDeCategoria(hogar.id(), null, EstadoDeApertura.ABIERTA, null)))
                .isInstanceOf(SolicitudDeCatalogoInvalida.class);
        assertThatThrownBy(() -> servicioDeCategorias.cambiar(admin(),
                new SolicitudDeCambioDeCategoria(UUID.randomUUID(), null, EstadoDeApertura.ABIERTA, 0L)))
                .isInstanceOf(CategoriaNoEncontrada.class);
    }

    // ------------------------------------------------------------------------ K10

    @Test
    void k10_agregar_un_atributo_lleva_nivel_obligatorio_filtro_y_deja_auditoria() {
        Categoria juguetes = crear("Juguetes", null, EstadoDeApertura.ABIERTA);
        AtributoDeCategoria marca = servicioDeAtributos.agregar(admin(),
                new SolicitudDeAtributo(juguetes.id(), "Marca", NivelDeAtributo.PRODUCTO, true, true));
        assertThat(marca.categoriaId()).isEqualTo(juguetes.id());
        assertThat(marca.nivel()).isEqualTo(NivelDeAtributo.PRODUCTO);
        assertThat(marca.obligatorio()).isTrue();
        assertThat(marca.visibleEnFiltro()).isTrue();
        AtributoDeCategoria piezas = servicioDeAtributos.agregar(admin(),
                new SolicitudDeAtributo(juguetes.id(), "Piezas", NivelDeAtributo.ARTICULO, null, null));
        assertThat(piezas.obligatorio()).as("sin dato, falso").isFalse();
        assertThat(piezas.visibleEnFiltro()).isFalse();
        EventoDeAuditoria e = ultimoEvento();
        assertThat(e.accion()).isEqualTo("AGREGAR_ATRIBUTO_CATEGORIA");
        assertThat(e.entidad()).isEqualTo("atributo_categoria");
        assertThat(e.entidadId()).isEqualTo(piezas.id());
        assertThat(e.datosDespues()).containsEntry("nivel", "ARTICULO").containsEntry("nombre", "Piezas")
                .containsEntry("categoriaId", juguetes.id().toString());
    }

    @Test
    void k10_el_nombre_es_unico_por_categoria_y_tambien_frente_a_su_padre_y_sus_hijas() {
        Categoria hogar = crear("Hogar", null, EstadoDeApertura.ABIERTA);
        Categoria limpieza = crear("Limpieza", hogar.id(), EstadoDeApertura.ABIERTA);
        Categoria ferreteria = crear("Ferretería", hogar.id(), EstadoDeApertura.ABIERTA);
        servicioDeAtributos.agregar(admin(), new SolicitudDeAtributo(hogar.id(), "Marca", NivelDeAtributo.PRODUCTO, null, null));
        servicioDeAtributos.agregar(admin(), new SolicitudDeAtributo(limpieza.id(), "Aroma", NivelDeAtributo.ARTICULO, null, null));

        assertThatThrownBy(() -> servicioDeAtributos.agregar(admin(),
                new SolicitudDeAtributo(hogar.id(), "MARCA", NivelDeAtributo.PRODUCTO, null, null)))
                .as("en la misma categoria").isInstanceOf(NombreRepetido.class);
        assertThatThrownBy(() -> servicioDeAtributos.agregar(admin(),
                new SolicitudDeAtributo(limpieza.id(), "marca", NivelDeAtributo.PRODUCTO, null, null)))
                .as("la hija repite uno del padre").isInstanceOf(NombreRepetido.class);
        assertThatThrownBy(() -> servicioDeAtributos.agregar(admin(),
                new SolicitudDeAtributo(hogar.id(), "Árôma".replace("ô", "o"), NivelDeAtributo.PRODUCTO, null, null)))
                .as("el padre repite uno de su hija, sin acentos").isInstanceOf(NombreRepetido.class);
        // Dos hermanas pueden tener el mismo nombre de atributo entre ellas.
        servicioDeAtributos.agregar(admin(), new SolicitudDeAtributo(ferreteria.id(), "Aroma", NivelDeAtributo.ARTICULO, null, null));
        assertThat(filasDeAtributos).hasSize(3);
    }

    @Test
    void k10_atributo_sin_nivel_nombre_malo_o_categoria_inexistente_o_prohibida() {
        Categoria hogar = crear("Hogar", null, EstadoDeApertura.ABIERTA);
        Categoria armas = crear("Armas", null, EstadoDeApertura.PROHIBIDA);
        assertThatThrownBy(() -> servicioDeAtributos.agregar(admin(), new SolicitudDeAtributo(hogar.id(), "Marca", null, null, null)))
                .isInstanceOf(SolicitudDeCatalogoInvalida.class);
        assertThatThrownBy(() -> servicioDeAtributos.agregar(admin(),
                new SolicitudDeAtributo(hogar.id(), " ", NivelDeAtributo.PRODUCTO, null, null)))
                .isInstanceOf(NombreDeCatalogoInvalido.class);
        assertThatThrownBy(() -> servicioDeAtributos.agregar(admin(),
                new SolicitudDeAtributo(UUID.randomUUID(), "Marca", NivelDeAtributo.PRODUCTO, null, null)))
                .isInstanceOf(CategoriaNoEncontrada.class);
        assertThatThrownBy(() -> servicioDeAtributos.agregar(admin(),
                new SolicitudDeAtributo(armas.id(), "Calibre", NivelDeAtributo.PRODUCTO, null, null)))
                .isInstanceOf(CategoriaProhibidaNoCambia.class);
        assertThat(filasDeAtributos).isEmpty();
    }

    @Test
    void cambiar_un_atributo_audita_antes_y_despues_exige_version_y_que_sea_de_esa_categoria() {
        Categoria hogar = crear("Hogar", null, EstadoDeApertura.ABIERTA);
        Categoria agro = crear("Agro", null, EstadoDeApertura.ABIERTA);
        AtributoDeCategoria marca = servicioDeAtributos.agregar(admin(),
                new SolicitudDeAtributo(hogar.id(), "Marca", NivelDeAtributo.PRODUCTO, false, false));

        AtributoDeCategoria cambiada = servicioDeAtributos.cambiar(admin(),
                new SolicitudDeCambioDeAtributo(hogar.id(), marca.id(), null, true, true, marca.version()));
        assertThat(cambiada.obligatorio()).isTrue();
        assertThat(cambiada.nombre()).isEqualTo(marca.nombre());
        assertThat(cambiada.nivel()).isEqualTo(NivelDeAtributo.PRODUCTO);
        assertThat(ultimoEvento().accion()).isEqualTo("CAMBIAR_ATRIBUTO_CATEGORIA");
        assertThat(ultimoEvento().datosAntes()).containsEntry("obligatorio", false);
        assertThat(ultimoEvento().datosDespues()).containsEntry("obligatorio", true);

        assertThatThrownBy(() -> servicioDeAtributos.cambiar(admin(),
                new SolicitudDeCambioDeAtributo(hogar.id(), marca.id(), null, false, null, marca.version())))
                .isInstanceOf(VersionDesactualizada.class);
        assertThatThrownBy(() -> servicioDeAtributos.cambiar(admin(),
                new SolicitudDeCambioDeAtributo(hogar.id(), marca.id(), null, false, null, null)))
                .isInstanceOf(SolicitudDeCatalogoInvalida.class);
        assertThatThrownBy(() -> servicioDeAtributos.cambiar(admin(),
                new SolicitudDeCambioDeAtributo(agro.id(), marca.id(), null, false, null, cambiada.version())))
                .as("el atributo es de otra categoria").isInstanceOf(AtributoNoEncontrado.class);
        assertThatThrownBy(() -> servicioDeAtributos.cambiar(admin(),
                new SolicitudDeCambioDeAtributo(hogar.id(), UUID.randomUUID(), null, false, null, 0L)))
                .isInstanceOf(AtributoNoEncontrado.class);
    }

    @Test
    void renombrar_un_atributo_no_puede_chocar_con_otro_del_linaje() {
        Categoria hogar = crear("Hogar", null, EstadoDeApertura.ABIERTA);
        AtributoDeCategoria marca = servicioDeAtributos.agregar(admin(),
                new SolicitudDeAtributo(hogar.id(), "Marca", NivelDeAtributo.PRODUCTO, null, null));
        servicioDeAtributos.agregar(admin(), new SolicitudDeAtributo(hogar.id(), "Material", NivelDeAtributo.PRODUCTO, null, null));
        assertThatThrownBy(() -> servicioDeAtributos.cambiar(admin(),
                new SolicitudDeCambioDeAtributo(hogar.id(), marca.id(), "material", null, null, marca.version())))
                .isInstanceOf(NombreRepetido.class);
        // Cambiar mayusculas de su propio nombre no choca consigo mismo.
        assertThat(servicioDeAtributos.cambiar(admin(),
                new SolicitudDeCambioDeAtributo(hogar.id(), marca.id(), "MARCA", null, null, marca.version()))
                .nombre().texto()).isEqualTo("MARCA");
    }

    // ------------------------------------------------------------------------ K17

    @Test
    void k17_si_la_auditoria_falla_el_cambio_se_deshace_y_se_avisa() {
        Categoria hogar = crear("Hogar", null, EstadoDeApertura.ABIERTA);
        int eventos = rastro.size();
        falloLaAuditoria = true;
        assertThatThrownBy(() -> crear("Agro", null, EstadoDeApertura.ABIERTA)).isInstanceOf(AuditoriaNoRegistrada.class);
        assertThatThrownBy(() -> servicioDeCategorias.cambiar(admin(),
                new SolicitudDeCambioDeCategoria(hogar.id(), null, EstadoDeApertura.CERRADA, hogar.version())))
                .isInstanceOf(AuditoriaNoRegistrada.class);
        assertThatThrownBy(() -> servicioDeAtributos.agregar(admin(),
                new SolicitudDeAtributo(hogar.id(), "Marca", NivelDeAtributo.PRODUCTO, null, null)))
                .isInstanceOf(AuditoriaNoRegistrada.class);
        assertThat(filasDeCategorias).hasSize(1);
        assertThat(filasDeCategorias.get(hogar.id()).estado()).isEqualTo(EstadoDeApertura.ABIERTA);
        assertThat(filasDeAtributos).isEmpty();
        assertThat(rastro).hasSize(eventos);
    }

    @Test
    void k17_un_fallo_al_auditar_el_rechazo_no_tapa_el_rechazo_original() {
        Categoria hogar = crear("Hogar", null, EstadoDeApertura.ABIERTA);
        falloLaAuditoria = true;
        assertThatThrownBy(() -> crear("hogar", null, null)).isInstanceOf(NombreRepetido.class);
        assertThat(filasDeCategorias).hasSize(1);
        assertThat(filasDeCategorias.get(hogar.id())).isEqualTo(hogar);
    }

    // ------------------------------------------------------------------------ K2 y K12 en el caso de uso

    @Test
    void k2_el_publico_se_lee_sin_ser_admin_con_solo_lo_abierto_y_en_dos_consultas() {
        Categoria hogar = crear("Hogar", null, EstadoDeApertura.ABIERTA);
        Categoria limpieza = crear("Limpieza", hogar.id(), EstadoDeApertura.ABIERTA);
        crear("Medicamentos", null, EstadoDeApertura.CERRADA);
        crear("Pirotecnia", null, EstadoDeApertura.PROHIBIDA);
        servicioDeAtributos.agregar(admin(), new SolicitudDeAtributo(hogar.id(), "Marca", NivelDeAtributo.PRODUCTO, null, null));
        servicioDeAtributos.agregar(admin(), new SolicitudDeAtributo(limpieza.id(), "Aroma", NivelDeAtributo.ARTICULO, null, null));
        consultasDeLectura = 0;
        int adminAntes = transaccionesDeAdmin;

        var arbol = consulta.publico();

        assertThat(arbol).hasSize(1);
        assertThat(arbol.getFirst().categoria().nombre().texto()).isEqualTo("Hogar");
        assertThat(arbol.getFirst().hijas().getFirst().heredados()).extracting(a -> a.nombre().texto()).containsExactly("Marca");
        assertThat(consultasDeLectura).as("categorias + atributos, sin consulta por categoria").isEqualTo(2);
        assertThat(transaccionesDeAdmin).as("leer no es administrar").isEqualTo(adminAntes);
    }

    @Test
    void una_categoria_que_no_existe_no_se_encuentra_para_el_admin() {
        assertThatThrownBy(() -> consulta.una(admin(), UUID.randomUUID())).isInstanceOf(CategoriaNoEncontrada.class);
        Categoria hogar = crear("Hogar", null, EstadoDeApertura.CERRADA);
        Categoria limpieza = crear("Limpieza", hogar.id(), EstadoDeApertura.ABIERTA);
        assertThat(consulta.una(admin(), hogar.id()).hijas()).hasSize(1);
        assertThat(consulta.una(admin(), limpieza.id()).categoria()).isEqualTo(limpieza);
    }
}
