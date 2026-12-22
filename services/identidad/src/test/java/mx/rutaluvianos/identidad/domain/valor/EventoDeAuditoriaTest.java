package mx.rutaluvianos.identidad.domain.valor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.estado.OrigenDeAuditoria;
import mx.rutaluvianos.identidad.domain.estado.ResultadoDeAuditoria;

/**
 * U4 de docs/83 §1: «una fila de auditoria no contiene contrasenas, tokens ni codigos, ni en claro
 * ni a medias». Escrita desde esa frase: cada prueba mete un secreto por una puerta distinta y
 * exige que no aparezca NI UN PEDAZO en ninguna parte del evento.
 */
class EventoDeAuditoriaTest {

    private static final Instant AHORA = Instant.parse("2026-12-22T10:00:00Z");

    private static EventoDeAuditoria base() {
        return EventoDeAuditoria.nuevo("CAMBIAR_DATO", "usuario", ResultadoDeAuditoria.OK,
                OrigenDeAuditoria.WEB, AHORA);
    }

    /** Todo el contenido del evento como texto, para buscar un secreto en cualquier rincon. */
    private static String todo(EventoDeAuditoria evento) {
        return evento.toString();
    }

    @Test
    @DisplayName("U4: la contrasena en datos_antes y datos_despues no queda ni completa ni a medias")
    void contrasenaNoEntra() {
        Map<String, Object> antes = Map.of("nombre", "Ana", "contrasena", "SuperSecreta-2026");
        Map<String, Object> despues = Map.of("password", "OtraClave#99", "nombre", "Ana");

        String texto = todo(base().conDatos(antes, despues));

        assertFalse(texto.contains("SuperSecreta"), texto);
        assertFalse(texto.contains("OtraClave"), texto);
        assertFalse(texto.contains("#99"), texto);
        assertTrue(texto.contains("Ana"), "los datos que no son secretos si se conservan");
    }

    @Test
    @DisplayName("U4: tokens, refrescos, codigos y hashes se tapan en cualquier forma de escribir la clave")
    void clavesSecretasEnCualquierEscritura() {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("accessToken", "tok-ABC123");
        datos.put("refresco", "ref-XYZ789");
        datos.put("codigo", "123456");
        datos.put("Código-De-Recuperación", "REC-0001");
        datos.put("codigo_recuperacion", "REC-0002");
        datos.put("OTP", "654321");
        datos.put("token_hash", "deadbeef");
        datos.put("secreto_totp", "JBSWY3DP");
        datos.put("Authorization", "algo");

        EventoDeAuditoria evento = base().conDatos(null, datos);

        evento.datosDespues().forEach((clave, valor) ->
                assertEquals("[OCULTO]", valor, "la clave %s debia taparse".formatted(clave)));
        for (String secreto : List.of("tok-ABC", "ref-XYZ", "123456", "REC-000", "654321", "deadbeef", "JBSWY3DP")) {
            assertFalse(todo(evento).contains(secreto), secreto);
        }
    }

    @Test
    @DisplayName("U4: un secreto escondido dentro de mapas y listas anidadas tambien se tapa")
    void secretosAnidados() {
        Map<String, Object> interno = Map.of("contrasena_nueva", "Anidada-777");
        Map<String, Object> datos = Map.of(
                "usuario", Map.of("perfil", interno),
                "intentos", List.of(Map.of("token", "lista-secreta-1"), "texto normal"));

        String texto = todo(base().conDatos(datos, null));

        assertFalse(texto.contains("Anidada"), texto);
        assertFalse(texto.contains("lista-secreta"), texto);
        assertTrue(texto.contains("texto normal"));
    }

    @Test
    @DisplayName("U4: un JWT o una cabecera Bearer se tapan aunque la clave parezca inocente")
    void tokenBajoClaveInocente() {
        String jwt = "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiIxIn0.firma_larga-abc";
        Map<String, Object> datos = Map.of("nota", jwt, "encabezado", "Bearer abc.def.ghi");

        String texto = todo(base().conDatos(null, datos));

        assertFalse(texto.contains("eyJhbGci"), texto);
        assertFalse(texto.contains("firma_larga"), texto);
        assertFalse(texto.contains("abc.def.ghi"), texto);
    }

