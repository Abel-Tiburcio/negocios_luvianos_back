package mx.rutaluvianos.catalogo.adapter.out.persistencia.soporte;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import mx.rutaluvianos.catalogo.domain.estado.OrdenDeBusqueda;
import mx.rutaluvianos.catalogo.domain.valor.ConsultaDeBusqueda;
import mx.rutaluvianos.catalogo.domain.valor.FiltroDeAtributo;

/**
 * Arma el SQL de la búsqueda pública (docs/93). Es la única pieza que escribe esa consulta.
 *
 * <p><strong>Qué entra al texto del SQL y qué no:</strong> solo fragmentos fijos de este archivo y números de posición
 * ({@code :t0}, {@code :a1v}...). NINGÚN valor de la petición se une al texto: todo (palabras, ids, precios, zona, página) viaja como
 * parámetro enlazado. El orden sale de una lista cerrada ({@link #orden}): el texto de la petición nunca llega a un {@code ORDER BY}.
 * El texto libre se compara con {@code strpos}, que no tiene comodines: {@code %}, {@code _} y {@code \} son texto.</p>
 *
 * <p><strong>Una sola sentencia:</strong> los candidatos se calculan una vez (un CTE usado dos veces se materializa), de ahí salen el
 * total y la página; así el total, las tarjetas y su orden son de la misma lectura. Si la página queda vacía vuelve igual una fila con
 * el total (la unión por la izquierda).</p>
 */
public final class ConstructorDeConsultaDeBusqueda {

    /** El SQL con sus parámetros enlazados (por nombre). */
    public record ConsultaSql(String sql, Map<String, Object> parametros) {
    }

    private static final String SALIDA = """
            WITH candidatos AS (
                SELECT p.id, p.nombre, p.categoria_id, p.negocio_id, n.nombre_comercial AS negocio_nombre, p.creado_en,
                       pr.desde AS precio_desde, pr.moneda AS moneda%s
                FROM catalogo.producto p
                JOIN catalogo.negocio n ON n.id = p.negocio_id AND n.estado = 'ACTIVO'
                CROSS JOIN LATERAL (
                    SELECT min(a.precio_lista) AS desde, min(a.moneda) AS moneda%s%s
                    FROM catalogo.articulo a%s
                    WHERE a.producto_id = p.id AND a.stock > a.stock_reservado
                ) pr%s
                WHERE p.estado = 'ACTIVO' AND pr.desde IS NOT NULL%s
            ),
            total AS (SELECT count(*) AS total FROM candidatos),
            pagina AS (
                SELECT * FROM candidatos ORDER BY %s LIMIT :limite OFFSET :desde
            )
            SELECT t.total, pg.id, pg.nombre, pg.categoria_id, pg.negocio_id, pg.negocio_nombre, pg.precio_desde, pg.moneda,
                   i.ruta_200, i.ruta_600
            FROM total t
            LEFT JOIN pagina pg ON true
            LEFT JOIN catalogo.imagen_producto i ON i.producto_id = pg.id AND i.principal
            ORDER BY %s
            """;

    /**
     * Los textos de cada producto, plegados UNA vez por producto (no una vez por palabra): su nombre y descripción, los nombres de sus
     * artículos con unidades y los valores de atributo del producto y de esos artículos, separados por salto de línea (una palabra
     * no puede traerlo: se rechaza al revisar la solicitud, así que nunca une dos textos). Cada palabra se compara después con
     * {@code strpos} sobre estas columnas, sin volver a tocar la base: el costo ya no crece con las palabras ni con las políticas
     * de lectura pública de artículo y valor. {@code OFFSET 0} evita que PostgreSQL pegue esas expresiones en cada lugar donde se
     * nombran (cada palabra las volvería a calcular) (revisión H1: antes cada palabra repetía esas lecturas por producto y 5,000 productos
     * con 8 palabras tardaban casi un minuto).
     */
    private static final String TEXTOS = """

                CROSS JOIN LATERAL (
                    SELECT catalogo.normalizar_busqueda(p.nombre) AS nombre_n, catalogo.normalizar_busqueda(p.descripcion) AS descripcion_n,
                           (SELECT string_agg(catalogo.normalizar_busqueda(vp.valor), chr(10))
                            FROM catalogo.valor_atributo vp WHERE vp.producto_id = p.id) AS valores_n
                    OFFSET 0
                ) tx""";

