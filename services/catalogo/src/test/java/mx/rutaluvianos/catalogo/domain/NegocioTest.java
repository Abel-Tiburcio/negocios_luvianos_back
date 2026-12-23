package mx.rutaluvianos.catalogo.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import mx.rutaluvianos.catalogo.domain.error.DatosDeNegocioIncompletos;
import mx.rutaluvianos.catalogo.domain.error.NegocioNoEditable;
import mx.rutaluvianos.catalogo.domain.error.TransicionDeNegocioInvalida;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeNegocio;
import mx.rutaluvianos.catalogo.domain.modelo.Negocio;
import mx.rutaluvianos.catalogo.domain.valor.CambiosDeNegocio;
import mx.rutaluvianos.catalogo.domain.valor.MotivoDeDecision;
import mx.rutaluvianos.catalogo.domain.valor.TramoDeHorario;

/** La máquina de estados del negocio (docs/87 N1, N7, N10, N11, N14 a N18, N23), sin base ni Spring. */
class NegocioTest {

    private static final Instant T0 = Instant.parse("2026-12-22T10:00:00Z");
    private static final Instant T1 = T0.plusSeconds(60);
    private static final UUID DUENO = UUID.randomUUID();
    private static final UUID CATEGORIA = UUID.randomUUID();
    private static final UUID OTRA_CATEGORIA = UUID.randomUUID();

    private static CambiosDeNegocio completos() {
        return CambiosDeNegocio.de("Abarrotes Doña Mary", "Todo para la casa", "+52 232 123 4567", CATEGORIA, null,
                "Calle Juárez 12, Centro", new BigDecimal("19.4326"), new BigDecimal("-99.1332"), null,
                List.of(TramoDeHorario.de("LUNES", "08:00", "20:00")));
    }

    private static Negocio borradorCompleto() {
        return Negocio.nuevo(UUID.randomUUID(), DUENO, completos(), UUID.randomUUID(), T0);
    }

    private static Negocio enRevision() {
        return borradorCompleto().solicitarRevision(T1);
    }

    private static Negocio activo() {
        return enRevision().aprobar(T1);
    }

    private static Negocio suspendido() {
        return activo().suspender(MotivoDeDecision.de("Quejas repetidas", "el motivo"), T1);
    }

    private static Negocio en(EstadoDeNegocio estado) {
        return switch (estado) {
            case BORRADOR -> borradorCompleto();
            case EN_REVISION -> enRevision();
            case ACTIVO -> activo();
            case SUSPENDIDO -> suspendido();
        };
    }

    @Test
    void n1_un_negocio_nuevo_es_borrador_y_de_quien_lo_crea() {
        Negocio n = borradorCompleto();
        assertThat(n.estado()).isEqualTo(EstadoDeNegocio.BORRADOR);
        assertThat(n.usuarioDuenoId()).isEqualTo(DUENO);
        assertThat(n.version()).isZero();
    }

    @Test
    void n3_dos_negocios_pueden_llamarse_igual() {
        Negocio a = borradorCompleto();
        Negocio b = borradorCompleto();
        assertThat(a.nombre()).isEqualTo(b.nombre());
        assertThat(a.id()).isNotEqualTo(b.id());
    }

    @Test
    void n7_un_borrador_incompleto_dice_que_falta() {
        Negocio vacio = Negocio.nuevo(UUID.randomUUID(), DUENO,
                CambiosDeNegocio.de("Solo nombre", null, null, null, null, null, null, null, null, null),
                UUID.randomUUID(), T0);
        assertThat(vacio.faltantes()).containsExactly("categoría", "domicilio con pin", "teléfono", "horario");
        assertThatThrownBy(() -> vacio.solicitarRevision(T1)).isInstanceOf(DatosDeNegocioIncompletos.class)
                .satisfies(e -> assertThat(((DatosDeNegocioIncompletos) e).faltan())
                        .containsExactly("categoría", "domicilio con pin", "teléfono", "horario"));
    }

    @Test
    void n7_cada_dato_faltante_se_nombra_solo() {
        Negocio sinTelefono = Negocio.nuevo(UUID.randomUUID(), DUENO, CambiosDeNegocio.de("X", null, null, CATEGORIA, null,
                "Calle 1", new BigDecimal("19.4"), new BigDecimal("-99.1"), null,
                List.of(TramoDeHorario.de("MARTES", "09:00", "18:00"))), UUID.randomUUID(), T0);
        assertThat(sinTelefono.faltantes()).containsExactly("teléfono");
    }