    @Test
    @DisplayName("U4: lo que se agrega despues de crear el evento no puede meter un secreto")
    void elEventoEsInmutable() {
        Map<String, Object> original = new LinkedHashMap<>();
        original.put("nombre", "Ana");
        EventoDeAuditoria evento = base().conDatos(original, null);

        original.put("contrasena", "Tardia-123");
        original.put("nombre", "Otro");

        assertEquals(Map.of("nombre", "Ana"), evento.datosAntes());
        assertThrows(UnsupportedOperationException.class, () -> evento.datosAntes().put("contrasena", "x"));
    }

    @Test
    @DisplayName("U4: una lista dentro de una clave secreta se tapa entera, sin mostrar elementos")
    void listaDeCodigosDeRecuperacion() {
        List<String> codigos = new ArrayList<>(List.of("AAAA-1111", "BBBB-2222"));
        String texto = todo(base().conDatos(null, Map.of("codigos_de_recuperacion", codigos)));

        assertFalse(texto.contains("AAAA"), texto);
        assertFalse(texto.contains("BBBB"), texto);
    }

    @Test
    @DisplayName("datos con un tipo que no cabe en JSON se rechazan: no se puede garantizar que no lleven un secreto")
    void tiposNoPermitidosSeRechazan() {
        Map<String, Object> datos = Map.of("objeto", new StringBuilder("quien-sabe"));
        assertThrows(IllegalArgumentException.class, () -> base().conDatos(datos, null));
    }

    @Test
    @DisplayName("sin datos, los datos quedan nulos y no se inventan")
    void sinDatos() {
        EventoDeAuditoria evento = base();
        assertNull(evento.datosAntes());
        assertNull(evento.datosDespues());
    }

    @Test
    @DisplayName("el evento exige accion, entidad, resultado, origen y fecha; los demas campos son opcionales")
    void camposObligatorios() {
        assertThrows(IllegalArgumentException.class, () -> EventoDeAuditoria.nuevo(" ", "x",
                ResultadoDeAuditoria.OK, OrigenDeAuditoria.WEB, AHORA));
        assertThrows(IllegalArgumentException.class, () -> EventoDeAuditoria.nuevo("x", "",
                ResultadoDeAuditoria.OK, OrigenDeAuditoria.WEB, AHORA));
        assertThrows(NullPointerException.class, () -> EventoDeAuditoria.nuevo("x", "y",
                null, OrigenDeAuditoria.WEB, AHORA));
        assertThrows(NullPointerException.class, () -> EventoDeAuditoria.nuevo("x", "y",
                ResultadoDeAuditoria.OK, null, AHORA));
        assertThrows(NullPointerException.class, () -> EventoDeAuditoria.nuevo("x", "y",
                ResultadoDeAuditoria.OK, OrigenDeAuditoria.WEB, null));
        EventoDeAuditoria minimo = base();
        assertNull(minimo.usuarioId());
        assertNull(minimo.negocioId());
        assertNull(minimo.permisoUsado());
    }

    @Test
    @DisplayName("una IP que no parece direccion se rechaza y el User-Agent largo se recorta")
    void ipYUserAgent() {
        assertThrows(IllegalArgumentException.class, () -> base().desde("no-es-ip; DROP", "x"));
        EventoDeAuditoria evento = base().desde("189.1.2.10", "a".repeat(5000))
                .porUsuario(UUID.randomUUID());
        assertEquals(512, evento.userAgent().length());
        assertEquals("189.1.2.10", evento.ip());
    }

    @Test
    @DisplayName("el permiso usado exige tipo y referencia juntos")
    void permisoCompleto() {
        assertThrows(IllegalArgumentException.class, () -> new PermisoUsado("rol", " "));
        assertThrows(IllegalArgumentException.class, () -> new PermisoUsado(null, "admin"));
    }

    // ------------------------------------------------------------------
    // H-1: claves secretas que antes se escapaban; cada una se prueba SOLA
    // ------------------------------------------------------------------