    /** Lo que se agrega a la lectura de los artículos con unidades cuando hay texto: sus nombres y los valores de sus atributos. */
    private static final String ARTICULOS_CON_TEXTO = """
            , string_agg(catalogo.normalizar_busqueda(a.nombre_articulo), chr(10)) AS articulos_n,
                           string_agg(catalogo.normalizar_busqueda(va.valor), chr(10)) AS valores_articulos_n""";

    private static final String VALORES_DE_ARTICULOS = """

                    LEFT JOIN catalogo.valor_atributo va ON va.articulo_id = a.id""";

    /** Una palabra del texto: de la base se compara plegada (mayúsculas y acentos) con la misma función del texto guardado. */
    private static final String PALABRA = "(SELECT catalogo.normalizar_busqueda(CAST(:t%d AS text)))";

    /**
     * Dónde aparece una palabra: 3 en el nombre del producto, 2 en el de un artículo con unidades, 1 en la descripción o en el
     * valor de un atributo (del producto o de un artículo con unidades) y 0 si en ninguno. Con más de 0 el producto la contiene;
     * la suma de todas las palabras es la relevancia.
     */
    private static final String DONDE_APARECE = """
            CASE
                WHEN strpos(tx.nombre_n, %1$s) > 0 THEN 3
                WHEN strpos(pr.articulos_n, %1$s) > 0 THEN 2
                WHEN strpos(tx.descripcion_n, %1$s) > 0 OR strpos(tx.valores_n, %1$s) > 0 OR strpos(pr.valores_articulos_n, %1$s) > 0 THEN 1
                ELSE 0
            END""";

    /**
     * Un filtro por atributo: los productos cuyo valor (ya plegado) del atributo, en el producto o en uno de sus artículos con
     * unidades, es el pedido. Es una unión de conjuntos que se calcula UNA vez (por el índice del atributo y el valor plegado), no una
     * consulta por producto.
     */
    private static final String ATRIBUTO = """
            AND p.id IN (
                SELECT vf%1$d.producto_id FROM catalogo.valor_atributo vf%1$d
                WHERE vf%1$d.atributo_id = CAST(:a%1$di AS uuid) AND vf%1$d.producto_id IS NOT NULL
                  AND catalogo.normalizar_busqueda(vf%1$d.valor) = (SELECT catalogo.normalizar_busqueda(CAST(:a%1$dv AS text)))
                UNION
                SELECT ag%1$d.producto_id FROM catalogo.valor_atributo vg%1$d
                JOIN catalogo.articulo ag%1$d ON ag%1$d.id = vg%1$d.articulo_id
                WHERE vg%1$d.atributo_id = CAST(:a%1$di AS uuid) AND ag%1$d.stock > ag%1$d.stock_reservado
                  AND catalogo.normalizar_busqueda(vg%1$d.valor) = (SELECT catalogo.normalizar_busqueda(CAST(:a%1$dv AS text))))
            """;

    private ConstructorDeConsultaDeBusqueda() {
    }

    /** El SQL de los ids de atributo que se pueden usar para filtrar. */
    public static String sqlDeAtributosFiltrables() {
        return """
                SELECT ac.id FROM catalogo.atributo_categoria ac WHERE ac.id IN (:ids) AND ac.visible_en_filtro
                """;
    }

