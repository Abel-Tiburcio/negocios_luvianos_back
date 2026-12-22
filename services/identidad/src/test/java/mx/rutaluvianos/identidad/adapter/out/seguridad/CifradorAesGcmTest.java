package mx.rutaluvianos.identidad.adapter.out.seguridad;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** S6: el secreto TOTP se guarda cifrado; la clave no tiene valor por defecto y el servicio no arranca sin ella. */
class CifradorAesGcmTest {

    private static String clave() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }

    private static final byte[] SECRETO = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);

    @Test
    @DisplayName("Cifra y descifra; el texto guardado no contiene el secreto y cada cifrado es distinto (IV)")
    void cifraYDescifra() {
        CifradorAesGcm cifrador = new CifradorAesGcm(true, clave());
        String a = cifrador.cifrar(SECRETO, "usuario-1");
        String b = cifrador.cifrar(SECRETO, "usuario-1");
        assertTrue(a.startsWith("v1."));
        assertNotEquals(a, b);
        assertFalse(a.contains("12345678901234567890"));
        assertFalse(a.contains(Base64.getEncoder().encodeToString(SECRETO)));
        assertArrayEquals(SECRETO, cifrador.descifrar(a, "usuario-1"));
        assertArrayEquals(SECRETO, cifrador.descifrar(b, "usuario-1"));
    }

    @Test
    @DisplayName("El secreto de una persona copiado a la fila de otra no se descifra (contexto autenticado)")
    void otroContextoNoDescifra() {
        CifradorAesGcm cifrador = new CifradorAesGcm(true, clave());
        String guardado = cifrador.cifrar(SECRETO, "usuario-1");
        assertThrows(IllegalStateException.class, () -> cifrador.descifrar(guardado, "usuario-2"));
    }

    @Test
    @DisplayName("Un cambio de un solo bit, otra clave o un formato raro se rechazan sin revelar nada")
    void alteradoNoDescifra() {
        CifradorAesGcm cifrador = new CifradorAesGcm(true, clave());
        String guardado = cifrador.cifrar(SECRETO, "usuario-1");
        byte[] crudo = Base64.getUrlDecoder().decode(guardado.substring(3));
        crudo[crudo.length - 1] ^= 1;
        String alterado = "v1.".concat(Base64.getUrlEncoder().withoutPadding().encodeToString(crudo));
        assertThrows(IllegalStateException.class, () -> cifrador.descifrar(alterado, "usuario-1"));
        assertThrows(IllegalStateException.class, () -> new CifradorAesGcm(true, clave()).descifrar(guardado, "usuario-1"));
        assertThrows(IllegalStateException.class, () -> cifrador.descifrar("v2.abc", "usuario-1"));
        assertThrows(IllegalStateException.class, () -> cifrador.descifrar(null, "usuario-1"));
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> new CifradorAesGcm(true, clave()).descifrar(guardado, "usuario-1"));
        assertTrue(error.getCause() == null, "no encadena la causa");
    }

    @Test
    @DisplayName("Habilitado y sin clave: no arranca, y el mensaje dice qué definir")
    void sinClaveNoArranca() {
        for (String vacia : new String[] {"", "   ", null}) {
            IllegalStateException error = assertThrows(IllegalStateException.class, () -> new CifradorAesGcm(true, vacia));
            assertTrue(error.getMessage().contains("IDENTIDAD_SEGUNDO_PASO_CLAVE"));
        }
    }

    @Test
    @DisplayName("Una clave que no mide 32 bytes o no es Base64 no arranca y el mensaje no la repite")
    void claveInvalidaNoArranca() {
        String corta = Base64.getEncoder().encodeToString(new byte[16]);
        for (String mala : new String[] {corta, "no es base64 !!!", "cambiar_en_produccion"}) {
            IllegalStateException error = assertThrows(IllegalStateException.class, () -> new CifradorAesGcm(true, mala));
            assertFalse(error.getMessage().contains(mala), "no repite la clave");
            assertTrue(error.getCause() == null);
        }
    }

    @Test
    @DisplayName("Con el segundo paso apagado se puede arrancar sin clave, pero no cifra ni descifra")
    void apagadoSinClave() {
        CifradorAesGcm cifrador = new CifradorAesGcm(false, "");
        assertThrows(IllegalStateException.class, () -> cifrador.cifrar(SECRETO, "usuario-1"));
    }
}
