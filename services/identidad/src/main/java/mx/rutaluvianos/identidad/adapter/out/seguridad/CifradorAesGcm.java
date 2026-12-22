package mx.rutaluvianos.identidad.adapter.out.seguridad;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import mx.rutaluvianos.identidad.application.port.salida.CifradorDeSecretos;

/**
 * Cifra el secreto TOTP en reposo con AES-256-GCM (docs/83 S6).
 *
 * <p><strong>La clave no está en el repositorio ni tiene valor por defecto.</strong> Sale de
 * {@code rutaluvianos.segundo-paso.clave-de-cifrado} ({@code IDENTIDAD_SEGUNDO_PASO_CLAVE}): 32 bytes en
 * Base64. Si el segundo paso está habilitado y la clave falta o no mide 32 bytes, <strong>el servicio no
 * arranca</strong>. Los mensajes dicen qué definir, nunca qué contenía la variable, y no encadenan la
 * causa original.</p>
 *
 * <p><strong>Formato guardado:</strong> {@code v1.<base64url(iv de 12 bytes || cifrado || etiqueta)>}.
 * Cada cifrado lleva su propio IV aleatorio. El {@code contexto} (el id del usuario) entra como dato
 * autenticado adicional: copiar el secreto cifrado de una persona a la fila de otra no descifra, y
 * cualquier cambio de un solo bit lo rechaza la etiqueta de GCM.</p>
 */
@Component
public class CifradorAesGcm implements CifradorDeSecretos {

    private static final String PREFIJO = "v1.";
    private static final int BYTES_CLAVE = 32;
    private static final int BYTES_IV = 12;
    private static final int BITS_ETIQUETA = 128;

    private final SecureRandom azar = new SecureRandom();
    private final SecretKeySpec clave;

    public CifradorAesGcm(
            @Value("${rutaluvianos.segundo-paso.habilitado:true}") boolean habilitado,
            @Value("${rutaluvianos.segundo-paso.clave-de-cifrado:}") String claveEnBase64) {
        boolean hayClave = claveEnBase64 != null && !claveEnBase64.isBlank();
        if (!hayClave) {
            if (habilitado) {
                throw new IllegalStateException("""
                        Falta la clave de cifrado del segundo paso: el secreto de la app autenticadora se \
                        guarda cifrado y sin clave el servicio no puede arrancar. Define \
                        IDENTIDAD_SEGUNDO_PASO_CLAVE (32 bytes en Base64) antes de arrancar. Genera una con: \
                        openssl rand -base64 32""");
            }
            this.clave = null;
            return;
        }
        this.clave = new SecretKeySpec(decodificar(claveEnBase64.trim()), "AES");
    }

    @Override
    public String cifrar(byte[] secretoEnClaro, String contexto) {
        exigirClave();
        if (secretoEnClaro == null || secretoEnClaro.length == 0 || contexto == null || contexto.isBlank()) {
            throw new IllegalArgumentException("El secreto y su contexto son obligatorios");
        }
        try {
            byte[] iv = new byte[BYTES_IV];
            azar.nextBytes(iv);
            Cipher cifrador = Cipher.getInstance("AES/GCM/NoPadding");
            cifrador.init(Cipher.ENCRYPT_MODE, clave, new GCMParameterSpec(BITS_ETIQUETA, iv));
            cifrador.updateAAD(contexto.getBytes(StandardCharsets.UTF_8));
            byte[] cifrado = cifrador.doFinal(secretoEnClaro);
            byte[] salida = ByteBuffer.allocate(iv.length + cifrado.length).put(iv).put(cifrado).array();
            return PREFIJO.concat(Base64.getUrlEncoder().withoutPadding().encodeToString(salida));
        } catch (GeneralSecurityException fallo) {
            // Sin encadenar la causa: podría traer fragmentos de lo que se cifraba.
            throw new IllegalStateException("No se pudo cifrar el secreto del segundo paso");
        }
    }

    @Override
    public byte[] descifrar(String cifrado, String contexto) {
        exigirClave();
        if (cifrado == null || !cifrado.startsWith(PREFIJO) || contexto == null || contexto.isBlank()) {
            throw new IllegalStateException("El secreto del segundo paso no tiene un formato conocido");
        }
        try {
            byte[] entrada = Base64.getUrlDecoder().decode(cifrado.substring(PREFIJO.length()));
            if (entrada.length <= BYTES_IV) {
                throw new IllegalStateException("El secreto del segundo paso está incompleto");
            }
            Cipher descifrador = Cipher.getInstance("AES/GCM/NoPadding");
            descifrador.init(Cipher.DECRYPT_MODE, clave,
                    new GCMParameterSpec(BITS_ETIQUETA, entrada, 0, BYTES_IV));
            descifrador.updateAAD(contexto.getBytes(StandardCharsets.UTF_8));
            return descifrador.doFinal(entrada, BYTES_IV, entrada.length - BYTES_IV);
        } catch (GeneralSecurityException | IllegalArgumentException alterado) {
            throw new IllegalStateException(
                    "No se pudo descifrar el secreto del segundo paso (alterado, de otra persona o clave distinta)");
        }
    }

    private void exigirClave() {
        if (clave == null) {
            throw new IllegalStateException("El segundo paso está deshabilitado: no hay clave de cifrado");
        }
    }

    private static byte[] decodificar(String texto) {
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(texto);
        } catch (IllegalArgumentException noEsBase64) {
            throw claveInvalida("no es Base64");
        }
        if (bytes.length != BYTES_CLAVE) {
            throw claveInvalida("mide %d bytes y tiene que medir %d".formatted(bytes.length, BYTES_CLAVE));
        }
        return bytes;
    }

    private static IllegalStateException claveInvalida(String motivo) {
        return new IllegalStateException(
                "La clave de cifrado del segundo paso (IDENTIDAD_SEGUNDO_PASO_CLAVE) es inválida: %s."
                        .formatted(motivo));
    }
}
