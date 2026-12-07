package mx.rutaluvianos.identidad.adapter.in.rest;

/**
 * Secreto de firma para las pruebas (docs/70 §2).
 *
 * <p><strong>Solo existe en {@code src/test}.</strong> En producción el secreto no está en el
 * repositorio: sale de {@code IDENTIDAD_JWT_SECRETO} y el servicio se niega a arrancar sin él. Las
 * pruebas necesitan un valor fijo para poder firmar y verificar el mismo token dentro de un
 * contexto, así que se declara aquí, con 32 bytes o más como exige HS256.</p>
 *
 * <p>No es un secreto «de verdad» y no debe copiarse a ningún {@code .env} ni a un servidor.</p>
 */
public final class SecretoDeJwtDePrueba {

    /** 35 bytes en UTF-8: supera el mínimo de 32 de HS256. */
    public static final String VALOR = "secreto-de-pruebas-ruta-luvianos-32";

    private SecretoDeJwtDePrueba() {
    }
}
