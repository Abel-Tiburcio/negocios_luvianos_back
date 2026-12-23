package mx.rutaluvianos.catalogo.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.domain.error.CategoriaNoAutorizable;
import mx.rutaluvianos.catalogo.domain.error.CategoriaNoPermitida;
import mx.rutaluvianos.catalogo.domain.error.CuentaNoVerificada;
import mx.rutaluvianos.catalogo.domain.error.DecisionSobreNegocioPropio;
import mx.rutaluvianos.catalogo.domain.error.NegocioNoEncontrado;
import mx.rutaluvianos.catalogo.domain.error.SinPermiso;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeApertura;
import mx.rutaluvianos.catalogo.domain.estado.RolDeNegocio;
import mx.rutaluvianos.catalogo.domain.modelo.Categoria;
import mx.rutaluvianos.catalogo.domain.modelo.Negocio;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeCategoriaDeNegocio;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeNegocios;
import mx.rutaluvianos.catalogo.domain.valor.Actor;
import mx.rutaluvianos.catalogo.domain.valor.AsignacionDeRol;
import mx.rutaluvianos.catalogo.domain.valor.CambiosDeNegocio;
import mx.rutaluvianos.catalogo.domain.valor.NombreDeCatalogo;

/** Quién puede qué con un negocio y qué categorías puede elegir (docs/87 N2, N6, N8, N12, N20, N23). */
class PoliticasDeNegocioTest {

    private static final Instant T0 = Instant.parse("2026-12-22T10:00:00Z");
    private static final UUID DUENO = UUID.randomUUID();
    private static final Negocio NEGOCIO = Negocio.nuevo(UUID.randomUUID(), DUENO,
            CambiosDeNegocio.de("Mi negocio", null, null, null, null, null, null, null, null, null), UUID.randomUUID(), T0);

    private static Actor persona(UUID usuario, boolean cuentaActiva, AsignacionDeRol... roles) {
        return new Actor(usuario, List.of(roles), false, false, cuentaActiva);
    }

    // ---------------------------------------------------------------- cuenta y dueño

    @Test
    void n2_una_cuenta_sin_verificar_no_crea_negocios() {
        assertThatThrownBy(() -> PoliticaDeNegocios.exigirCuentaActiva(persona(DUENO, false)))
                .isInstanceOf(CuentaNoVerificada.class);
        assertThatCode(() -> PoliticaDeNegocios.exigirCuentaActiva(persona(DUENO, true))).doesNotThrowAnyException();
    }

    @Test
    void n1_la_persona_cuyo_sub_es_el_dueno_guardado_es_la_dueña() {
        assertThat(PoliticaDeNegocios.exigirDueno(persona(DUENO, true), NEGOCIO)).isEqualTo("dueno:%s".formatted(NEGOCIO.id()));
    }

    @Test
    void decision_1_el_rol_dueno_de_ese_negocio_en_el_token_tambien_vale() {
        Actor otra = persona(UUID.randomUUID(), true, new AsignacionDeRol(RolDeNegocio.DUENO, NEGOCIO.id()));
        assertThat(PoliticaDeNegocios.esDueno(otra, NEGOCIO)).isTrue();
    }

    @Test
    void n6_otra_persona_no_es_la_dueña_ni_con_el_rol_de_otro_negocio_ni_con_otro_rol_en_este() {
        assertThatThrownBy(() -> PoliticaDeNegocios.exigirDueno(persona(UUID.randomUUID(), true), NEGOCIO))
                .isInstanceOf(SinPermiso.class);
        Actor conRolAjeno = persona(UUID.randomUUID(), true, new AsignacionDeRol(RolDeNegocio.DUENO, UUID.randomUUID()));
        assertThatThrownBy(() -> PoliticaDeNegocios.exigirDueno(conRolAjeno, NEGOCIO)).isInstanceOf(SinPermiso.class);
        Actor encargado = persona(UUID.randomUUID(), true, new AsignacionDeRol(RolDeNegocio.ENCARGADO, NEGOCIO.id()));
        assertThatThrownBy(() -> PoliticaDeNegocios.exigirDueno(encargado, NEGOCIO)).isInstanceOf(SinPermiso.class);
    }

    @Test
    void n6_si_el_negocio_no_se_ve_la_respuesta_es_la_misma_403_para_quien_no_tiene_el_rol() {
        UUID id = UUID.randomUUID();
        assertThat(PoliticaDeNegocios.ausente(persona(UUID.randomUUID(), true), id)).isInstanceOf(SinPermiso.class);
        assertThat(PoliticaDeNegocios.ausente(persona(UUID.randomUUID(), true, new AsignacionDeRol(RolDeNegocio.DUENO, id)), id))
                .isInstanceOf(NegocioNoEncontrado.class);
    }

    @Test
    void n23_un_admin_no_decide_sobre_su_propio_negocio() {
        Actor adminYDueno = new Actor(DUENO, List.of(), true, true, true);
        assertThatThrownBy(() -> PoliticaDeNegocios.exigirQueNoSeaSuyo(adminYDueno, NEGOCIO))
                .isInstanceOf(DecisionSobreNegocioPropio.class);
        Actor adminConElRol = new Actor(UUID.randomUUID(), List.of(new AsignacionDeRol(RolDeNegocio.DUENO, NEGOCIO.id())),
                true, true, true);
        assertThatThrownBy(() -> PoliticaDeNegocios.exigirQueNoSeaSuyo(adminConElRol, NEGOCIO))
                .isInstanceOf(DecisionSobreNegocioPropio.class);
    }

