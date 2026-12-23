package mx.rutaluvianos.catalogo.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import mx.rutaluvianos.catalogo.domain.error.NombreDeCatalogoInvalido;
import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;
import mx.rutaluvianos.catalogo.domain.valor.CambiosDeNegocio;
import mx.rutaluvianos.catalogo.domain.valor.DireccionDelLocal;
import mx.rutaluvianos.catalogo.domain.valor.Horario;
import mx.rutaluvianos.catalogo.domain.valor.MotivoDeDecision;
import mx.rutaluvianos.catalogo.domain.valor.NombreDeNegocio;
import mx.rutaluvianos.catalogo.domain.valor.Pin;
import mx.rutaluvianos.catalogo.domain.valor.Telefono;
import mx.rutaluvianos.catalogo.domain.valor.TramoDeHorario;

/** Lo que el dominio acepta y rechaza de un negocio (docs/87 N4, N8, N9, N14, N15, N20). */
class ValoresDeNegocioTest {

    // ---------------------------------------------------------------- N4 nombre

    @Test
    void n4_un_nombre_normal_se_acepta_con_acentos_y_se_recorta() {
        assertThat(NombreDeNegocio.de("  Abarrotes Doña Mary  ").texto()).isEqualTo("Abarrotes Doña Mary");
    }

    @Test
    void n4_el_nombre_de_120_se_acepta_y_el_de_121_no() {
        assertThat(NombreDeNegocio.de("a".repeat(120)).texto()).hasSize(120);
        assertThatThrownBy(() -> NombreDeNegocio.de("a".repeat(121))).isInstanceOf(NombreDeCatalogoInvalido.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "con\u0000nul", "con\ttab", "con\nsalto", "cero\u200Bancho", "bidi\u202Eoculto",
            "\uFEFFbom", "ctrl\u0085nel"})
    void n4_nombres_vacios_con_nul_control_o_invisibles_se_rechazan(String crudo) {
        assertThatThrownBy(() -> NombreDeNegocio.de(crudo)).isInstanceOf(NombreDeCatalogoInvalido.class);
    }

    @Test
    void n4_un_nombre_nulo_se_rechaza() {
        assertThatThrownBy(() -> NombreDeNegocio.de(null)).isInstanceOf(NombreDeCatalogoInvalido.class);
    }

    @Test
    void n4_el_mensaje_de_error_no_repite_lo_que_mando_la_persona() {
        assertThatThrownBy(() -> NombreDeNegocio.de("secreto\u0000raro"))
                .hasMessageNotContaining("secreto").hasMessageNotContaining("raro");
    }

    // ---------------------------------------------------------------- teléfono

