package mx.rutaluvianos.catalogo.domain.valor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.domain.estado.OrigenDeAuditoria;
import mx.rutaluvianos.catalogo.domain.estado.ResultadoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.politica.SaneadorDeDatosAuditados;

class EventoDeAuditoriaTest {

    private static final Instant AHORA = Instant.parse("2026-12-22T10:00:00Z");
    private static final String JWT = "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiIxMjMifQ.c2lnbmF0dXJh";

    private static EventoDeAuditoria con(String ip, String agente) {
        return EventoDeAuditoria.nuevo("ACCION", "entidad", ResultadoDeAuditoria.OK, OrigenDeAuditoria.WEB, AHORA).desde(ip, agente);
    }

    @Test
    void el_user_agent_con_forma_de_secreto_se_oculta_completo_y_sin_dejar_pedazos() {
        for (String agente : new String[] {JWT, "Mozilla/5.0 %s".formatted(JWT), "Bearer abc123", "Authorization: Basic Zm9v",
                "$argon2id$v=19$m=65536$sal$hash", "password=hunter2"}) {
            assertThat(con("10.0.0.1", agente).userAgent()).as(agente).isEqualTo(SaneadorDeDatosAuditados.OCULTO);
        }
    }

    @Test
    void un_token_al_principio_de_un_user_agent_larguisimo_se_oculta_antes_de_recortar() {
        String agente = "%s %s".formatted(JWT, "x".repeat(2000));
        assertThat(con(null, agente).userAgent()).isEqualTo(SaneadorDeDatosAuditados.OCULTO);
        String tokenAlFinal = "%s %s".formatted("y".repeat(600), JWT);
        assertThat(con(null, tokenAlFinal).userAgent()).as("el token completo se detecto antes de recortar").isEqualTo(SaneadorDeDatosAuditados.OCULTO);
    }

    @Test
    void el_user_agent_normal_se_recorta_al_maximo_y_se_limpia_de_espacios() {
        assertThat(con(null, "  Mozilla/5.0  ").userAgent()).isEqualTo("Mozilla/5.0");
        assertThat(con(null, "a".repeat(5000)).userAgent()).hasSize(EventoDeAuditoria.LARGO_MAXIMO_USER_AGENT);
        assertThat(con(null, "   ").userAgent()).isNull();
        assertThat(con(null, null).userAgent()).isNull();
    }

    @Test
    void la_ip_solo_acepta_forma_de_direccion() {
        assertThat(con("203.0.113.9", null).ip()).isEqualTo("203.0.113.9");
        assertThat(con("::1", null).ip()).isEqualTo("::1");
        assertThat(con(null, null).ip()).isNull();
        for (String mala : new String[] {"no-es-ip", "1.2.3.4; drop", "fe80::1%eth0", "x".repeat(60)}) {
            assertThatThrownBy(() -> con(mala, null)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void los_datos_pasan_por_el_saneador() {
        EventoDeAuditoria e = con(null, null).conDatos(Map.of("password", "x"), Map.of("token", JWT, "nombre", "ok"));
        assertThat(e.datosAntes()).containsEntry("password", SaneadorDeDatosAuditados.OCULTO);
        assertThat(e.datosDespues()).containsEntry("token", SaneadorDeDatosAuditados.OCULTO).containsEntry("nombre", "ok");
    }
}
