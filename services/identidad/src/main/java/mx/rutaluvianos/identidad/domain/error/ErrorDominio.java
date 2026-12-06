package mx.rutaluvianos.identidad.domain.error;

/**
 * Raiz de todos los errores de negocio del dominio de identidad.
 *
 * <p>No es un error de programacion: representa una regla que el usuario puede corregir,
 * asi que siempre lleva un mensaje en espanol listo para mostrarse.</p>
 */
public abstract class ErrorDominio extends RuntimeException {

    private static final long serialVersionUID = 1L;

    protected ErrorDominio(String mensaje) {
        super(mensaje);
    }
}