    public static ConsultaSql construir(ConsultaDeBusqueda consulta) {
        Map<String, Object> parametros = new LinkedHashMap<>();
        List<String> filtros = new ArrayList<>();
        List<String> puntos = new ArrayList<>();
        for (int i = 0; i < consulta.palabras().size(); i++) {
            parametros.put("t%d".formatted(i), consulta.palabras().get(i));
            String donde = DONDE_APARECE.formatted(PALABRA.formatted(i));
            filtros.add("AND (%s) > 0".formatted(donde));
            puntos.add("(%s)".formatted(donde));
        }
        if (consulta.categoriaId() != null) {
            parametros.put("cat", consulta.categoriaId());
            filtros.add("""
                    AND p.categoria_id IN (SELECT c.id FROM catalogo.categoria c WHERE c.id = CAST(:cat AS uuid) OR c.padre_id = CAST(:cat AS uuid))""");
        }
        if (consulta.zonaId() != null) {
            parametros.put("zona", consulta.zonaId());
            filtros.add("""
                    AND EXISTS (SELECT 1 FROM catalogo.sucursal s WHERE s.negocio_id = p.negocio_id AND s.activa AND s.zona_id = CAST(:zona AS uuid))""");
        }
        List<FiltroDeAtributo> atributos = consulta.atributos();
        for (int i = 0; i < atributos.size(); i++) {
            parametros.put("a%di".formatted(i), atributos.get(i).atributoId());
            parametros.put("a%dv".formatted(i), atributos.get(i).valor());
            filtros.add(ATRIBUTO.formatted(i).strip());
        }
        String enRango = "";
        String condicionDeRango = "";
        if (consulta.precioMin() != null || consulta.precioMax() != null) {
            List<String> limites = new ArrayList<>();
            if (consulta.precioMin() != null) {
                parametros.put("pmin", consulta.precioMin());
                limites.add("a.precio_lista >= CAST(:pmin AS numeric)");
            }
            if (consulta.precioMax() != null) {
                parametros.put("pmax", consulta.precioMax());
                limites.add("a.precio_lista <= CAST(:pmax AS numeric)");
            }
            enRango = ", bool_or(%s) AS en_rango".formatted(String.join(" AND ", limites));
            condicionDeRango = " AND pr.en_rango";
        }
        parametros.put("limite", consulta.tamano());
        parametros.put("desde", consulta.desplazamiento());
        boolean conPuntos = consulta.orden() == OrdenDeBusqueda.RELEVANCIA;
        String columnaDePuntos = conPuntos ? ", %s AS puntos".formatted(String.join(" + ", puntos)) : "";
        boolean conTexto = !consulta.palabras().isEmpty();
        String sql = SALIDA.formatted(columnaDePuntos, enRango, conTexto ? ARTICULOS_CON_TEXTO : "", conTexto ? VALORES_DE_ARTICULOS : "",
                conTexto ? TEXTOS : "", condicionDeRango + filtrosConEspacio(filtros),
                orden(consulta.orden(), ""), orden(consulta.orden(), "pg."));
        return new ConsultaSql(sql, parametros);
    }

    private static String filtrosConEspacio(List<String> filtros) {
        return filtros.isEmpty() ? "" : "\n      " + String.join("\n      ", filtros);
    }

    /** El ORDER BY: lista cerrada. {@code prefijo} es el alias de la página en la consulta de salida ({@code ""} dentro de ella). */
    static String orden(OrdenDeBusqueda orden, String prefijo) {
        return switch (orden) {
            case PRECIO_ASC -> "%1$sprecio_desde ASC, %1$sid ASC".formatted(prefijo);
            case PRECIO_DESC -> "%1$sprecio_desde DESC, %1$sid ASC".formatted(prefijo);
            case RECIENTE -> "%1$screado_en DESC, %1$sid DESC".formatted(prefijo);
            case RELEVANCIA -> "%1$spuntos DESC, %1$screado_en DESC, %1$sid DESC".formatted(prefijo);
        };
    }
}
