package mx.rutaluvianos.catalogo.domain.valor;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;
import mx.rutaluvianos.catalogo.domain.estado.OrdenDeBusqueda;

/**
 * Lo que se pide a la búsqueda pública, ya revisado (docs/93 B6 a B14). Se arma SOLO con {@link #de}: ningún texto de la petición
 * llega a la consulta sin pasar por aquí.
 *
 * <p><strong>Qué se rechaza (400, con un texto fijo que nunca repite lo recibido):</strong> un parámetro presente pero vacío;
 * {@code q} con más caracteres que el tope, con caracteres de control (incluye NUL), invisibles o sustitutos sueltos, o con más
 * palabras que el tope; {@code categoria} y {@code zona} que no son un UUID; más filtros {@code atr} que el tope, uno mal formado
 * o dos del mismo atributo; un precio que no sea un decimal sin signo de hasta 9 enteros y 2 decimales (así «NaN», «1e9» y «-1» no
 * pasan sin crear ningún número raro), o con mínimo mayor que máximo; un orden que no sea uno de los cuatro; {@code relevancia} sin
 * texto; {@code pagina} negativa o {@code tamano} fuera de 1 al tope; y {@code pagina * tamano} más allá de lo alcanzable.</p>
 *
 * <p><strong>El texto</strong> se guarda como palabras (en NFC, sin espacios de más): cada palabra debe aparecer en el producto. El
 * plegado de mayúsculas y acentos lo hace la base con la misma función que usa para el texto guardado.</p>
 *
 * @param palabras   las palabras de {@code q} (vacío si no hubo texto)
 * @param categoriaId la categoría pedida (y sus subcategorías) o {@code null}
 * @param atributos  los filtros por atributo (como mucho el tope)
 * @param precioMin  el precio mínimo (incluido) o {@code null}
 * @param precioMax  el precio máximo (incluido) o {@code null}
 * @param zonaId     la zona pedida o {@code null}
 * @param orden      cómo se ordena (nunca {@code null})
 * @param pagina     base 0
 * @param tamano     productos por página
 */
