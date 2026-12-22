package mx.rutaluvianos.identidad.adapter.out.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.PropertyPlaceholderAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.junit.jupiter.api.extension.ExtendWith;

import com.nimbusds.jose.jwk.JWKSet;

import mx.rutaluvianos.identidad.adapter.in.rest.ClavesDeJwtDePrueba;
import mx.rutaluvianos.identidad.application.dobles.RelojFijo;
import mx.rutaluvianos.identidad.application.dobles.SesionesRevocadasFalsas;
import mx.rutaluvianos.identidad.application.port.salida.SesionesRevocadas;

/**
 * J10 y J11 (docs/83 §2): el arranque se niega a levantar sin clave privada de firma, o con una
 * inválida, con un mensaje que dice qué arreglar y que nunca repite la clave (docs/70, decisión 241).
 *
 * <p>Se prueba con un contexto real ({@link ApplicationContextRunner}): configurar mal la clave debe
 * matar el arranque, no dejar un servicio firmando con algo débil ni generando una clave al vuelo.
 * Se registra un doble de {@link SesionesRevocadas} porque el decodificador lo pide; el fallo que se
 * mide ocurre antes, en el constructor de {@link ConfiguracionDeTokensJwt}.</p>
 */
@ExtendWith(OutputCaptureExtension.class)
class ConfiguracionDeTokensJwtTest {

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(PropertyPlaceholderAutoConfiguration.class))
            .withUserConfiguration(ConfiguracionDeTokensJwt.class)
            .withBean(SesionesRevocadas.class,
                    () -> new SesionesRevocadasFalsas(new RelojFijo(Instant.now())))
            .withPropertyValues("rutaluvianos.jwt.emisor=rutaluvianos-identidad");

    @Test
    @DisplayName("J10: sin clave privada, el arranque falla, dice dónde definirla y no inventa una clave")
    void sinClaveNoArranca() {
        contexto.run(arranque -> {
            assertThat(arranque).hasFailed();
            assertThat(arranque.getStartupFailure())
                    .rootCause()
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Falta la clave privada de firma del JWT")
                    .hasMessageContaining("IDENTIDAD_JWT_CLAVE_PRIVADA_RUTA")
                    .hasMessageContaining("IDENTIDAD_JWT_CLAVE_PRIVADA");
        });
    }

    @Test
    @DisplayName("J10: una clave en blanco cuenta como ausente")
    void claveEnBlancoNoArranca() {
        contexto.withPropertyValues("rutaluvianos.jwt.clave-privada=   ",
                        "rutaluvianos.jwt.clave-privada-ruta=")
                .run(arranque -> assertThat(arranque).hasFailed());
    }

    @Test
    @DisplayName("J10: una ruta que no existe no arranca y el mensaje no encadena la causa")
    void rutaInexistenteNoArranca(@TempDir Path carpeta) {
        Path inexistente = carpeta.resolve("no-existe.pem");
        contexto.withPropertyValues("rutaluvianos.jwt.clave-privada-ruta=" + inexistente)
                .run(arranque -> {
                    assertThat(arranque).hasFailed();
                    assertThat(arranque.getStartupFailure())
                            .rootCause()
                            .isInstanceOf(IllegalStateException.class)
                            .hasMessageContaining("No se pudo leer la clave privada");
                });
    }

    @Test
    @DisplayName("J10: texto que no es un PEM no arranca")
    void textoQueNoEsPemNoArranca() {
        contexto.withPropertyValues("rutaluvianos.jwt.clave-privada=esto-no-es-una-clave-de-ningun-tipo")
                .run(arranque -> {
                    assertThat(arranque).hasFailed();
                    assertThat(arranque.getStartupFailure())
                            .rootCause()
                            .hasMessageContaining("inválida");
                    assertThat(arranque.getStartupFailure().toString())
                            .doesNotContain("esto-no-es-una-clave-de-ningun-tipo");
                });
    }

    @Test
    @DisplayName("J10: un PEM con base64 corrupto no arranca")
    void pemCorruptoNoArranca() {
        String corrupto = "-----BEGIN PRIVATE KEY-----\nAAAAAAAAAAAA\n-----END PRIVATE KEY-----\n";
        contexto.withPropertyValues("rutaluvianos.jwt.clave-privada=" + corrupto.replace("\n", "\\n"))
                .run(arranque -> {
                    assertThat(arranque).hasFailed();
                    assertThat(arranque.getStartupFailure()).rootCause().hasMessageContaining("inválida");
                });
    }

    @Test
    @DisplayName("J10: una clave RSA de 1024 bits es demasiado débil y no arranca")
    void claveDebilNoArranca() {
        KeyPair debil = ClavesDeJwtDePrueba.generar(1024);
        contexto.withPropertyValues("rutaluvianos.jwt.clave-privada="
                        + ClavesDeJwtDePrueba.pemDe(debil).replace("\n", "\\n"))
                .run(arranque -> {
                    assertThat(arranque).hasFailed();
                    assertThat(arranque.getStartupFailure())
                            .rootCause()
                            .hasMessageContaining("1024 bits")
                            .hasMessageContaining("2048");
                });
    }

    @Test
    @DisplayName("J10: una clave PKCS#1 (BEGIN RSA PRIVATE KEY) no arranca y el mensaje explica cómo convertirla")
    void pkcs1NoArranca() {
        String pkcs1 = "-----BEGIN RSA PRIVATE KEY-----\nAAAA\n-----END RSA PRIVATE KEY-----\n";
        contexto.withPropertyValues("rutaluvianos.jwt.clave-privada=" + pkcs1.replace("\n", "\\n"))
                .run(arranque -> {
                    assertThat(arranque).hasFailed();
                    assertThat(arranque.getStartupFailure()).rootCause().hasMessageContaining("PKCS#1");
                });
    }

    @Test
    @DisplayName("J10: la ruta y la variable a la vez es ambiguo y no arranca")
    void lasDosFormasNoArranca(@TempDir Path carpeta) throws Exception {
        Path archivo = carpeta.resolve("clave.pem");
        Files.writeString(archivo, ClavesDeJwtDePrueba.pem());
        contexto.withPropertyValues("rutaluvianos.jwt.clave-privada-ruta=" + archivo,
                        "rutaluvianos.jwt.clave-privada=" + ClavesDeJwtDePrueba.pem().replace("\n", "\\n"))
                .run(arranque -> {
                    assertThat(arranque).hasFailed();
                    assertThat(arranque.getStartupFailure()).rootCause().hasMessageContaining("dos claves");
                });
    }

    @Test
    @DisplayName("la clave desde un archivo PEM arranca y publica solo la pública, con kid")
    void claveDesdeArchivoArranca(@TempDir Path carpeta) throws Exception {
        Path archivo = carpeta.resolve("clave.pem");
        Files.writeString(archivo, ClavesDeJwtDePrueba.pem());
        contexto.withPropertyValues("rutaluvianos.jwt.clave-privada-ruta=" + archivo)
                .run(arranque -> {
                    assertThat(arranque).hasNotFailed();
                    JWKSet publicas = arranque.getBean(JWKSet.class);
                    assertThat(publicas.getKeys()).hasSize(1);
                    assertThat(publicas.getKeys().getFirst().isPrivate()).isFalse();
                    assertThat(publicas.getKeys().getFirst().getKeyID()).isNotBlank();
                });
    }

    @Test
    @DisplayName("la clave en la variable de entorno, con \\n literal, también arranca")
    void claveEnLaVariableArranca() {
        contexto.withPropertyValues("rutaluvianos.jwt.clave-privada="
                        + ClavesDeJwtDePrueba.pem().replace("\n", "\\n"))
                .run(arranque -> assertThat(arranque).hasNotFailed());
    }

    @Test
    @DisplayName("J10: una clave cifrada (BEGIN ENCRYPTED PRIVATE KEY) no arranca y no filtra su contenido")
    void claveCifradaNoArranca() {
        String cuerpo = "QUJDREVGR0hJSktMTU5PUFFSU1RVVldYWVowMTIzNDU2Nzg5YWJjZGVmZ2hpamtsbW5vcA";
        String cifrada = "-----BEGIN ENCRYPTED PRIVATE KEY-----\n" + cuerpo + "\n-----END ENCRYPTED PRIVATE KEY-----\n";
        contexto.withPropertyValues("rutaluvianos.jwt.clave-privada=" + cifrada.replace("\n", "\\n"))
                .run(arranque -> {
                    assertThat(arranque).hasFailed();
                    assertThat(arranque.getStartupFailure()).rootCause().hasMessageContaining("cifrada");
                    assertThat(cadenaCompleta(arranque.getStartupFailure())).doesNotContain(cuerpo);
                });
    }

    @Test
    @DisplayName("J11: ni al arrancar ni al fallar aparece la clave en los registros ni en TODA la cadena de causas")
    void laClaveNuncaApareceEnLosRegistros(CapturedOutput salida) {
        String pem = ClavesDeJwtDePrueba.pem();
        String cuerpo = pem.replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "").replaceAll("\\s", "");
        // Trozos del cuerpo base64 SIN salto de línea (de 40 caracteres, a lo largo de toda la clave).
        List<String> trozos = new ArrayList<>();
        for (int i = 0; i + 40 <= cuerpo.length(); i += 40) {
            trozos.add(cuerpo.substring(i, i + 40));
        }

        contexto.withPropertyValues("rutaluvianos.jwt.clave-privada=" + pem.replace("\n", "\\n"))
                .run(arranque -> assertThat(arranque).hasNotFailed());
        // Varios arranques fallidos con la clave dañada: ni el mensaje ni NINGUNA causa deben volcarla.
        List<String> danadas = List.of(
                pem.substring(0, 200),
                pem.substring(0, pem.length() / 2) + "!!!" + pem.substring(pem.length() / 2),
                pem.substring(0, 300) + "\n-----END PRIVATE KEY-----\n");
        for (String danada : danadas) {
            contexto.withPropertyValues("rutaluvianos.jwt.clave-privada=" + danada.replace("\n", "\\n"))
                    .run(arranque -> {
                        assertThat(arranque).hasFailed();
                        String todo = cadenaCompleta(arranque.getStartupFailure());
                        for (String trozo : trozos) {
                            assertThat(todo).doesNotContain(trozo);
                        }
                        assertThat(todo).doesNotContain("BEGIN PRIVATE KEY");
                    });
        }

        String registros = salida.getAll();
        for (String trozo : trozos) {
            assertThat(registros).doesNotContain(trozo);
        }
        assertThat(registros).doesNotContain("BEGIN PRIVATE KEY").contains("kid=");
    }

    /** Mensaje, clase y mensaje de CADA causa y de las suprimidas, no solo la de arriba. */
    private static String cadenaCompleta(Throwable error) {
        StringBuilder todo = new StringBuilder();
        for (Throwable t = error; t != null; t = t.getCause()) {
            todo.append(t).append('\n');
            for (Throwable suprimida : t.getSuppressed()) {
                todo.append(cadenaCompleta(suprimida));
            }
        }
        return todo.toString();
    }
}
