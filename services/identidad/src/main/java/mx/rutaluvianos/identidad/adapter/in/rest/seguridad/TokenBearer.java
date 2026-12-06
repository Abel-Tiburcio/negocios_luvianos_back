package mx.rutaluvianos.identidad.adapter.in.rest.seguridad;

/**
 * Lectura de la cabecera {@code Authorization: Bearer} (docs/59 seccion 3.6 bis).
 *
 * <p>El token viaja <strong>solo</strong> en la cabecera, nunca en la URL (docs/59 seccion 4).
 * Aqui no se hashea ni se registra: solo se separa el esquema del valor. El filtro necesita
 * distinguir «no vino cabecera» (ruta publica, se deja pasar) de «vino mal escrita» (401), por eso
 * expone las dos consultas por separado.</p>
 */
public final class TokenBearer {

    private static final String ESQUEMA = "Bearer";

    private TokenBearer() {
    }

    /** El valor del token, o {@code null} si la cabecera no es un Bearer con valor. */
    public static String de(String cabecera) {
        if (cabecera == null) {
            return null;
        }
        String limpia = cabecera.trim();
        if (limpia.length() <= ESQUEMA.length()
                || !limpia.regionMatches(true, 0, ESQUEMA, 0, ESQUEMA.length())
                || !Character.isWhitespace(limpia.charAt(ESQUEMA.length()))) {
            return null;
        }
        String valor = limpia.substring(ESQUEMA.length()).trim();
        return valor.isEmpty() ? null : valor;
    }
}
