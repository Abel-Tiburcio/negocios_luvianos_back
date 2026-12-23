package mx.rutaluvianos.catalogo.domain.error;

/**
 * Raíz de los errores de negocio del dominio de catálogo.
 *
 * <p>No es un error de programación: es una regla que la persona puede corregir, así que siempre
 * lleva un mensaje en español listo para mostrarse (sin datos internos).</p>
 */
public abstract class ErrorDominio extends RuntimeException {

    private static final long serialVersionUID = 1L;

    protected ErrorDominio(String mensaje) {
        super(mensaje);
    }
}