    @ParameterizedTest
    @CsvSource({"2321234567,2321234567", "+52 232 123 4567,+522321234567", "(232) 123-4567,2321234567",
            "232.123.4567,2321234567"})
    void el_telefono_se_normaliza_a_digitos(String crudo, String esperado) {
        assertThat(Telefono.de(crudo).numero()).isEqualTo(esperado);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "abc", "12345", "123456789", "+123456789", "1234567890123456", "+1234567890123456", "232123456a", "232\u0000123456", "++5212345678901",
            "232 123 456 7 +"})
    void un_telefono_que_no_es_de_10_a_15_digitos_se_rechaza(String crudo) {
        assertThatThrownBy(() -> Telefono.de(crudo)).isInstanceOf(SolicitudDeCatalogoInvalida.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1234567890", "+1234567890", "123456789012345", "+123456789012345"})
    void la_frontera_del_telefono_10_y_15_digitos_se_acepta(String crudo) {
        assertThat(Telefono.de(crudo).numero()).isEqualTo(crudo);
    }

    @Test
    void el_telefono_enmascarado_deja_exactamente_los_ultimos_cuatro_digitos() {
        assertThat(Telefono.de("2321234567").enmascarado()).isEqualTo("******4567");
        assertThat(Telefono.de("+522321234567").enmascarado()).isEqualTo("******4567");
        assertThat(Telefono.de("123456789012345").enmascarado()).isEqualTo("******2345");
    }

    // ---------------------------------------------------------------- N9 pin

    @Test
    void n9_un_pin_de_mexico_se_acepta_con_seis_decimales() {
        Pin pin = Pin.de(new BigDecimal("19.4326"), new BigDecimal("-99.1332"));
        assertThat(pin.lat()).isEqualByComparingTo("19.432600");
        assertThat(pin.lat().scale()).isEqualTo(6);
    }

    @ParameterizedTest
    @CsvSource({"91,-99", "-91,-99", "19,181", "19,-181", "40.7128,-74.0060", "0,0", "48.85,2.35", "-33.4,-70.6",
            "14.4,-99", "32.8,-99", "19,-118.6", "19,-86.6"})
    void n9_un_pin_fuera_de_mexico_o_de_rango_se_rechaza(String lat, String lng) {
        assertThatThrownBy(() -> Pin.de(new BigDecimal(lat), new BigDecimal(lng)))
                .isInstanceOf(SolicitudDeCatalogoInvalida.class);
    }

    @Test
    void un_pin_acepta_hasta_seis_decimales_y_rechaza_mas() {
        assertThat(Pin.de(new BigDecimal("19.123456"), new BigDecimal("-99.123456")).lat()).isEqualByComparingTo("19.123456");
        assertThatThrownBy(() -> Pin.de(new BigDecimal("19.1234567"), new BigDecimal("-99.1")))
                .isInstanceOf(SolicitudDeCatalogoInvalida.class);
        assertThatThrownBy(() -> Pin.de(new BigDecimal("19.1"), new BigDecimal("-99.1234567")))
                .isInstanceOf(SolicitudDeCatalogoInvalida.class);
        String cuarentaDecimales = "19." + "1".repeat(40);
        assertThatThrownBy(() -> Pin.de(new BigDecimal(cuarentaDecimales), new BigDecimal("-99.1")))
                .isInstanceOf(SolicitudDeCatalogoInvalida.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1e999999999", "-1e999999999", "1e-999999999", "1E+400", "123456789012345678901234567890.5"})
    void n9_exponentes_o_escalas_absurdas_se_rechazan_sin_gastar_memoria(String absurdo) {
        BigDecimal valor = new BigDecimal(absurdo);
        assertThatThrownBy(() -> Pin.de(valor, new BigDecimal("-99.1")))
                .isInstanceOf(SolicitudDeCatalogoInvalida.class);
        assertThatThrownBy(() -> Pin.de(new BigDecimal("19.4"), valor)).isInstanceOf(SolicitudDeCatalogoInvalida.class);
    }

    @Test
    void n9_un_pin_sin_una_de_las_coordenadas_se_rechaza() {
        assertThatThrownBy(() -> Pin.de(null, new BigDecimal("-99"))).isInstanceOf(SolicitudDeCatalogoInvalida.class);
        assertThatThrownBy(() -> Pin.de(new BigDecimal("19"), null)).isInstanceOf(SolicitudDeCatalogoInvalida.class);
    }

    @Test
    void el_domicilio_viaja_entero_direccion_y_pin_juntos() {
        assertThatThrownBy(() -> CambiosDeNegocio.de(null, null, null, null, null, "Calle 1", null, null, null, null))
                .isInstanceOf(SolicitudDeCatalogoInvalida.class);
        assertThatThrownBy(() -> CambiosDeNegocio.de(null, null, null, null, null, null, new BigDecimal("19"),
                new BigDecimal("-99"), null, null)).isInstanceOf(SolicitudDeCatalogoInvalida.class);
    }

    @Test
    void la_direccion_tiene_tope_y_no_admite_caracteres_raros() {
        assertThat(DireccionDelLocal.de("a".repeat(300)).texto()).hasSize(300);
        assertThatThrownBy(() -> DireccionDelLocal.de("a".repeat(301))).isInstanceOf(SolicitudDeCatalogoInvalida.class);
        assertThatThrownBy(() -> DireccionDelLocal.de("calle\u0000 1")).isInstanceOf(SolicitudDeCatalogoInvalida.class);
        assertThatThrownBy(() -> DireccionDelLocal.de("  ")).isInstanceOf(SolicitudDeCatalogoInvalida.class);
    }

    // ---------------------------------------------------------------- horario

    @Test
    void un_horario_normal_se_acepta_y_se_ordena() {
        Horario horario = new Horario(List.of(TramoDeHorario.de("MARTES", "09:00", "14:00"),
                TramoDeHorario.de("LUNES", "16:00", "20:00"), TramoDeHorario.de("LUNES", "08:00", "13:00")));
        assertThat(horario.tramos()).extracting(t -> t.dia().name() + t.abre()).containsExactly("LUNES08:00",
                "LUNES16:00", "MARTES09:00");
    }

    @ParameterizedTest
    @CsvSource({"LUNES,20:00,08:00", "LUNES,08:00,08:00", "LUNES,24:00,25:00", "LUNES,8:00,9:00", "LUNES,08:60,09:00",
            "FERIADO,08:00,09:00", "lunes,08:00,09:00", "LUNES,abc,09:00"})
    void un_tramo_invertido_vacio_o_con_formato_malo_se_rechaza(String dia, String abre, String cierra) {
        assertThatThrownBy(() -> TramoDeHorario.de(dia, abre, cierra)).isInstanceOf(SolicitudDeCatalogoInvalida.class);
    }

    @Test
    void tramos_que_se_encimen_el_mismo_dia_se_rechazan() {
        assertThatThrownBy(() -> new Horario(List.of(TramoDeHorario.de("LUNES", "08:00", "14:00"),
                TramoDeHorario.de("LUNES", "13:00", "20:00")))).isInstanceOf(SolicitudDeCatalogoInvalida.class);
    }

    @Test
    void un_horario_vacio_o_con_demasiados_tramos_se_rechaza() {
        assertThatThrownBy(() -> new Horario(List.of())).isInstanceOf(SolicitudDeCatalogoInvalida.class);
        List<TramoDeHorario> mucho = new ArrayList<>();
        for (int i = 0; i < Horario.MAXIMO_DE_TRAMOS + 1; i++) {
            mucho.add(TramoDeHorario.de("LUNES", "%02d:00".formatted(i % 24), "%02d:30".formatted(i % 24)));
        }
        assertThatThrownBy(() -> new Horario(mucho)).isInstanceOf(SolicitudDeCatalogoInvalida.class);
    }

    /** Hasta 29 tramos que NO se encimen: cuatro por día de LUNES a DOMINGO (los 28) y uno más el lunes por la noche. */
    private static List<TramoDeHorario> tramosSinEncimarse(int cuantos) {
        String[] dias = {"LUNES", "MARTES", "MIERCOLES", "JUEVES", "VIERNES", "SABADO", "DOMINGO"};
        List<TramoDeHorario> tramos = new ArrayList<>();
        for (int i = 0; i < cuantos; i++) {
            if (i < 28) {
                int hora = (i % 4) * 5;
                tramos.add(TramoDeHorario.de(dias[i / 4], "%02d:00".formatted(hora), "%02d:00".formatted(hora + 1)));
            } else {
                tramos.add(TramoDeHorario.de("LUNES", "20:00", "21:00"));
            }
        }
        return tramos;
    }

    @Test
    void el_tope_del_horario_es_exactamente_28_tramos_en_el_dominio() {
        assertThat(Horario.MAXIMO_DE_TRAMOS).isEqualTo(28);
        assertThat(new Horario(tramosSinEncimarse(28)).tramos()).hasSize(28);
        List<TramoDeHorario> veintinueve = tramosSinEncimarse(29);
        assertThatThrownBy(() -> new Horario(veintinueve)).isInstanceOf(SolicitudDeCatalogoInvalida.class)
                .hasMessageContaining("28");
    }

    // ---------------------------------------------------------------- motivos y evidencias

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "\t"})
    void n14_n15_n20_un_motivo_o_evidencia_vacios_se_rechazan(String crudo) {
        assertThatThrownBy(() -> MotivoDeDecision.de(crudo, "el motivo")).isInstanceOf(SolicitudDeCatalogoInvalida.class);
        assertThatThrownBy(() -> MotivoDeDecision.de(crudo, "la evidencia")).isInstanceOf(SolicitudDeCatalogoInvalida.class);
    }

    @Test
    void n14_un_motivo_nulo_se_rechaza() {
        assertThatThrownBy(() -> MotivoDeDecision.de(null, "el motivo")).isInstanceOf(SolicitudDeCatalogoInvalida.class);
    }

    @Test
    void un_motivo_tiene_tope_de_500_y_una_sola_linea() {
        assertThat(MotivoDeDecision.de("a".repeat(500), "el motivo").texto()).hasSize(500);
        assertThatThrownBy(() -> MotivoDeDecision.de("a".repeat(501), "el motivo"))
                .isInstanceOf(SolicitudDeCatalogoInvalida.class);
        assertThatThrownBy(() -> MotivoDeDecision.de("uno\ndos", "el motivo")).isInstanceOf(SolicitudDeCatalogoInvalida.class);
        assertThatThrownBy(() -> MotivoDeDecision.de("raro\u0000", "el motivo")).isInstanceOf(SolicitudDeCatalogoInvalida.class);
    }

    @Test
    void el_error_de_un_motivo_no_repite_lo_que_mando_la_persona() {
        assertThatThrownBy(() -> MotivoDeDecision.de("clave-secreta\u0000", "el motivo"))
                .hasMessageNotContaining("clave-secreta");
    }

    // ---------------------------------------------------------------- cambios

    @Test
    void una_descripcion_con_nul_o_demasiado_larga_se_rechaza() {
        assertThatThrownBy(() -> CambiosDeNegocio.de(null, "hola\u0000", null, null, null, null, null, null, null, null))
                .isInstanceOf(SolicitudDeCatalogoInvalida.class);
        assertThatThrownBy(() -> CambiosDeNegocio.de(null, "a".repeat(2001), null, null, null, null, null, null, null, null))
                .isInstanceOf(SolicitudDeCatalogoInvalida.class);
        assertThat(CambiosDeNegocio.de(null, "linea 1\nlinea 2", null, null, null, null, null, null, null, null).descripcion())
                .isEqualTo("linea 1\nlinea 2");
    }

    @Test
    void unos_cambios_sin_nada_estan_vacios() {
        assertThat(CambiosDeNegocio.de(null, null, null, null, null, null, null, null, null, null).estaVacio()).isTrue();
        assertThat(CambiosDeNegocio.de(null, null, null, UUID.randomUUID(), null, null, null, null, null, null).estaVacio())
                .isFalse();
    }
}