    @Test
    @DisplayName("U4: cada una de estas claves se tapa por separado (si se quita su fragmento, esta prueba falla)")
    void clavesQueAntesSeEscapaban() {
        List<String> claves = List.of("pwd", "pass", "psw", "llave", "key", "private_key", "llave_privada",
                "seed", "semilla", "pin", "cvc", "session", "sesion", "cookie", "firma", "signature", "mfa",
                "segundo_paso", "cardNumber", "clabe", "contra", "passw0rd", "tok", "userPin", "API_KEY",
                "privateKey", "Session-Id", "nip", "cvv", "card", "credencial",
                "otp2", "pin1", "pin2", "key1", "pass2", "pwd1", "CVV2", "userpin", "nuevopin", "userkey",
                "masterkey", "sessionkey", "userpwd", "newpass", "mypass", "passphrase");
        for (String clave : claves) {
            String texto = todo(base().conDatos(null, Map.of(clave, "VALOR-SECRETO-XYZ")));
            assertFalse(texto.contains("VALOR-SECRETO-XYZ"), "la clave «%s» dejo pasar el secreto".formatted(clave));
        }
    }

    @Test
    @DisplayName("palabras cortas solo cuentan completas: pin no tapa campin ni spinner, key no tapa monkey, firma no tapa confirmar")
    void sinCoincidenciasAbsurdas() {
        Map<String, Object> datos = Map.of("campin", "a", "spinner", "b", "monkey", "c",
                "confirmar", "d", "passport_pais", "e", "tokyo", "f",
                "compass", "g", "passport", "h", "keyboard", "i", "pinned", "j");
        EventoDeAuditoria evento = base().conDatos(null, datos);
        assertEquals(datos, evento.datosDespues());
    }

    @Test
    @DisplayName("H-4: una clave escrita con caracteres de ancho completo tambien se tapa")
    void anchoCompleto() {
        String claveAncha = "\uFF50\uFF41\uFF53\uFF53\uFF57\uFF4F\uFF52\uFF44"; // password en ancho completo
        String texto = todo(base().conDatos(null, Map.of(claveAncha, "SECRETO-ANCHO")));
        assertFalse(texto.contains("SECRETO-ANCHO"), texto);
        String pinAncho = "\uFF50\uFF49\uFF4E";
        assertFalse(todo(base().conDatos(null, Map.of(pinAncho, "SECRETO-PIN"))).contains("SECRETO-PIN"));
    }

    // ------------------------------------------------------------------
    // H-3: secretos escondidos en el VALOR, bajo una clave inocente
    // ------------------------------------------------------------------

    @Test
    @DisplayName("H-3: Bearer, JWT con prefijo, PEM, password=... en un texto y hashes argon2 se tapan bajo claves inocentes")
    void secretosEnElValor() {
        Map<String, String> valores = Map.of(
                "a", "header: Bearer abc-secreto-1",
                "b", "Authorization: Basic dXNlcjpwYXNz",
                "c", "token:eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiIxIn0.firma-9",
                "d", "-----BEGIN RSA PRIVATE KEY-----\nMIIEow-secreto-2\n-----END RSA PRIVATE KEY-----",
                "e", "el usuario envio password=Hunter2-secreto-3 y listo",
                "f", "$argon2id$v=19$m=65536,t=3,p=4$c2FsdA$aGFzaC1zZWNyZXRv",
                "g", "$2a$10$abcdefghijklmnopqrstuuABCDEFGHIJKLMNOPQRSTUVWXYZ01234");
        for (var entrada : valores.entrySet()) {
            Map<String, Object> datos = Map.of(entrada.getKey(), entrada.getValue());
            assertEquals("[OCULTO]", base().conDatos(null, datos).datosDespues().get(entrada.getKey()),
                    "no se tapo el valor de «%s»: %s".formatted(entrada.getKey(), entrada.getValue()));
        }
        assertEquals("nota normal", base().conDatos(null, Map.of("a", "nota normal")).datosDespues().get("a"));
    }
}
