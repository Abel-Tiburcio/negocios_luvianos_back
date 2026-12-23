package mx.rutaluvianos.catalogo.domain.valor;

/**
 * Qué texto libre se acepta: nada de caracteres de control (incluye NUL), de formato invisible (cero ancho, marcas de
 * dirección), separadores de línea o párrafo, sustitutos sueltos, de uso privado o sin asignar. Los espacios raros
 * (NBSP, ideográfico...) tampoco. Opcionalmente se permiten el salto de línea, el retorno y el tabulador.
 */
final class TextoSeguro {

    private TextoSeguro() {
    }

    /** {@code true} si el texto trae algo que no se acepta. */
    static boolean tieneCaracteresRaros(String texto, boolean permiteSaltos) {
        for (int i = 0; i < texto.length(); ) {
            int punto = texto.codePointAt(i);
            i += Character.charCount(punto);
            if (permiteSaltos && (punto == '\n' || punto == '\r' || punto == '\t')) {
                continue;
            }
            boolean sinSentido = switch (Character.getType(punto)) {
                case Character.CONTROL, Character.FORMAT, Character.SURROGATE, Character.PRIVATE_USE,
                        Character.UNASSIGNED, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR -> true;
                default -> false;
            };
            boolean espacioRaro = Character.getType(punto) == Character.SPACE_SEPARATOR && punto != ' ';
            if (sinSentido || espacioRaro) {
                return true;
            }
        }
        return false;
    }
}