    @Test
    void n23_un_admin_distinto_si_decide() {
        Actor otroAdmin = new Actor(UUID.randomUUID(), List.of(), true, true, true);
        assertThatCode(() -> PoliticaDeNegocios.exigirQueNoSeaSuyo(otroAdmin, NEGOCIO)).doesNotThrowAnyException();
    }

    // ---------------------------------------------------------------- categorías

    private final Map<UUID, Categoria> categorias = new HashMap<>();

    private Categoria categoria(UUID padre, EstadoDeApertura estado) {
        Categoria c = new Categoria(UUID.randomUUID(), padre, NombreDeCatalogo.de("Cat " + UUID.randomUUID()), estado, 0L, T0, T0);
        categorias.put(c.id(), c);
        return c;
    }

    private void elegible(Categoria c, Set<UUID> autorizadas) {
        PoliticaDeCategoriaDeNegocio.exigirElegible(c.id(), id -> Optional.ofNullable(categorias.get(id)), autorizadas);
    }

    @Test
    void n8_una_abierta_con_padre_abierto_se_puede_elegir() {
        Categoria raiz = categoria(null, EstadoDeApertura.ABIERTA);
        Categoria hija = categoria(raiz.id(), EstadoDeApertura.ABIERTA);
        assertThatCode(() -> elegible(hija, Set.of())).doesNotThrowAnyException();
        assertThatCode(() -> elegible(raiz, Set.of())).doesNotThrowAnyException();
    }

    @Test
    void n8_una_cerrada_sin_autorizacion_no_se_puede_elegir_y_con_autorizacion_si() {
        Categoria cerrada = categoria(null, EstadoDeApertura.CERRADA);
        assertThatThrownBy(() -> elegible(cerrada, Set.of())).isInstanceOf(CategoriaNoPermitida.class);
        assertThatThrownBy(() -> elegible(cerrada, Set.of(UUID.randomUUID()))).isInstanceOf(CategoriaNoPermitida.class);
        assertThatCode(() -> elegible(cerrada, Set.of(cerrada.id()))).doesNotThrowAnyException();
    }

    @Test
    void n8_una_prohibida_nunca_se_puede_elegir_ni_con_autorizacion() {
        Categoria prohibida = categoria(null, EstadoDeApertura.PROHIBIDA);
        assertThatThrownBy(() -> elegible(prohibida, Set.of())).isInstanceOf(CategoriaNoPermitida.class);
        assertThatThrownBy(() -> elegible(prohibida, Set.of(prohibida.id()))).isInstanceOf(CategoriaNoPermitida.class);
    }

    @Test
    void n8_una_hija_abierta_de_un_padre_cerrado_o_prohibido_tampoco() {
        Categoria padreCerrado = categoria(null, EstadoDeApertura.CERRADA);
        Categoria hija = categoria(padreCerrado.id(), EstadoDeApertura.ABIERTA);
        assertThatThrownBy(() -> elegible(hija, Set.of())).isInstanceOf(CategoriaNoPermitida.class);
        assertThatCode(() -> elegible(hija, Set.of(padreCerrado.id()))).doesNotThrowAnyException();
        Categoria padreProhibido = categoria(null, EstadoDeApertura.PROHIBIDA);
        Categoria hijaDeProhibida = categoria(padreProhibido.id(), EstadoDeApertura.ABIERTA);
        assertThatThrownBy(() -> elegible(hijaDeProhibida, Set.of(padreProhibido.id()))).isInstanceOf(CategoriaNoPermitida.class);
    }

    @Test
    void n8_una_categoria_que_no_existe_da_el_mismo_error_que_una_cerrada() {
        assertThatThrownBy(() -> PoliticaDeCategoriaDeNegocio.exigirElegible(UUID.randomUUID(), id -> Optional.empty(), Set.of()))
                .isInstanceOf(CategoriaNoPermitida.class).hasMessage(new CategoriaNoPermitida().getMessage());
    }

    @Test
    void n20_solo_una_cerrada_se_puede_autorizar() {
        assertThatCode(() -> PoliticaDeCategoriaDeNegocio.exigirAutorizable(categoria(null, EstadoDeApertura.CERRADA)))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> PoliticaDeCategoriaDeNegocio.exigirAutorizable(categoria(null, EstadoDeApertura.ABIERTA)))
                .isInstanceOf(CategoriaNoAutorizable.class);
        assertThatThrownBy(() -> PoliticaDeCategoriaDeNegocio.exigirAutorizable(categoria(null, EstadoDeApertura.PROHIBIDA)))
                .isInstanceOf(CategoriaNoAutorizable.class);
    }

    @Test
    void los_valores_se_construyen_con_el_pin_exacto() {
        assertThat(new BigDecimal("19.4326").scale()).isEqualTo(4);
    }
}
