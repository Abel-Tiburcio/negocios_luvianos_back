package mx.rutaluvianos.catalogo.domain.politica;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Nada con forma de secreto entra a la auditoría (claves, textos con forma de JWT, Bearer o hash). */
class SaneadorDeDatosAuditadosTest {

    private static final String JWT = "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiIxMjMifQ.c2lnbmF0dXJh";

    @Test
    void tapa_por_completo_el_valor_de_toda_clave_que_huele_a_secreto() {
        for (String clave : new String[] {"contrasena", "password", "Password", "token", "refreshToken", "refresh_token",
                "codigo_de_recuperacion", "codigoDeRecuperacion", "Código-De-Recuperación", "hash", "authorization", "apiKey",
                "api_key", "private_key", "secret", "clave", "llave", "totp", "pin", "user_pin", "cvv", "otp", "tarjeta",
                "numero_de_tarjeta", "segundo_paso", "cookie", "signature", "semilla", "passphrase", "contraseña"}) {
            Map<String, Object> saneado = SaneadorDeDatosAuditados.sanear(Map.of(clave, "valor-secreto-123"));
            assertThat(saneado).as(clave).containsEntry(clave, SaneadorDeDatosAuditados.OCULTO);
            assertThat(saneado.toString()).doesNotContain("valor-secreto-123");
        }
    }

    @Test
    void no_tapa_claves_inocentes_que_solo_se_parecen() {
        Map<String, Object> saneado = SaneadorDeDatosAuditados.sanear(
                Map.of("nombre", "Tortillas", "campin", "x", "spinner", "y", "monkey", "z", "confirmar", "si", "estado", "BORRADOR"));
        assertThat(saneado).containsEntry("nombre", "Tortillas").containsEntry("campin", "x").containsEntry("spinner", "y")
                .containsEntry("monkey", "z").containsEntry("confirmar", "si").containsEntry("estado", "BORRADOR");
    }

    @Test
    void tapa_textos_con_forma_de_jwt_bearer_cabecera_pem_hash_o_asignacion_aunque_vengan_bajo_una_clave_inocente() {
        for (String texto : new String[] {JWT, "usa %s ahi".formatted(JWT), "Bearer abc.def.ghi", "bearer    xyz", "Authorization: x",
                "-----BEGIN PRIVATE KEY-----", "-----BEGIN CERTIFICATE-----", "$argon2id$v=19$m=65536", "$2a$10$abcdefghij",
                "$pbkdf2-sha256$29000$x", "$scrypt$ln=16", "password=hunter2", "contrasena: hunter2", "token = abc", "clave=abc",
                "api_key=zzz"}) {
            Map<String, Object> saneado = SaneadorDeDatosAuditados.sanear(Map.of("nota", texto));
            assertThat(saneado).as(texto).containsEntry("nota", SaneadorDeDatosAuditados.OCULTO);
        }
        assertThat(SaneadorDeDatosAuditados.sanear(Map.of("nota", "Un producto normal"))).containsEntry("nota", "Un producto normal");
    }

    @Test
    void recorre_mapas_y_listas_anidados_y_devuelve_copias_inmutables() {
        Map<String, Object> interno = new LinkedHashMap<>();
        interno.put("password", "x");
        interno.put("ok", "y");
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("lista", List.of("normal", JWT, interno));
        datos.put("n", 5);
        datos.put("b", true);
        datos.put("nulo", null);
        Map<String, Object> saneado = SaneadorDeDatosAuditados.sanear(datos);
        assertThat(saneado.get("lista").toString()).contains("normal", SaneadorDeDatosAuditados.OCULTO).doesNotContain(JWT).doesNotContain("=x");
        assertThat(saneado).containsEntry("n", 5).containsEntry("b", true).containsEntry("nulo", null);
        assertThatThrownBy(() -> saneado.put("otra", "cosa")).isInstanceOf(UnsupportedOperationException.class);
        assertThat(SaneadorDeDatosAuditados.sanear(null)).isNull();
    }

    @Test
    void rechaza_tipos_que_no_caben_en_json_claves_que_no_son_texto_y_estructuras_demasiado_hondas() {
        assertThatThrownBy(() -> SaneadorDeDatosAuditados.sanear(Map.of("fecha", new java.util.Date())))
                .isInstanceOf(IllegalArgumentException.class);
        Map<Object, Object> clavesRaras = new LinkedHashMap<>();
        clavesRaras.put(1, "x");
        assertThatThrownBy(() -> SaneadorDeDatosAuditados.sanear((Map) clavesRaras)).isInstanceOf(IllegalArgumentException.class);
        Map<String, Object> hondo = new LinkedHashMap<>();
        Map<String, Object> actual = hondo;
        for (int i = 0; i < 20; i++) {
            Map<String, Object> siguiente = new LinkedHashMap<>();
            actual.put("n", siguiente);
            actual = siguiente;
        }
        assertThatThrownBy(() -> SaneadorDeDatosAuditados.sanear(hondo)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void sanearTexto_oculta_lo_que_tiene_forma_de_secreto_y_deja_pasar_lo_normal() {
        assertThat(SaneadorDeDatosAuditados.sanearTexto(JWT)).isEqualTo(SaneadorDeDatosAuditados.OCULTO);
        assertThat(SaneadorDeDatosAuditados.sanearTexto("Bearer abc")).isEqualTo(SaneadorDeDatosAuditados.OCULTO);
        assertThat(SaneadorDeDatosAuditados.sanearTexto("$argon2id$v=19$x")).isEqualTo(SaneadorDeDatosAuditados.OCULTO);
        assertThat(SaneadorDeDatosAuditados.sanearTexto("Mozilla/5.0 (X11; Linux x86_64)")).isEqualTo("Mozilla/5.0 (X11; Linux x86_64)");
        assertThat(SaneadorDeDatosAuditados.sanearTexto(null)).isNull();
    }
}
