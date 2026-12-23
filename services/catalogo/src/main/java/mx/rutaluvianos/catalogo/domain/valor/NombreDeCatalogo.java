package mx.rutaluvianos.catalogo.domain.valor;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import mx.rutaluvianos.catalogo.domain.error.NombreDeCatalogoInvalido;

/**
 * El nombre de una categoría o de un atributo (docs/86 K4, K10, K11).
 *
 * <p>{@code texto} es lo que se muestra: sin espacios de los lados y con los espacios del medio colapsados a uno.
 * {@code normalizado} es lo que se compara para decidir si dos nombres son «el mismo»: sin acentos ni mayúsculas
 * («Panadería» y «panaderia» chocan).</p>
 *
 * <p><strong>Qué se rechaza (400):</strong> vacío o solo espacios; más de {@link #LARGO_MAXIMO} caracteres; cualquier
 * carácter de control (incluye NUL, tabuladores y saltos de línea), de formato invisible (cero ancho, marcas de
 * dirección), separador de línea o párrafo, sustituto suelto, de uso privado o sin asignar; todo espacio que no sea el
 * espacio normal (NBSP, ideográfico, de ancho fijo...); los caracteres que se ven vacíos aunque sean «letras» o
 * símbolos (relleno de hangul, braille en blanco, selectores de variación, unión de grafemas...); una palabra que
 * mezcla alfabeto latino con cirílico o griego (la «а» cirílica que parece una «a»); y un nombre que solo tiene
 * marcas combinantes (queda vacío al normalizar). Nada de esto se repite en el mensaje: no se devuelve lo que
 * mandó quien llama.</p>
 *
 * <p>El plegado ({@code normalizado}) usa NFKD: el ancho completo («ＰＡＮ») y las ligaduras («ﬁesta») se comparan
 * como el texto normal.</p>
 */
public record NombreDeCatalogo(String texto, String normalizado) {

    /** Largo máximo en caracteres (puntos de código), igual al CHECK de la base. */
    public static final int LARGO_MAXIMO = 100;

    private static final Pattern MARCAS = Pattern.compile("\\p{M}+");
    private static final Pattern ESPACIOS = Pattern.compile(" +");

    /** Caracteres que se ven vacíos o no se ven aunque no sean de «formato»: se rechazan. */
    private static final Set<Integer> INVISIBLES = Set.of(
            0x034F,  // unión de grafemas combinante
            0x115F, 0x1160,  // rellenos de hangul
            0x17B4, 0x17B5,  // vocales inherentes de jemer
            0x2800,  // braille en blanco
            0x3164,  // relleno de hangul
            0xFFA0,  // relleno de hangul de medio ancho
            0xFFFC,  // carácter de reemplazo de objeto
            0x180B, 0x180C, 0x180D, 0x180F);  // selectores de variación mongoles

    public NombreDeCatalogo {
        if (texto == null || normalizado == null) {
            throw new NombreDeCatalogoInvalido("El nombre es obligatorio");
        }
    }

    /** Valida y construye con el largo de categorías y atributos; lanza {@link NombreDeCatalogoInvalido} si no sirve. */
    public static NombreDeCatalogo de(String crudo) {
        return de(crudo, LARGO_MAXIMO);
    }

    /**
     * Las mismas reglas con otro largo máximo (el nombre de un negocio admite más que el de una categoría).
     *
     * @param largoMaximo largo máximo en caracteres (puntos de código); debe ser positivo
     */
    public static NombreDeCatalogo de(String crudo, int largoMaximo) {
        if (largoMaximo < 1) {
            throw new IllegalArgumentException("El largo maximo debe ser positivo");
        }
        if (crudo == null) {
            throw new NombreDeCatalogoInvalido("El nombre es obligatorio");
        }
        comprobarCaracteres(crudo);
        comprobarAlfabetos(crudo);
        String texto = ESPACIOS.matcher(crudo).replaceAll(" ").strip();
        if (texto.isEmpty()) {
            throw new NombreDeCatalogoInvalido("El nombre es obligatorio");
        }
        if (texto.codePointCount(0, texto.length()) > largoMaximo) {
            throw new NombreDeCatalogoInvalido("El nombre no puede pasar de %d caracteres".formatted(largoMaximo));
        }
        String normalizado = MARCAS.matcher(Normalizer.normalize(texto, Normalizer.Form.NFKD)).replaceAll("")
                .toLowerCase(Locale.ROOT);
        normalizado = ESPACIOS.matcher(normalizado).replaceAll(" ").strip();
        if (normalizado.isEmpty()) {
            throw new NombreDeCatalogoInvalido("El nombre debe tener letras o números");
        }
        return new NombreDeCatalogo(texto, normalizado);
    }

    private static void comprobarCaracteres(String crudo) {
        for (int i = 0; i < crudo.length(); ) {
            int punto = crudo.codePointAt(i);
            i += Character.charCount(punto);
            boolean sinSentido = switch (Character.getType(punto)) {
                case Character.CONTROL, Character.FORMAT, Character.SURROGATE, Character.PRIVATE_USE,
                        Character.UNASSIGNED, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR -> true;
                default -> false;
            };
            boolean espacioRaro = Character.getType(punto) == Character.SPACE_SEPARATOR && punto != ' ';
            boolean selectorDeVariacion = (punto >= 0xFE00 && punto <= 0xFE0F) || (punto >= 0xE0100 && punto <= 0xE01EF);
            if (sinSentido || espacioRaro || selectorDeVariacion || INVISIBLES.contains(punto)) {
                throw new NombreDeCatalogoInvalido("El nombre trae caracteres que no se aceptan");
            }
        }
    }

    /** Una palabra no mezcla latín con cirílico o griego (suplantación visual: «Pаn» con una «а» cirílica). */
    private static void comprobarAlfabetos(String crudo) {
        boolean latin = false;
        boolean otro = false;
        for (int i = 0; i < crudo.length(); ) {
            int punto = crudo.codePointAt(i);
            i += Character.charCount(punto);
            if (!Character.isLetter(punto)) {
                if (punto == ' ' || !Character.isLetterOrDigit(punto) && Character.getType(punto) != Character.NON_SPACING_MARK) {
                    latin = false;
                    otro = false;
                }
                continue;
            }
            Character.UnicodeScript alfabeto = Character.UnicodeScript.of(punto);
            latin |= alfabeto == Character.UnicodeScript.LATIN;
            otro |= alfabeto == Character.UnicodeScript.CYRILLIC || alfabeto == Character.UnicodeScript.GREEK;
            if (latin && otro) {
                throw new NombreDeCatalogoInvalido("El nombre mezcla alfabetos en una misma palabra");
            }
        }
    }
}
