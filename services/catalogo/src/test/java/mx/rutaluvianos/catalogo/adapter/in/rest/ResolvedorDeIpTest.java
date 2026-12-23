package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

/** De dónde sale la IP de quien llama. */
class ResolvedorDeIpTest {

    private static MockHttpServletRequest peticion(String remota) {
        MockHttpServletRequest p = new MockHttpServletRequest();
        p.setRemoteAddr(remota);
        return p;
    }

    @Test
    @DisplayName("R5 [abuso]: sin proxy confiable X-Forwarded-For, Forwarded, X-Real-IP y CF-Connecting-IP se ignoran: cuenta la IP de la conexión")
    void r5_cabecerasIgnoradas() {
        MockHttpServletRequest p = peticion("203.0.113.9");
        p.addHeader("X-Forwarded-For", "1.2.3.4");
        p.addHeader("Forwarded", "for=5.6.7.8");
        p.addHeader("X-Real-IP", "9.9.9.9");
        p.addHeader("CF-Connecting-IP", "8.8.8.8");

        assertEquals("203.0.113.9", new ResolvedorDeIp(false).ipDe(p));
    }

    @Test
    @DisplayName("R5 [abuso]: ni con proxy confiable se lee X-Forwarded-For")
    void r5_nuncaXForwardedFor() {
        MockHttpServletRequest p = peticion("203.0.113.9");
        p.addHeader("X-Forwarded-For", "1.2.3.4");

        assertEquals("203.0.113.9", new ResolvedorDeIp(true).ipDe(p));
    }

    @Test
    @DisplayName("R6: con proxy confiable se cuenta la IP de CF-Connecting-IP, no la del túnel")
    void r6_cloudflare() {
        MockHttpServletRequest p = peticion("10.0.0.2");
        p.addHeader("CF-Connecting-IP", "198.51.100.7");

        assertEquals("198.51.100.7", new ResolvedorDeIp(true).ipDe(p));
    }

    @Test
    @DisplayName("R6 [abuso]: con proxy confiable una CF-Connecting-IP que no es una IP (texto, nombre, lista) se ignora")
    void r6_cabeceraBasuraSeIgnora() {
        for (String basura : new String[] {"no-es-ip", "1.2.3", "1.2.3.4, 5.6.7.8", "999.1.1.1", "", " ", "evil.com",
                "1.2.3.4\r\nX: y", "::g", "1:2:3:4:5:6:7:8:9"}) {
            MockHttpServletRequest p = peticion("10.0.0.2");
            p.addHeader("CF-Connecting-IP", basura);

            assertEquals("10.0.0.2", new ResolvedorDeIp(true).ipDe(p), "basura: [" + basura + "]");
        }
    }

    @Test
    @DisplayName("R6: las formas de escribir la misma IPv6 son una sola llave")
    void r6_ipv6Canonica() {
        MockHttpServletRequest a = peticion("0:0:0:0:0:0:0:1");
        MockHttpServletRequest b = peticion("::1");

        assertEquals(new ResolvedorDeIp(false).ipDe(a), new ResolvedorDeIp(false).ipDe(b));
        assertNull(ResolvedorDeIp.canonica(null));
    }

    @Test
    @DisplayName("H-09 [abuso]: la IP para auditar sale de la conexion aunque lleguen cabeceras falsas (bandera en false), y con true se usa la de Cloudflare")
    void ipParaAuditoria() {
        MockHttpServletRequest p = peticion("203.0.113.9");
        p.addHeader("X-Forwarded-For", "1.2.3.4");
        p.addHeader("CF-Connecting-IP", "8.8.8.8");
        p.addHeader("X-Real-IP", "9.9.9.9");
        assertEquals("203.0.113.9", new ResolvedorDeIp(false).ipParaAuditoria(p));
        assertEquals("8.8.8.8", new ResolvedorDeIp(true).ipParaAuditoria(p));

        MockHttpServletRequest sinCf = peticion("203.0.113.9");
        sinCf.addHeader("X-Forwarded-For", "1.2.3.4");
        assertEquals("203.0.113.9", new ResolvedorDeIp(true).ipParaAuditoria(sinCf));
    }

    @Test
    @DisplayName("H-09: una IPv6 con zona se audita sin la zona; una conexion sin forma de IP no se audita (null)")
    void ipParaAuditoriaSinZonaNiBasura() {
        assertEquals("fe80:0:0:0:0:0:0:1", new ResolvedorDeIp(false).ipParaAuditoria(peticion("fe80::1%eth0")));
        assertNull(new ResolvedorDeIp(false).ipParaAuditoria(peticion("no-es-ip")));
        assertNull(new ResolvedorDeIp(false).ipParaAuditoria(peticion(null)));
    }
}
