package mx.rutaluvianos.identidad.application.dto;

import java.time.Duration;
import java.util.Objects;

/**
 * Las dos vigencias del refresco, ya resueltas por el borde (docs/70 §2).
 *
 * <p>Antes las dos vivian como constantes del dominio (12 h y 30 días, docs/55 §2.2). Desde la
 * decisión 192 se configuran por entorno en {@code application.yml}
 * ({@code rutaluvianos.jwt.refresco-ttl} y {@code …refresco-recordarme-ttl}); este objeto lleva los
 * dos valores ya leídos al caso de uso, sin que el núcleo sepa que existe Spring ni YAML.</p>
 *
 * <p>Es un {@code record} de datos: no es un puerto, no tiene comportamiento de negocio y no
 * guarda estado. La validación de «positiva y distinta de cero» se hace aquí para que una
 * configuración absurda falle al armar el caso de uso, no al abrir la primera sesión.</p>
 *
 * @param normal       vigencia sin «recordarme» (12 h por defecto)
 * @param conRecordarme vigencia cuando la persona marcó «recordarme» (30 días por defecto)
 */
public record VigenciasDelRefresco(Duration normal, Duration conRecordarme) {

    public VigenciasDelRefresco {
        exigirPositiva(normal, "rutaluvianos.jwt.refresco-ttl");
        exigirPositiva(conRecordarme, "rutaluvianos.jwt.refresco-recordarme-ttl");
    }

    /** La vigencia que corresponde a esta entrada. */
    public Duration para(boolean recordarme) {
        return recordarme ? conRecordarme : normal;
    }

    private static void exigirPositiva(Duration vigencia, String propiedad) {
        Objects.requireNonNull(vigencia, () -> "%s es obligatoria".formatted(propiedad));
        if (vigencia.isZero() || vigencia.isNegative()) {
            throw new IllegalArgumentException(
                    "%s tiene que ser mayor que cero: %s".formatted(propiedad, vigencia));
        }
    }
}
