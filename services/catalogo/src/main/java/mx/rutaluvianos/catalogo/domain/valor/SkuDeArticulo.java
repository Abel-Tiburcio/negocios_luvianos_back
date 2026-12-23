package mx.rutaluvianos.catalogo.domain.valor;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

import mx.rutaluvianos.catalogo.domain.error.NombreDeCatalogoInvalido;

/**
 * El SKU de un artículo (docs/88 P5). Se guarda en forma canónica (NFC) y se compara por su {@linkplain #clave(String) clave}:
 * NFKC y minúsculas con {@code Locale.ROOT}, así «café» escrito de dos formas, {@code A-1} y {@code a-1}, o {@code İ} y
 * {@code i̇} son el MISMO SKU. La clave la calcula solo este tipo (la base únicamente la compara con un índice único), de modo
 * que la aplicación y el índice nunca usan funciones de plegado distintas.
 *
 * <p>Solo se aceptan letras, números, marcas combinadas y {@code - _ . / #} con espacios: un carácter «de compatibilidad»
 * (ancho completo, ligaduras) o un emoji se rechaza con 400 en vez de plegarse sin que nadie lo note.</p>
 */
public final class SkuDeArticulo {

    private static final Pattern PERMITIDO = Pattern.compile("[\\p{L}\\p{N}\\p{M} ._/#\\-]+");

    private SkuDeArticulo() {
    }

    /** El SKU en forma canónica (NFC, sin espacios en los bordes). */
    public static String de(String crudo, int largoMaximo) {
        String texto = TextoDeCatalogo.corto(crudo, largoMaximo, "El SKU");
        String canonico = Normalizer.normalize(texto, Normalizer.Form.NFC);
        if (!canonico.equals(Normalizer.normalize(canonico, Normalizer.Form.NFKC)) || !PERMITIDO.matcher(canonico).matches()) {
            throw new NombreDeCatalogoInvalido("El SKU trae caracteres que no se aceptan");
        }
        if (canonico.codePointCount(0, canonico.length()) > largoMaximo) {
            throw new NombreDeCatalogoInvalido("El SKU no puede pasar de %d caracteres".formatted(largoMaximo));
        }
        return canonico;
    }

    /** La clave de comparación: dos SKU son el mismo si y solo si tienen la misma clave. */
    public static String clave(String sku) {
        String plegado = Normalizer.normalize(sku, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        return Normalizer.normalize(plegado, Normalizer.Form.NFKC);
    }
}
