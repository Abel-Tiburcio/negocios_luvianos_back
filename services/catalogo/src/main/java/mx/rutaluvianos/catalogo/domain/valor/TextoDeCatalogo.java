package mx.rutaluvianos.catalogo.domain.valor;

import mx.rutaluvianos.catalogo.domain.error.NombreDeCatalogoInvalido;

/**
 * Los textos libres del producto y del artículo (nombre, SKU, unidad de venta, valor de un atributo, descripción). Un texto
 * corto sigue las mismas reglas que el nombre de una categoría ({@link NombreDeCatalogo}): sin caracteres de control (incluye
 * NUL), sin invisibles, sin espacios raros, sin mezclar alfabetos en una palabra y con un largo máximo. La descripción admite
 * saltos de línea pero no invisibles. Los errores no repiten lo recibido.
 */
public final class TextoDeCatalogo {

    private TextoDeCatalogo() {
    }

    /**
     * @param queEs cómo se llama en el mensaje, con su artículo: {@code "El SKU"}, {@code "La unidad de venta"}
     */
    public static String corto(String crudo, int largoMaximo, String queEs) {
        try {
            return NombreDeCatalogo.de(crudo, largoMaximo).texto();
        } catch (NombreDeCatalogoInvalido e) {
            throw new NombreDeCatalogoInvalido(e.getMessage().replace("El nombre", queEs));
        }
    }

    /** Una descripción: opcional ({@code null} o en blanco da {@code null}), de varias líneas, sin caracteres raros. */
    public static String descripcion(String crudo, int largoMaximo, String queEs) {
        if (crudo == null || crudo.isBlank()) {
            return null;
        }
        if (TextoSeguro.tieneCaracteresRaros(crudo, true)) {
            throw new NombreDeCatalogoInvalido("%s trae caracteres que no se aceptan".formatted(queEs));
        }
        String limpia = crudo.strip();
        if (limpia.codePointCount(0, limpia.length()) > largoMaximo) {
            throw new NombreDeCatalogoInvalido("%s no puede pasar de %d caracteres".formatted(queEs, largoMaximo));
        }
        return limpia;
    }
}