public record ConsultaDeBusqueda(List<String> palabras, UUID categoriaId, List<FiltroDeAtributo> atributos, BigDecimal precioMin,
        BigDecimal precioMax, UUID zonaId, OrdenDeBusqueda orden, int pagina, int tamano) {

    /** Dígitos enteros que admite un precio de búsqueda (docs/93 B11) y decimales. */
    private static final String FORMA_DE_PRECIO = "^[0-9]{1,9}(\\.[0-9]{1,2})?$";
    private static final Pattern PRECIO = Pattern.compile(FORMA_DE_PRECIO);
    private static final Pattern ENTERO = Pattern.compile("^[0-9]{1,9}$");
    private static final Pattern UUID_ESTRICTO =
            Pattern.compile("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");
    /** El valor de un atributo cabe en 200 caracteres (la base lo exige al guardarlo). */
    private static final int LARGO_MAXIMO_DE_VALOR = 200;

    public ConsultaDeBusqueda {
        palabras = List.copyOf(palabras);
        atributos = List.copyOf(atributos);
        Objects.requireNonNull(orden, "El orden es obligatorio");
    }

    /** A partir de qué fila (base 0) empieza la página. */
    public long desplazamiento() {
        return (long) pagina * tamano;
    }

    /**
     * Revisa lo recibido y arma la consulta. Cada argumento es el texto crudo del parámetro ({@code null} si no vino).
     *
     * @throws SolicitudDeCatalogoInvalida si algo no cumple; el mensaje es fijo y no repite el valor
     */
    public static ConsultaDeBusqueda de(LimitesDeBusqueda limites, String texto, String categoria, List<String> atributos,
            String precioMin, String precioMax, String zona, String orden, String pagina, String tamano) {
        Objects.requireNonNull(limites, "Los topes son obligatorios");
        List<String> palabras = palabras(limites, texto);
        UUID categoriaId = uuidONulo(categoria, "La categoría no es válida");
        UUID zonaId = uuidONulo(zona, "La zona no es válida");
        List<FiltroDeAtributo> filtros = filtros(limites, atributos);
        BigDecimal minimo = precioONulo(precioMin, "El precio mínimo no es válido");
        BigDecimal maximo = precioONulo(precioMax, "El precio máximo no es válido");
        if (minimo != null && maximo != null && minimo.compareTo(maximo) > 0) {
            throw new SolicitudDeCatalogoInvalida("El precio mínimo no puede ser mayor que el máximo");
        }
        OrdenDeBusqueda ordenElegido = orden(orden, !palabras.isEmpty());
        int paginaElegida = pagina == null ? 0 : entero(pagina, "La página no es válida");
        int tamanoElegido = tamano == null ? limites.tamanoPorDefecto() : entero(tamano, "El tamaño de página no es válido");
        if (tamanoElegido < 1 || tamanoElegido > limites.tamanoMaximo()) {
            throw new SolicitudDeCatalogoInvalida("El tamaño de página no es válido");
        }
        if ((long) paginaElegida * tamanoElegido > limites.filasAlcanzables()) {
            throw new SolicitudDeCatalogoInvalida("Esa página queda fuera de lo que se puede consultar");
        }
        return new ConsultaDeBusqueda(palabras, categoriaId, filtros, minimo, maximo, zonaId, ordenElegido, paginaElegida,
                tamanoElegido);
    }

    private static List<String> palabras(LimitesDeBusqueda limites, String texto) {
        if (texto == null) {
            return List.of();
        }
        if (texto.codePointCount(0, texto.length()) > limites.largoMaximoDelTexto()) {
            throw new SolicitudDeCatalogoInvalida("El texto de búsqueda es demasiado largo");
        }
        if (TextoSeguro.tieneCaracteresRaros(texto, false)) {
            throw new SolicitudDeCatalogoInvalida("El texto de búsqueda trae caracteres que no se aceptan");
        }
        String limpio = Normalizer.normalize(texto, Normalizer.Form.NFC).strip();
        if (limpio.isEmpty()) {
            throw new SolicitudDeCatalogoInvalida("El texto de búsqueda está vacío");
        }
        List<String> palabras = new ArrayList<>();
        for (String palabra : limpio.split(" ")) {
            if (!palabra.isEmpty()) {
                palabras.add(palabra);
            }
        }
        if (palabras.size() > limites.terminosMaximos()) {
            throw new SolicitudDeCatalogoInvalida("El texto de búsqueda trae demasiadas palabras");
        }
        return palabras;
    }

    private static List<FiltroDeAtributo> filtros(LimitesDeBusqueda limites, List<String> crudos) {
        if (crudos == null || crudos.isEmpty()) {
            return List.of();
        }
        if (crudos.size() > limites.atributosMaximos()) {
            throw new SolicitudDeCatalogoInvalida("Hay demasiados filtros por atributo");
        }
        List<FiltroDeAtributo> filtros = new ArrayList<>();
        Set<UUID> vistos = new HashSet<>();
        for (String crudo : crudos) {
            int separador = crudo == null ? -1 : crudo.indexOf(':');
            if (separador < 0) {
                throw new SolicitudDeCatalogoInvalida("Un filtro por atributo no tiene la forma atributo:valor");
            }
            UUID atributoId = uuidONulo(crudo.substring(0, separador), "Un filtro por atributo no tiene un atributo válido");
            String valor = crudo.substring(separador + 1);
            if (valor.codePointCount(0, valor.length()) > LARGO_MAXIMO_DE_VALOR || TextoSeguro.tieneCaracteresRaros(valor, false)) {
                throw new SolicitudDeCatalogoInvalida("Un filtro por atributo trae un valor que no se acepta");
            }
            String limpio = Normalizer.normalize(valor, Normalizer.Form.NFC).strip();
            if (limpio.isEmpty()) {
                throw new SolicitudDeCatalogoInvalida("Un filtro por atributo no trae valor");
            }
            if (!vistos.add(atributoId)) {
                throw new SolicitudDeCatalogoInvalida("Un atributo no puede filtrarse dos veces");
            }
            filtros.add(new FiltroDeAtributo(atributoId, limpio));
        }
        return filtros;
    }

    private static OrdenDeBusqueda orden(String texto, boolean hayTexto) {
        if (texto == null) {
            return hayTexto ? OrdenDeBusqueda.RELEVANCIA : OrdenDeBusqueda.RECIENTE;
        }
        OrdenDeBusqueda orden = OrdenDeBusqueda.desdeClave(texto)
                .orElseThrow(() -> new SolicitudDeCatalogoInvalida("El orden pedido no existe"));
        if (orden == OrdenDeBusqueda.RELEVANCIA && !hayTexto) {
            throw new SolicitudDeCatalogoInvalida("Ordenar por relevancia necesita un texto de búsqueda");
        }
        return orden;
    }

    private static UUID uuidONulo(String texto, String mensaje) {
        if (texto == null) {
            return null;
        }
        if (!UUID_ESTRICTO.matcher(texto).matches()) {
            throw new SolicitudDeCatalogoInvalida(mensaje);
        }
        return UUID.fromString(texto);
    }

    private static BigDecimal precioONulo(String texto, String mensaje) {
        if (texto == null) {
            return null;
        }
        if (!PRECIO.matcher(texto).matches()) {
            throw new SolicitudDeCatalogoInvalida(mensaje);
        }
        return new BigDecimal(texto);
    }

    private static int entero(String texto, String mensaje) {
        if (!ENTERO.matcher(texto).matches()) {
            throw new SolicitudDeCatalogoInvalida(mensaje);
        }
        return Integer.parseInt(texto);
    }
}
