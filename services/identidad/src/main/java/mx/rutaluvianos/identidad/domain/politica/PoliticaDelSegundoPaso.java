package mx.rutaluvianos.identidad.domain.politica;

import java.time.Duration;
import java.util.Objects;

/**
 * Los números del segundo paso (decisiones 231 y 256, docs/52 §6, docs/75 §4.0).
 *
 * <p><strong>No hay valores por defecto aquí a propósito:</strong> los tiempos y los límites se
 * configuran (application.yml / variables de entorno) y llegan por el constructor. Así cambiar «5
 * intentos» o «10 minutos» no obliga a tocar ni a volver a probar el código (regla 8 de
 * {@code docs/53}: ningún umbral escrito en el código).</p>
 *
 * @param vigenciaCodigoCorreo  cuánto vive el código que se manda por correo (decisión 256: 10 min)
 * @param intentosMaximos       fallos seguidos que bloquean el segundo paso (decisión 256: 5)
 * @param bloqueo               cuánto dura ese bloqueo (decisión 256: 15 min)
 * @param esperaEntreReenvios   mínimo entre dos códigos por correo (docs/75 §4.0: 60 s)
 * @param codigosDeRecuperacion cuántos códigos de recuperación se entregan (docs/52 §2: 8)
 * @param ventanaTotp           pasos de TOTP aceptados a cada lado del actual (docs/83 S8: 1)
 * @param pasoTotp              duración de un paso de TOTP (RFC 6238: 30 s)
 * @param enviosPorHora         tope de códigos por correo por hora y persona (docs/54 §6.9.3: 3)
 * @param enviosPorDia          tope de códigos por correo en 24 h y persona (docs/54 §6.9.3: 10)
 */
public record PoliticaDelSegundoPaso(
        Duration vigenciaCodigoCorreo,
        int intentosMaximos,
        Duration bloqueo,
        Duration esperaEntreReenvios,
        int codigosDeRecuperacion,
        int ventanaTotp,
        Duration pasoTotp,
        int enviosPorHora,
        int enviosPorDia) {

    /** Un código de 6 dígitos es lo que muestran todas las apps autenticadoras. */
    public static final int DIGITOS = 6;

    public PoliticaDelSegundoPaso {
        exigirPositiva(vigenciaCodigoCorreo, "La vigencia del código por correo");
        exigirPositiva(bloqueo, "La duración del bloqueo");
        exigirPositiva(esperaEntreReenvios, "La espera entre reenvíos");
        exigirPositiva(pasoTotp, "El paso de TOTP");
        if (intentosMaximos < 1) {
            throw new IllegalArgumentException("Los intentos máximos tienen que ser al menos 1");
        }
        if (codigosDeRecuperacion < 1) {
            throw new IllegalArgumentException("Tiene que haber al menos 1 código de recuperación");
        }
        if (enviosPorHora < 1 || enviosPorDia < enviosPorHora) {
            throw new IllegalArgumentException(
                    "Los topes de envíos tienen que ser positivos y el diario no menor que el de la hora");
        }
        if (ventanaTotp < 0) {
            throw new IllegalArgumentException("La ventana de TOTP no puede ser negativa");
        }
    }

    private static void exigirPositiva(Duration valor, String que) {
        Objects.requireNonNull(valor, "%s es obligatoria".formatted(que));
        if (valor.isZero() || valor.isNegative()) {
            throw new IllegalArgumentException("%s tiene que ser mayor que cero".formatted(que));
        }
    }
}