    @Test
    void n10_un_borrador_completo_pasa_a_revision_y_ya_no_se_edita() {
        Negocio revision = enRevision();
        assertThat(revision.estado()).isEqualTo(EstadoDeNegocio.EN_REVISION);
        CambiosDeNegocio otro = CambiosDeNegocio.de("Otro nombre", null, null, null, null, null, null, null, null, null);
        assertThatThrownBy(() -> revision.editar(otro, UUID.randomUUID(), T1)).isInstanceOf(NegocioNoEditable.class);
    }

    @Test
    void n11_aprobar_solo_desde_en_revision_y_queda_activo() {
        assertThat(enRevision().aprobar(T1).estado()).isEqualTo(EstadoDeNegocio.ACTIVO);
        assertThat(enRevision().aprobar(T1).estado().esPublico()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = EstadoDeNegocio.class, names = {"BORRADOR", "ACTIVO", "SUSPENDIDO"})
    void n17_aprobar_desde_cualquier_otro_estado_es_una_transicion_invalida(EstadoDeNegocio desde) {
        Negocio n = en(desde);
        assertThatThrownBy(() -> n.aprobar(T1)).isInstanceOf(TransicionDeNegocioInvalida.class);
        assertThat(n.estado()).isEqualTo(desde);
    }

    @Test
    void n17_borrador_a_activo_no_existe() {
        assertThat(EstadoDeNegocio.BORRADOR.puedePasarA(EstadoDeNegocio.ACTIVO)).isFalse();
    }

    @Test
    void n14_rechazar_vuelve_a_borrador_con_el_motivo_visible() {
        Negocio rechazado = enRevision().rechazar(MotivoDeDecision.de("La foto no se ve", "el motivo"), T1);
        assertThat(rechazado.estado()).isEqualTo(EstadoDeNegocio.BORRADOR);
        assertThat(rechazado.motivoRechazo()).isEqualTo("La foto no se ve");
    }

    @ParameterizedTest
    @EnumSource(value = EstadoDeNegocio.class, names = {"BORRADOR", "ACTIVO", "SUSPENDIDO"})
    void n17_rechazar_solo_se_puede_desde_en_revision(EstadoDeNegocio desde) {
        Negocio n = en(desde);
        assertThatThrownBy(() -> n.rechazar(MotivoDeDecision.de("x motivo", "el motivo"), T1))
                .isInstanceOf(TransicionDeNegocioInvalida.class);
    }

    @Test
    void n14_pedir_la_revision_de_nuevo_borra_el_motivo_del_rechazo() {
        Negocio rechazado = enRevision().rechazar(MotivoDeDecision.de("Falta algo", "el motivo"), T1);
        assertThat(rechazado.solicitarRevision(T1).motivoRechazo()).isNull();
    }

    @Test
    void n15_suspender_un_activo_lo_saca_de_lo_publico_y_guarda_el_motivo() {
        Negocio s = suspendido();
        assertThat(s.estado()).isEqualTo(EstadoDeNegocio.SUSPENDIDO);
        assertThat(s.estado().esPublico()).isFalse();
        assertThat(s.motivoSuspension()).isEqualTo("Quejas repetidas");
    }

    @ParameterizedTest
    @EnumSource(value = EstadoDeNegocio.class, names = {"BORRADOR", "EN_REVISION", "SUSPENDIDO"})
    void n17_suspender_solo_se_puede_desde_activo(EstadoDeNegocio desde) {
        Negocio n = en(desde);
        assertThatThrownBy(() -> n.suspender(MotivoDeDecision.de("x motivo", "el motivo"), T1))
                .isInstanceOf(TransicionDeNegocioInvalida.class);
    }

    @Test
    void n16_reactivar_un_suspendido_lo_deja_activo_sin_motivo() {
        Negocio r = suspendido().reactivar(T1);
        assertThat(r.estado()).isEqualTo(EstadoDeNegocio.ACTIVO);
        assertThat(r.motivoSuspension()).isNull();
    }

    @ParameterizedTest
    @EnumSource(value = EstadoDeNegocio.class, names = {"BORRADOR", "EN_REVISION", "ACTIVO"})
    void n17_reactivar_solo_se_puede_desde_suspendido(EstadoDeNegocio desde) {
        Negocio n = en(desde);
        assertThatThrownBy(() -> n.reactivar(T1)).isInstanceOf(TransicionDeNegocioInvalida.class);
    }

    @Test
    void n17_solicitar_revision_desde_otro_estado_es_409_aunque_este_incompleto() {
        assertThatThrownBy(() -> activo().solicitarRevision(T1)).isInstanceOf(TransicionDeNegocioInvalida.class);
        assertThatThrownBy(() -> suspendido().solicitarRevision(T1)).isInstanceOf(TransicionDeNegocioInvalida.class);
        assertThatThrownBy(() -> enRevision().solicitarRevision(T1)).isInstanceOf(TransicionDeNegocioInvalida.class);
    }

    @Test
    void un_suspendido_no_se_edita() {
        CambiosDeNegocio otro = CambiosDeNegocio.de("Otro", null, null, null, null, null, null, null, null, null);
        assertThatThrownBy(() -> suspendido().editar(otro, UUID.randomUUID(), T1)).isInstanceOf(NegocioNoEditable.class);
    }

    @Test
    void n5_un_borrador_se_edita_y_sigue_borrador() {
        Negocio editado = borradorCompleto().editar(
                CambiosDeNegocio.de("Nuevo nombre", null, "2321234568", null, null, null, null, null, null, null),
                UUID.randomUUID(), T1);
        assertThat(editado.nombre().texto()).isEqualTo("Nuevo nombre");
        assertThat(editado.telefono().numero()).isEqualTo("2321234568");
        assertThat(editado.estado()).isEqualTo(EstadoDeNegocio.BORRADOR);
    }

    @Test
    void n18_un_activo_que_cambia_domicilio_vuelve_a_revision() {
        Negocio n = activo().editar(CambiosDeNegocio.de(null, null, null, null, null, "Otra calle 5",
                new BigDecimal("19.5"), new BigDecimal("-99.2"), null, null), UUID.randomUUID(), T1);
        assertThat(n.estado()).isEqualTo(EstadoDeNegocio.EN_REVISION);
    }

    @Test
    void n18_un_activo_que_cambia_solo_el_pin_vuelve_a_revision() {
        Negocio n = activo().editar(CambiosDeNegocio.de(null, null, null, null, null, "Calle Juárez 12, Centro",
                new BigDecimal("19.5"), new BigDecimal("-99.2"), null, null), UUID.randomUUID(), T1);
        assertThat(n.estado()).isEqualTo(EstadoDeNegocio.EN_REVISION);
    }

    @Test
    void n18_un_activo_que_cambia_de_categoria_vuelve_a_revision() {
        Negocio n = activo().editar(CambiosDeNegocio.de(null, null, null, OTRA_CATEGORIA, null, null, null, null, null, null),
                UUID.randomUUID(), T1);
        assertThat(n.estado()).isEqualTo(EstadoDeNegocio.EN_REVISION);
    }

    @Test
    void n18_telefono_horario_nombre_y_descripcion_no_lo_devuelven_a_revision() {
        Negocio n = activo().editar(CambiosDeNegocio.de("Nombre nuevo", "Descripción nueva", "2329999999", null, null,
                null, null, null, null, List.of(TramoDeHorario.de("VIERNES", "10:00", "14:00"))), UUID.randomUUID(), T1);
        assertThat(n.estado()).isEqualTo(EstadoDeNegocio.ACTIVO);
    }

    @Test
    void n18_repetir_el_mismo_domicilio_y_la_misma_categoria_no_lo_devuelve_a_revision() {
        Negocio n = activo().editar(completos(), UUID.randomUUID(), T1);
        assertThat(n.estado()).isEqualTo(EstadoDeNegocio.ACTIVO);
    }

    @Test
    void editar_no_cambia_dueno_id_ni_version_ni_fecha_de_creacion() {
        Negocio antes = borradorCompleto();
        Negocio despues = antes.editar(CambiosDeNegocio.de("Otro", null, null, null, null, null, null, null, null, null),
                UUID.randomUUID(), T1);
        assertThat(despues.id()).isEqualTo(antes.id());
        assertThat(despues.usuarioDuenoId()).isEqualTo(antes.usuarioDuenoId());
        assertThat(despues.creadoEn()).isEqualTo(antes.creadoEn());
        assertThat(despues.version()).isEqualTo(antes.version());
    }

    @Test
    void la_descripcion_en_blanco_la_borra() {
        Negocio n = borradorCompleto().editar(
                CambiosDeNegocio.de(null, "   ", null, null, null, null, null, null, null, null), UUID.randomUUID(), T1);
        assertThat(n.descripcion()).isNull();
    }
}
