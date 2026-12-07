package mx.rutaluvianos.identidad.application.soporte;


/**
 * Como se escribe un dato personal cuando acaba en un log (docs/50 seccion 14).
 *
 * <p>La politica es la misma para todos los DTO: el correo deja ver los dos primeros caracteres y
 * el dominio ({@code ma***@correo.com}); el telefono, los dos primeros y los dos ultimos; la IP,
 * la primera y la ultima parte ({@code 189.***.***.10}). Un dato nulo, vacio o demasiado corto
 * para enmascararse se imprime como {@code (oculto)}: nunca se cae al valor completo.</p>
 *
 * <p>Vive aqui, junto a los DTO, porque es una decision de lo que se imprime, no una regla de
 * negocio: el dominio no sabe de logs.</p>
 */
public final class Enmascarador {

    /** Lo que se imprime en lugar de un dato que no se puede enmascarar sin revelarlo. */
    public static final String OCULTO = "(oculto)";

    /** Debajo de esto, "dos primeros + dos ultimos" se solaparia y mostraria el dato entero. */
    private static final int LARGO_MINIMO_TELEFONO = 6;

    private Enmascarador() {
    }

    /** Correo: los dos primeros caracteres y el dominio, con el resto tapado. */
    public static String correo(String valor) {
        String limpio = limpio(valor);
        int arroba = limpio.indexOf('@');
        boolean unaSolaArroba = arroba == limpio.lastIndexOf('@');
        if (arroba < 2 || !unaSolaArroba || arroba == limpio.length() - 1) {
            return OCULTO;
        }
        return limpio.substring(0, 2) + "***" + limpio.substring(arroba);
    }

    /** Telefono: los dos primeros y los dos ultimos caracteres; el centro, tapado. */
    public static String telefono(String valor) {
        String limpio = limpio(valor);
        if (limpio.length() < LARGO_MINIMO_TELEFONO) {
            return OCULTO;
        }
        return limpio.substring(0, 2) + "***" + limpio.substring(limpio.length() - 2);
    }

    /** IP: la primera y la ultima parte; las dos de en medio, tapadas. */
    public static String ip(String valor) {
        String limpio = limpio(valor);
        String[] partes = limpio.split("\\.", -1);
        if (partes.length != 4) {
            return OCULTO;
        }
        for (String parte : partes) {
            if (parte.isEmpty()) {
                return OCULTO;
            }
        }
        return partes[0] + ".***.***." + partes[3];
    }

    /** El identificador de una solicitud es correo o telefono: la arroba decide cual de los dos. */
    public static String identificador(String valor) {
        return limpio(valor).contains("@") ? correo(valor) : telefono(valor);
    }

    private static String limpio(String valor) {
        return valor == null ? "" : valor.trim();
    }
}
