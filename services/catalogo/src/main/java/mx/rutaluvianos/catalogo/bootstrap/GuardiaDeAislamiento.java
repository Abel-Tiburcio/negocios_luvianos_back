package mx.rutaluvianos.catalogo.bootstrap;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * El servicio <strong>no arranca</strong> si la base no garantiza el aislamiento por negocio.
 *
 * <p>La RLS no protege a quien la puede saltar. Después de migrar, comprueba del usuario con el que la
 * aplicación está conectada, <strong>contando también los roles de los que es miembro</strong> (con
 * {@code SET ROLE} un miembro actúa como ese rol):</p>
 * <ol>
 *   <li>ni él ni ningún rol del que es miembro es superusuario o tiene {@code BYPASSRLS};</li>
 *   <li>ni él ni ningún rol del que es miembro es dueño de algo de {@code catalogo} (tablas, el esquema, funciones):
 *       el dueño migra, no atiende peticiones, y quien es miembro del dueño podría apagar la RLS;</li>
 *   <li>toda tabla de {@code catalogo} tiene RLS activada <em>y forzada</em>, y no hay vistas ni tablas foráneas
 *       (una vista del dueño se saltaría las políticas);</li>
 *   <li>toda política de {@code catalogo} usa {@code catalogo.negocio_activo()} y ninguna abre con {@code OR}; la
 *       única excepción documentada es la de la auditoría, que solo deja agregar ({@code solo_agregar}, INSERT con
 *       {@code WITH CHECK (true)}: la tabla no se puede leer ni cambiar);</li>
 *   <li>las tablas globales ({@link #TABLAS_GLOBALES}) solo tienen las políticas documentadas: lectura abierta y
 *       escritura que exige {@code catalogo.admin_activo()} (solo la fija la transacción de administración);</li>
 *   <li>la aplicación no tiene más privilegios de los esperados (ver {@link #PRIVILEGIOS_ESPERADOS}): nunca
 *       {@code UPDATE}/{@code DELETE} en producto ni negocio, ni {@code SELECT}/{@code UPDATE}/{@code DELETE} en la
 *       auditoría, ni {@code CREATE} en el esquema;</li>
 *   <li>ninguna tabla con {@code negocio_id} de OTRO esquema, a la que la aplicación llegue, queda sin RLS forzada;</li>
 *   <li><strong>y también lo que debe estar</strong> (no solo lo que sobra): las tablas, el conjunto exacto de políticas
 *       de cada una (permisivas y para todos), los privilegios que la aplicación necesita, los disparadores de las
 *       categorías (existentes y habilitados), los índices únicos de nombre, los CHECK, las funciones
 *       {@code negocio_activo()} y {@code admin_activo()} (estables, con su cuerpo, sin {@code EXECUTE} para PUBLIC y con
 *       él para la aplicación) y que sigan las categorías prohibidas de arranque (nada puede borrarlas ni cambiarlas);</li>
 *   <li>V6, la búsqueda pública: las políticas {@code lectura_publica} de {@code valor_atributo} y {@code sucursal} (solo con la
 *       marca y solo lo publicado), la función de plegado {@code normalizar_busqueda} (inmutable, con su cuerpo) y los siete
 *       índices que hacen que cada filtro trabaje por índice (definición completa: columnas, orden y condición parcial).</li>
 * </ol>
 *
 * <p><strong>Mantenimiento:</strong> una tabla nueva de {@code catalogo} con privilegios para la aplicación debe
 * declararse en {@link #PRIVILEGIOS_ESPERADOS} junto con su migración; si no, el servicio no arranca (falla
 * cerrada). Los mensajes dicen qué falla, nunca la URL ni la contraseña.</p>
 */
@Component
public class GuardiaDeAislamiento implements SmartInitializingSingleton {

    private static final Logger REGISTRO = LoggerFactory.getLogger(GuardiaDeAislamiento.class);

    /** Lo único que la aplicación puede hacer en cada tabla. Una tabla que no está aquí no debe tener privilegios. */
    static final Map<String, Set<String>> PRIVILEGIOS_ESPERADOS = Map.ofEntries(
            // V3: el negocio se crea y se cambia (nunca DELETE: un negocio se suspende, no se borra).
            Map.entry("negocio", Set.of("SELECT", "INSERT", "UPDATE")),
            Map.entry("sucursal", Set.of("SELECT", "INSERT", "UPDATE")),
            // Las autorizaciones de categorías cerradas solo se agregan y se leen.
            Map.entry("negocio_categoria_autorizada", Set.of("SELECT", "INSERT")),
            // V4: el producto, sus artículos, los valores de atributo y los límites del plan se crean y se cambian; nunca DELETE
            // (un producto no se borra, se pausa).
            Map.entry("producto", Set.of("SELECT", "INSERT", "UPDATE")),
            // El UPDATE del artículo es POR COLUMNA (ver COLUMNAS_ACTUALIZABLES). stock_reservado solo desde V7, y solo con la marca de servicio (disparador).
            Map.entry("articulo", Set.of("SELECT", "INSERT", "UPDATE")),
            Map.entry("valor_atributo", Set.of("SELECT", "INSERT", "UPDATE")),
            Map.entry("limite_de_plan_negocio", Set.of("SELECT", "INSERT", "UPDATE")),
            // V5: las fotos se crean, cambian de lugar (UPDATE solo por columna: ver COLUMNAS_ACTUALIZABLES) y se borran de verdad.
            Map.entry("imagen_producto", Set.of("SELECT", "INSERT", "UPDATE", "DELETE")),
            // V7: la reserva se lee, se agrega y solo cambia de estado (UPDATE por columna: ver COLUMNAS_ACTUALIZABLES); nunca DELETE.
            Map.entry("reserva_stock", Set.of("SELECT", "INSERT", "UPDATE")),
            Map.entry("auditoria", Set.of("INSERT")),
            // Tablas GLOBALES (sin negocio_id): se leen para todos y solo las escribe el administrador (V2).
            Map.entry("categoria", Set.of("SELECT", "INSERT", "UPDATE")),
            Map.entry("atributo_categoria", Set.of("SELECT", "INSERT", "UPDATE")));

    /**
     * Las tablas globales (categorías y atributos): no son de ningún negocio, así que no usan
     * {@code negocio_activo()}. Su escritura la protegen los privilegios (nunca DELETE) y políticas que exigen
     * {@code admin_activo()}; ver {@link #POLITICAS_DE_TABLAS_GLOBALES}.
     */
    static final Set<String> TABLAS_GLOBALES = Set.of("categoria", "atributo_categoria");

    /** Las únicas políticas permitidas en una tabla global, con el comando de PostgreSQL al que se aplican. */
    private static final Map<String, String> POLITICAS_DE_TABLAS_GLOBALES = Map.of(
            "lectura_global", "r",
            "escritura_admin_insertar", "a",
            "escritura_admin_actualizar", "w");
    private static final String POLITICA_DE_LECTURA_GLOBAL = "lectura_global";

    /** La política de la auditoría que no usa {@code negocio_activo()} a propósito: solo agregar filas. */
    private static final String TABLA_DE_AUDITORIA = "auditoria";
    private static final String POLITICA_SOLO_AGREGAR = "solo_agregar";


    // ------------------------------------------------------------------ lo que DEBE estar (V1 y V2)

    /** Las políticas que debe tener cada tabla, ni una más ni una menos (el nombre y qué comando cubre). */
    private static final Map<String, Map<String, String>> POLITICAS_EXACTAS = Map.ofEntries(
            Map.entry("negocio", Map.of("aislamiento_por_negocio", "*", "lectura_admin", "r", "lectura_publica", "r",
                    "lectura_del_dueno", "r", "lectura_servicio", "r")),
            // V6: la sucursal activa de un negocio ACTIVO y los valores de atributo de lo publicado se leen solo con la marca pública.
            Map.entry("sucursal", Map.of("aislamiento_por_negocio", "*", "lectura_admin", "r", "lectura_publica", "r")),
            Map.entry("negocio_categoria_autorizada", Map.of("lectura_por_negocio", "r", "lectura_admin", "r",
                    "escritura_admin_insertar", "a")),
            // V5: la lectura pública de lo publicado solo opera con la marca de la transacción pública (publico_activo()).
            // V7: el servicio de reservas lee el producto y cambia su estado (AGOTADO) solo con la marca de servicio.
            Map.entry("producto", Map.of("aislamiento_por_negocio", "*", "lectura_publica", "r", "lectura_servicio", "r",
                    "escritura_servicio_actualizar", "w")),
            // V4: el artículo y el valor de atributo, igual que el producto; los límites se leen por negocio activo y solo
            // los escribe el administrador (insertar y actualizar), nunca la persona dueña.
            Map.entry("articulo", Map.of("aislamiento_por_negocio", "*", "lectura_publica", "r", "lectura_servicio", "r",
                    "escritura_servicio_actualizar", "w")),
            // V7: la reserva solo se ve y se escribe con la marca de servicio (ni la persona dueña ni el admin).
            Map.entry("reserva_stock", Map.of("lectura_servicio", "r", "escritura_servicio_insertar", "a",
                    "escritura_servicio_actualizar", "w")),
            Map.entry("imagen_producto", Map.of("aislamiento_por_negocio", "*", "lectura_publica", "r")),
            Map.entry("valor_atributo", Map.of("aislamiento_por_negocio", "*", "lectura_publica", "r")),
            Map.entry("limite_de_plan_negocio", Map.of("lectura_por_negocio", "r", "escritura_admin_insertar", "a",
                    "escritura_admin_actualizar", "w")),
            Map.entry("auditoria", Map.of(POLITICA_SOLO_AGREGAR, "a")),
            Map.entry("categoria", POLITICAS_DE_TABLAS_GLOBALES),
            Map.entry("atributo_categoria", POLITICAS_DE_TABLAS_GLOBALES));

    /**
     * Las políticas que NO son «por negocio activo», con su expresión exacta ya normalizada (minúsculas, sin
     * {@code catalogo.}, sin {@code ::text}, sin espacios ni paréntesis). Cada una abre una lectura concreta y nada más:
     * el admin (solo la transacción de administración fija {@code app.admin}), el público (solo negocios
     * {@code ACTIVO}) y la persona dueña (solo SUS negocios). Una política nueva, o una de estas con otra expresión
     * (por ejemplo {@code true}), hace que el servicio no arranque.
     */
    static final Map<String, String> POLITICAS_ESPECIALES = Map.ofEntries(
            Map.entry("negocio.lectura_admin", "admin_activo"),
            Map.entry("negocio.lectura_publica", "estado='activo'"),
            Map.entry("negocio.lectura_del_dueno", "usuario_dueno_id=dueno_activo"),
            Map.entry("sucursal.lectura_admin", "admin_activo"),
            // V7: el modo servicio (solo lo fija TransaccionSpring.ejecutarComoServicio tras validar un token de servicio).
            Map.entry("negocio.lectura_servicio", "servicio_activo"),
            Map.entry("producto.lectura_servicio", "servicio_activo"),
            Map.entry("producto.escritura_servicio_actualizar", "servicio_activoservicio_activo"),
            Map.entry("articulo.lectura_servicio", "servicio_activo"),
            Map.entry("articulo.escritura_servicio_actualizar", "servicio_activoservicio_activo"),
            Map.entry("reserva_stock.lectura_servicio", "servicio_activo"),
            Map.entry("reserva_stock.escritura_servicio_insertar", "servicio_activo"),
            Map.entry("reserva_stock.escritura_servicio_actualizar", "servicio_activoservicio_activo"),
            Map.entry("negocio_categoria_autorizada.lectura_admin", "admin_activo"),
            Map.entry("negocio_categoria_autorizada.escritura_admin_insertar", "admin_activoandnegocio_id=negocio_activo"),
            // Las que escriben, también completas (USING y WITH CHECK): una que dejara de comparar con el negocio activo
            // en la parte de escritura abriría escribir en cualquier negocio.
            Map.entry("negocio.aislamiento_por_negocio", "id=negocio_activoid=negocio_activo"),
            Map.entry("sucursal.aislamiento_por_negocio", "negocio_id=negocio_activonegocio_id=negocio_activo"),
            Map.entry("negocio_categoria_autorizada.lectura_por_negocio", "negocio_id=negocio_activo"),
            // V4: el producto, el artículo y el valor de atributo escriben SOLO sobre el negocio activo (USING y WITH CHECK);
            // los límites del plan se leen por negocio activo y solo los escribe el administrador, sobre el negocio activo.
            Map.entry("producto.aislamiento_por_negocio", "negocio_id=negocio_activonegocio_id=negocio_activo"),
            Map.entry("articulo.aislamiento_por_negocio", "negocio_id=negocio_activonegocio_id=negocio_activo"),
            Map.entry("valor_atributo.aislamiento_por_negocio", "negocio_id=negocio_activonegocio_id=negocio_activo"),
            // V5: la foto escribe SOLO sobre el negocio activo; lo público (producto, artículo y foto) solo se lee con la marca
            // publico_activo() y solo lo publicado: producto ACTIVO de un negocio ACTIVO y lo que cuelga de él.
            Map.entry("imagen_producto.aislamiento_por_negocio", "negocio_id=negocio_activonegocio_id=negocio_activo"),
            Map.entry("producto.lectura_publica",
                    "publico_activoandestado='activo'andexistsselect1fromnegocionwheren.id=producto.negocio_idandn.estado='activo'"),
            Map.entry("articulo.lectura_publica", "publico_activoandexistsselect1fromproductopwherep.id=articulo.producto_id"),
            Map.entry("imagen_producto.lectura_publica",
                    "publico_activoandexistsselect1fromproductopwherep.id=imagen_producto.producto_id"),
            // V6: lectura pública de la búsqueda: solo con la marca, solo lo publicado. El valor de atributo cuelga de un producto
            // público o de un artículo público; la sucursal es la ACTIVA de un negocio ACTIVO.
            Map.entry("valor_atributo.lectura_publica",
                    "publico_activoandexistsselect1fromproductopwherep.id=valor_atributo.producto_idorexistsselect1fromarticuloawherea.id=valor_atributo.articulo_id"),
            Map.entry("sucursal.lectura_publica",
                    "publico_activoandactivaandexistsselect1fromnegocionwheren.id=sucursal.negocio_idandn.estado='activo'"),
            Map.entry("limite_de_plan_negocio.lectura_por_negocio", "negocio_id=negocio_activo"),
            Map.entry("limite_de_plan_negocio.escritura_admin_insertar", "admin_activoandnegocio_id=negocio_activo"),
            Map.entry("limite_de_plan_negocio.escritura_admin_actualizar",
                    "admin_activoandnegocio_id=negocio_activoadmin_activoandnegocio_id=negocio_activo"));

    private static final String DISPARADOR_DE_CATEGORIA = "trg_categoria_reglas";
    /** Tablas cuyo UPDATE se da columna por columna: la lista EXACTA de columnas que la aplicación puede cambiar. */
    static final Map<String, Set<String>> COLUMNAS_ACTUALIZABLES = Map.of(
            "imagen_producto", Set.of("orden", "principal", "version", "actualizado_en"),
            // V7: stock_reservado se puede actualizar, pero un disparador exige la marca de servicio.
            "articulo", Set.of("sku", "sku_clave", "nombre_articulo", "precio_lista", "costo", "moneda", "stock", "unidad_venta",
                    "stock_reservado", "version", "actualizado_en"),
            // V7: de una reserva solo cambia su estado.
            "reserva_stock", Set.of("estado", "actualizado_en"));

    /**
     * Las columnas de las tablas de V4 con su tipo, nulabilidad y valor por defecto, en minúsculas. Cualquier columna de más, de
     * menos o con otro tipo ({@code numeric(12,2)} que pasa a {@code numeric}, un {@code int} que se vuelve {@code bigint}) impide
     * arrancar: el aislamiento y los topes se probaron con ESTA forma.
     */
    static final Map<String, Set<String>> COLUMNAS_ESPERADAS = Map.of(
            "producto", Set.of("id uuid not null", "negocio_id uuid not null", "categoria_id uuid", "nombre text not null",
                    "descripcion text", "peso_kg numeric(8,3)", "alto_cm numeric(8,2)", "ancho_cm numeric(8,2)",
                    "largo_cm numeric(8,2)", "es_fragil boolean not null default false",
                    "requiere_refrigeracion boolean not null default false", "estado text not null default 'borrador'::text",
                    "creado_en timestamp with time zone not null", "version bigint not null default 0",
                    "actualizado_en timestamp with time zone not null default now()"),
            "articulo", Set.of("id uuid not null", "negocio_id uuid not null", "producto_id uuid not null", "sku text not null",
                    "sku_clave text not null", "nombre_articulo text not null", "precio_lista numeric(12,2) not null",
                    "costo numeric(12,2)", "moneda text not null default 'mxn'::text", "stock integer not null default 0",
                    "stock_reservado integer not null default 0", "unidad_venta text not null", "version bigint not null default 0",
                    "creado_en timestamp with time zone not null", "actualizado_en timestamp with time zone not null"),
            "valor_atributo", Set.of("id uuid not null", "negocio_id uuid not null", "producto_id uuid", "articulo_id uuid",
                    "atributo_id uuid not null", "valor text not null", "creado_en timestamp with time zone not null",
                    "actualizado_en timestamp with time zone not null"),
            "imagen_producto", Set.of("id uuid not null", "negocio_id uuid not null", "producto_id uuid not null",
                    "orden integer not null", "principal boolean not null default false", "ruta_200 text not null",
                    "ruta_600 text not null", "ruta_1200 text not null", "bytes_200 integer not null",
                    "bytes_600 integer not null", "bytes_1200 integer not null", "version bigint not null default 0",
                    "creado_en timestamp with time zone not null", "actualizado_en timestamp with time zone not null"),
            "limite_de_plan_negocio", Set.of("negocio_id uuid not null", "max_productos integer", "max_unidades integer",
                    "max_fotos integer", "max_zonas integer", "version bigint not null default 0",
                    "creado_en timestamp with time zone not null", "actualizado_en timestamp with time zone not null"),
            "reserva_stock", Set.of("id uuid not null", "reserva_id uuid not null", "articulo_id uuid not null",
                    "negocio_id uuid not null", "pedido_id uuid not null", "cantidad integer not null",
                    "expira_en timestamp with time zone not null", "estado text not null", "servicio text not null",
                    "creado_en timestamp with time zone not null", "actualizado_en timestamp with time zone not null"));

    private static final String COLUMNAS_PRESENTES = """
            SELECT c.relname AS tabla,
                   lower(a.attname || ' ' || format_type(a.atttypid, a.atttypmod)
                         || CASE WHEN a.attnotnull THEN ' not null' ELSE '' END
                         || CASE WHEN d.adbin IS NOT NULL THEN ' default ' || pg_get_expr(d.adbin, d.adrelid) ELSE '' END) AS columna
            FROM pg_attribute a JOIN pg_class c ON c.oid = a.attrelid JOIN pg_namespace n ON n.oid = c.relnamespace
            LEFT JOIN pg_attrdef d ON d.adrelid = a.attrelid AND d.adnum = a.attnum
            WHERE n.nspname = 'catalogo' AND a.attnum > 0 AND NOT a.attisdropped AND c.relkind IN ('r', 'p')
            """;

    private static final String COLUMNAS_QUE_LA_APP_ACTUALIZA = """
            SELECT c.relname AS tabla, a.attname AS columna
            FROM pg_attribute a JOIN pg_class c ON c.oid = a.attrelid JOIN pg_namespace n ON n.oid = c.relnamespace
            WHERE n.nspname = 'catalogo' AND a.attnum > 0 AND NOT a.attisdropped AND c.relkind IN ('r', 'p')
              AND has_column_privilege(current_user, c.oid, a.attnum, 'UPDATE')
            """;

    private static final String LLAVES_FORANEAS_CON_ACCION = """
            SELECT k.conname FROM pg_constraint k JOIN pg_class c ON c.oid = k.conrelid JOIN pg_namespace n ON n.oid = c.relnamespace
            WHERE n.nspname = 'catalogo' AND k.contype = 'f' AND (k.confdeltype <> 'a' OR k.confupdtype <> 'a')
            """;

    private static final String DISPARADOR_DE_ATRIBUTO = "trg_atributo_categoria_reglas";

    /**
     * tabla, disparador, función, cuántos {@code RAISE EXCEPTION} lleva su cuerpo (cada uno es una regla) y su tipo de
     * PostgreSQL: 23 = fila + antes + insertar + actualizar; 7 = fila + antes + insertar.
     */
    private static final List<String[]> DISPARADORES = List.of(
            new String[] {"categoria", DISPARADOR_DE_CATEGORIA, "categoria_reglas", "5", "23"},
            new String[] {"atributo_categoria", DISPARADOR_DE_ATRIBUTO, "atributo_categoria_reglas", "2", "23"},
            new String[] {"negocio", "trg_negocio_reglas", "negocio_reglas", "5", "23"},
            new String[] {"negocio_categoria_autorizada", "trg_negocio_categoria_autorizada_reglas",
                    "negocio_categoria_autorizada_reglas", "1", "7"},
            new String[] {"producto", "trg_producto_reglas", "producto_reglas", "5", "23"},
            new String[] {"articulo", "trg_articulo_reglas", "articulo_reglas", "2", "23"},
            // AFTER + fila + insertar + actualizar (columna stock) = 21: AGOTADO también lo calcula la base.
            new String[] {"articulo", "trg_articulo_disponibilidad", "articulo_disponibilidad", "0", "21"},
            // V5: antes + fila + insertar + actualizar = 23; el de consistencia es un disparador de RESTRICCIÓN diferido al
            // confirmar: despues + fila + insertar + borrar + actualizar = 29.
            new String[] {"imagen_producto", "trg_imagen_producto_reglas", "imagen_producto_reglas", "1", "23"},
            new String[] {"imagen_producto", "trg_imagen_producto_consistencia", "imagen_producto_consistencia", "2", "29"},
            // V7: lo inmutable de una reserva y sus transiciones (3 reglas; antes + fila + insertar + actualizar = 23), y que
            // stock_reservado solo lo mueva el servicio (1 regla; antes + fila + actualizar = 19).
            new String[] {"reserva_stock", "trg_reserva_stock_reglas", "reserva_stock_reglas", "3", "23"},
            new String[] {"articulo", "trg_articulo_reservas", "articulo_reservas", "1", "19"});

    /** Los únicos disparadores que deben ser diferibles y estar diferidos al confirmar; todos los demás, inmediatos. */
    private static final Set<String> DISPARADORES_DIFERIDOS = Set.of("imagen_producto.trg_imagen_producto_consistencia");

    /** Los dos disparadores de V1 que hacen la auditoría inmutable: son los únicos «de más» que se permiten. */
    private static final Set<String> DISPARADORES_DE_LA_AUDITORIA = Set.of(
            "auditoria.trg_auditoria_sin_truncate", "auditoria.trg_auditoria_sin_update_delete");

    /** nombre del índice -> tabla y un fragmento que debe aparecer en su definición (único, sin condición parcial). */
    private static final Map<String, String[]> INDICES_UNICOS = Map.ofEntries(
            Map.entry("uq_categoria_nombre", new String[] {"categoria", "coalesce(padre_id, '00000000-0000-0000-0000-000000000000'::uuid), nombre_normalizado"}),
            Map.entry("uq_atributo_categoria_nombre", new String[] {"atributo_categoria", "(categoria_id, nombre_normalizado)"}),
            Map.entry("uq_sucursal_negocio", new String[] {"sucursal", "(negocio_id)"}),
            Map.entry("uq_negocio_categoria_autorizada", new String[] {"negocio_categoria_autorizada", "(negocio_id, categoria_id)"}),
            // V4: el SKU es único por negocio (sin distinguir mayúsculas) y un atributo se fija una vez por producto / artículo.
            Map.entry("uq_articulo_sku", new String[] {"articulo", "(negocio_id, sku_clave)"}),
            Map.entry("uq_valor_atributo_producto", new String[] {"valor_atributo", "(producto_id, atributo_id)"}),
            Map.entry("uq_valor_atributo_articulo", new String[] {"valor_atributo", "(articulo_id, atributo_id)"}),
            // V5: el orden de las fotos es único por producto (diferible: ver RESTRICCIONES).
            Map.entry("uq_imagen_producto_orden", new String[] {"imagen_producto", "(producto_id, orden)"}),
            // V7: un artículo se reserva una sola vez por pedido (la base garantiza la idempotencia).
            Map.entry("uq_reserva_pedido_articulo", new String[] {"reserva_stock", "(pedido_id, articulo_id)"}));

    /** nombre del índice -> tabla, columnas y condición de los índices únicos PARCIALES (una sola principal por producto). */
    private static final Map<String, String[]> INDICES_UNICOS_PARCIALES = Map.of(
            "uq_imagen_principal", new String[] {"imagen_producto", "(producto_id)", "where principal"});

    /**
     * V6: los índices de la búsqueda pública (docs/93 B25), con su definición COMPLETA (minúsculas, sin {@code catalogo.}, espacios
     * colapsados): ninguno es único y todos tienen que existir válidos y listos. Una columna cambiada, el orden o el predicado
     * parcial distinto ({@code estado = 'activo'}, {@code stock > stock_reservado}) hacen que el servicio no arranque: con otra
     * forma la consulta dejaría de trabajar por índice.
     */
    static final Map<String, String[]> INDICES_DE_BUSQUEDA = Map.ofEntries(
            Map.entry("idx_producto_publico_reciente", new String[] {"producto",
                    "create index idx_producto_publico_reciente on producto using btree (creado_en desc, id desc) where (estado = 'activo'::text)"}),
            Map.entry("idx_producto_publico_categoria", new String[] {"producto",
                    "create index idx_producto_publico_categoria on producto using btree (categoria_id, creado_en desc, id desc) where (estado = 'activo'::text)"}),
            Map.entry("idx_producto_publico_negocio", new String[] {"producto",
                    "create index idx_producto_publico_negocio on producto using btree (negocio_id) where (estado = 'activo'::text)"}),
            Map.entry("idx_articulo_disponible", new String[] {"articulo",
                    "create index idx_articulo_disponible on articulo using btree (producto_id) include (precio_lista) where (stock > stock_reservado)"}),
            Map.entry("idx_articulo_disponible_precio", new String[] {"articulo",
                    "create index idx_articulo_disponible_precio on articulo using btree (precio_lista, producto_id) where (stock > stock_reservado)"}),
            Map.entry("idx_sucursal_zona", new String[] {"sucursal",
                    "create index idx_sucursal_zona on sucursal using btree (zona_id, negocio_id) where activa"}),
            Map.entry("idx_valor_atributo_filtro", new String[] {"valor_atributo",
                    "create index idx_valor_atributo_filtro on valor_atributo using btree (atributo_id, normalizar_busqueda(valor))"}),
            // V7: la caducidad recorre lo vigente por vencer; consumir y liberar buscan por grupo; lo apartado de un artículo.
            Map.entry("idx_reserva_vencimiento", new String[] {"reserva_stock",
                    "create index idx_reserva_vencimiento on reserva_stock using btree (expira_en, id) where (estado = 'activa'::text)"}),
            Map.entry("idx_reserva_grupo", new String[] {"reserva_stock",
                    "create index idx_reserva_grupo on reserva_stock using btree (reserva_id, id)"}),
            Map.entry("idx_reserva_articulo_activa", new String[] {"reserva_stock",
                    "create index idx_reserva_articulo_activa on reserva_stock using btree (articulo_id) where (estado = 'activa'::text)"}));

    /** Restricción -> fragmentos que debe traer su definición (vacío: basta con que exista y esté validada). */
    private static final Map<String, List<String>> RESTRICCIONES = Map.ofEntries(
            Map.entry("pk_categoria", List.of()),
            Map.entry("fk_categoria_padre", List.of()),
            Map.entry("chk_categoria_estado", List.of("'abierta'", "'cerrada'", "'prohibida'")),
            Map.entry("chk_categoria_nombre", List.of("100")),
            Map.entry("chk_categoria_normalizado", List.of("nombre_normalizado")),
            Map.entry("chk_categoria_no_es_su_padre", List.of("padre_id <> id")),
            Map.entry("pk_atributo_categoria", List.of()),
            Map.entry("fk_atributo_categoria", List.of()),
            Map.entry("chk_atributo_nivel", List.of("'producto'", "'articulo'")),
            Map.entry("chk_atributo_nombre", List.of("100")),
            Map.entry("chk_atributo_normalizado", List.of("nombre_normalizado")),
            Map.entry("chk_negocio_estado", List.of("'borrador'", "'en_revision'", "'activo'", "'suspendido'")),
            Map.entry("chk_negocio_nombre_texto", List.of("120")),
            Map.entry("chk_negocio_descripcion", List.of("2000")),
            Map.entry("chk_negocio_telefono", List.of("telefono")),
            Map.entry("chk_negocio_logo", List.of("https")),
            Map.entry("chk_negocio_motivo_rechazo", List.of("'borrador'", "500")),
            Map.entry("chk_negocio_motivo_suspension", List.of("'suspendido'", "500")),
            Map.entry("pk_sucursal", List.of()),
            Map.entry("fk_sucursal_negocio", List.of()),
            Map.entry("chk_sucursal_domicilio_completo", List.of("lat", "lng")),
            Map.entry("chk_sucursal_pin_rango", List.of("90", "180")),
            Map.entry("chk_sucursal_direccion", List.of("300")),
            Map.entry("chk_sucursal_horario", List.of("28")),
            Map.entry("pk_negocio_categoria_autorizada", List.of()),
            Map.entry("fk_nca_negocio", List.of()),
            Map.entry("fk_nca_categoria", List.of()),
            Map.entry("chk_nca_evidencia", List.of("evidencia_ref")),
            // V4
            Map.entry("fk_producto_categoria", List.of()),
            Map.entry("uq_producto_id_negocio", List.of("id, negocio_id")),
            Map.entry("chk_producto_estado", List.of("'borrador'", "'activo'", "'pausado'", "'agotado'")),
            Map.entry("chk_producto_publicable", List.of("peso_kg", "alto_cm", "ancho_cm", "largo_cm", "categoria_id")),
            Map.entry("chk_producto_nombre_texto", List.of("200")),
            Map.entry("chk_producto_descripcion", List.of("2000")),
            Map.entry("pk_articulo", List.of()),
            Map.entry("uq_articulo_id_negocio", List.of("id, negocio_id")),
            Map.entry("fk_articulo_negocio", List.of()),
            Map.entry("fk_articulo_producto", List.of("producto_id, negocio_id")),
            Map.entry("pk_valor_atributo", List.of()),
            Map.entry("fk_valor_atributo_negocio", List.of()),
            Map.entry("fk_valor_atributo_producto", List.of("producto_id, negocio_id")),
            Map.entry("fk_valor_atributo_articulo", List.of("articulo_id, negocio_id")),
            Map.entry("fk_valor_atributo_atributo", List.of()),
            Map.entry("pk_limite_de_plan_negocio", List.of()),
            Map.entry("fk_limite_de_plan_negocio", List.of()),
            // V5
            Map.entry("pk_imagen_producto", List.of()),
            Map.entry("fk_imagen_negocio", List.of()),
            Map.entry("fk_imagen_producto", List.of("producto_id, negocio_id")),
            Map.entry("uq_imagen_producto_orden", List.of("unique (producto_id, orden) deferrable")),
            Map.entry("chk_imagen_orden", List.of("1", "5")),
            Map.entry("chk_imagen_bytes", List.of("bytes_200", "bytes_600", "bytes_1200")),
            Map.entry("chk_imagen_rutas", List.of("_200.webp", "_600.webp", "_1200.webp")),
            Map.entry("pk_reserva_stock", List.of()),
            Map.entry("fk_reserva_negocio", List.of()),
            Map.entry("fk_reserva_articulo", List.of("articulo_id, negocio_id")));

    /**
     * Función de reglas de V3 -> md5 de su cuerpo con espacios colapsados y en minúsculas. Contar los
     * {@code RAISE EXCEPTION} no basta: cambiar una condición ({@code IN ('ACTIVO','BORRADOR')} por otra) no cambia la
     * cuenta. Si se edita la migración V3, se recalcula con
     * {@code md5(regexp_replace(lower(btrim(prosrc)), '\\s+', ' ', 'g'))}.
     */
    private static final Map<String, String> CUERPOS_DE_REGLAS = Map.ofEntries(
            Map.entry("negocio_reglas", "4370987b49ccf36e34d2c9a9691be4a6"),
            Map.entry("negocio_categoria_autorizada_reglas", "558bcf76904c7dbf1f52d9b3ec090682"),
            // V4: la máquina de estados del producto (con AGOTADO calculado) y las reglas del artículo. Si se edita la V4,
            // se recalculan con la misma fórmula de arriba.
            Map.entry("producto_reglas", "59fc4fbc007732f8360cd9a9075a3167"),
            Map.entry("articulo_reglas", "cc1b99b85f4783a4acde7937c3fc0fb4"),
            Map.entry("articulo_disponibilidad", "f03cb92eb78673548caa73c77ecb57dc"),
            // V5: lo inmutable de una foto y la consistencia (una principal, orden 1..n) que se comprueba al confirmar.
            Map.entry("imagen_producto_reglas", "46cacc0f9356346b667a29e02d0b3151"),
            Map.entry("imagen_producto_consistencia", "e319457c14db441375a908f727be5e9f"),
            // V6: el plegado de mayúsculas y acentos de la búsqueda. También la usa un índice: cambiar su cuerpo cambiaría lo que el
            // índice guardó. Se recalcula con la misma fórmula si se edita la V6.
            Map.entry("normalizar_busqueda", "66ef34cdefd45d9cd2844708f3bfda2f"),
            // V7: las transiciones de una reserva y la marca de servicio para mover lo reservado.
            Map.entry("reserva_stock_reglas", "2a4047b9a4bab12821ee61be413e7253"),
            Map.entry("articulo_reservas", "fa9507053fe7be707aa6f6b74045677e"));

    /** Los CHECK de V3 (y el nombre de V1) con su definición COMPLETA, en minúsculas y con espacios colapsados. */
    private static final Map<String, String> DEFINICIONES_COMPLETAS = Map.ofEntries(
            Map.entry("chk_nca_evidencia", "check (((btrim(evidencia_ref) <> ''::text) and (char_length(evidencia_ref) <= 500) and (evidencia_ref !~ '[[:cntrl:]]'::text)))"),
            Map.entry("chk_negocio_descripcion", "check (((descripcion is null) or ((char_length(descripcion) <= 2000) and (descripcion !~ '[\\x01-\\x08\\x0b\\x0c\\x0e-\\x1f\\x7f]'::text))))"),
            Map.entry("chk_negocio_estado", "check ((estado = any (array['borrador'::text, 'en_revision'::text, 'activo'::text, 'suspendido'::text])))"),
            Map.entry("chk_negocio_logo", "check (((logo_url is null) or ((logo_url ~ '^https://[^[:space:][:cntrl:]]+$'::text) and (char_length(logo_url) <= 500))))"),
            Map.entry("chk_negocio_motivo_rechazo", "check (((motivo_rechazo is null) or ((estado = 'borrador'::text) and (btrim(motivo_rechazo) <> ''::text) and (char_length(motivo_rechazo) <= 500))))"),
            Map.entry("chk_negocio_motivo_suspension", "check ((((estado = 'suspendido'::text) and (motivo_suspension is not null) and (btrim(motivo_suspension) <> ''::text) and (char_length(motivo_suspension) <= 500)) or ((estado <> 'suspendido'::text) and (motivo_suspension is null))))"),
            Map.entry("chk_negocio_nombre_texto", "check (((char_length(btrim(nombre_comercial)) <= 120) and (nombre_comercial !~ '[[:cntrl:]]'::text)))"),
            Map.entry("chk_negocio_telefono", "check (((telefono is null) or (telefono ~ '^\\+?[0-9]{10,15}$'::text)))"),
            Map.entry("chk_sucursal_direccion", "check (((direccion is null) or ((btrim(direccion) <> ''::text) and (char_length(direccion) <= 300) and (direccion !~ '[[:cntrl:]]'::text))))"),
            Map.entry("chk_sucursal_domicilio_completo", "check ((((direccion is null) and (lat is null) and (lng is null)) or ((direccion is not null) and (lat is not null) and (lng is not null))))"),
            Map.entry("chk_sucursal_horario", "check (((horario is null) or ((jsonb_typeof(horario) = 'array'::text) and ((jsonb_array_length(horario) >= 1) and (jsonb_array_length(horario) <= 28)))))"),
            Map.entry("chk_sucursal_pin_rango", "check ((((lat is null) or ((lat >= ('-90'::integer)::numeric) and (lat <= (90)::numeric))) and ((lng is null) or ((lng >= ('-180'::integer)::numeric) and (lng <= (180)::numeric)))))"),
            // V4: el dinero, el stock y los límites. Aquí no basta con «tiene un 0»: se compara la definición entera.
            Map.entry("chk_articulo_precio", "check (((precio_lista > (0)::numeric) and (precio_lista <> 'nan'::numeric)))"),
            Map.entry("chk_articulo_costo", "check (((costo is null) or ((costo >= (0)::numeric) and (costo <> 'nan'::numeric))))"),
            Map.entry("chk_articulo_moneda", "check ((moneda = 'mxn'::text))"),
            Map.entry("chk_articulo_stock", "check (((stock >= 0) and (stock_reservado >= 0) and (stock_reservado <= stock)))"),
            Map.entry("chk_articulo_sku", "check (((btrim(sku) <> ''::text) and (char_length(sku) <= 64) and (sku !~ '[[:cntrl:]]'::text)))"),
            Map.entry("chk_articulo_sku_clave", "check (((btrim(sku_clave) <> ''::text) and (char_length(sku_clave) <= 128) and (sku_clave !~ '[[:cntrl:]]'::text)))"),
            Map.entry("chk_articulo_nombre", "check (((btrim(nombre_articulo) <> ''::text) and (char_length(nombre_articulo) <= 200) and (nombre_articulo !~ '[[:cntrl:]]'::text)))"),
            Map.entry("chk_articulo_unidad", "check (((btrim(unidad_venta) <> ''::text) and (char_length(unidad_venta) <= 30) and (unidad_venta !~ '[[:cntrl:]]'::text)))"),
            Map.entry("chk_valor_atributo_dueno", "check (((producto_id is null) <> (articulo_id is null)))"),
            Map.entry("chk_valor_atributo_valor", "check (((btrim(valor) <> ''::text) and (char_length(valor) <= 200) and (valor !~ '[[:cntrl:]]'::text)))"),
            Map.entry("chk_limite_de_plan_valores", "check ((((max_productos is null) or (max_productos >= 0)) and ((max_unidades is null) or (max_unidades >= 0)) and ((max_fotos is null) or (max_fotos >= 0)) and ((max_zonas is null) or (max_zonas >= 0))))"),
            Map.entry("chk_producto_nombre_texto", "check (((char_length(btrim(nombre)) <= 200) and (nombre !~ '[[:cntrl:]]'::text)))"),
            Map.entry("chk_producto_descripcion", "check (((descripcion is null) or ((char_length(descripcion) <= 2000) and (descripcion !~ '[\\x01-\\x08\\x0b\\x0c\\x0e-\\x1f\\x7f]'::text))))"),
            Map.entry("chk_producto_publicable", "check (((estado = 'borrador'::text) or ((peso_kg is not null) and (alto_cm is not null) and (ancho_cm is not null) and (largo_cm is not null) and (categoria_id is not null))))"),
            Map.entry("chk_producto_medidas", "check ((((peso_kg is null) or (peso_kg > (0)::numeric)) and ((alto_cm is null) or (alto_cm > (0)::numeric)) and ((ancho_cm is null) or (ancho_cm > (0)::numeric)) and ((largo_cm is null) or (largo_cm > (0)::numeric))))"),
            Map.entry("chk_imagen_orden", "check (((orden >= 1) and (orden <= 5)))"),
            Map.entry("chk_imagen_bytes", "check (((bytes_200 > 0) and (bytes_600 > 0) and (bytes_1200 > 0)))"),
            Map.entry("chk_imagen_rutas", "check (((ruta_200 = ((((negocio_id)::text || '/'::text) || (id)::text) || '_200.webp'::text)) and (ruta_600 = ((((negocio_id)::text || '/'::text) || (id)::text) || '_600.webp'::text)) and (ruta_1200 = ((((negocio_id)::text || '/'::text) || (id)::text) || '_1200.webp'::text))))"),
            Map.entry("chk_producto_estado", "check ((estado = any (array['borrador'::text, 'activo'::text, 'pausado'::text, 'agotado'::text])))"),
            // V7: la reserva: cantidad positiva, estados, vigencia hacia adelante y el nombre del servicio.
            Map.entry("chk_reserva_cantidad", "check ((cantidad > 0))"),
            Map.entry("chk_reserva_estado", "check ((estado = any (array['activa'::text, 'consumida'::text, 'liberada'::text])))"),
            Map.entry("chk_reserva_vigencia", "check ((expira_en > creado_en))"),
            Map.entry("chk_reserva_servicio", "check (((btrim(servicio) <> ''::text) and (char_length(servicio) <= 64) and (servicio !~ '[[:cntrl:]]'::text)))"));

    /** Las funciones de las que dependen las políticas: estables, sin privilegios de dueño y con este cuerpo. */
    private static final Map<String, String> FUNCIONES_DE_POLITICAS = Map.of(
            "dueno_activo", "select nullif(current_setting('app.dueno_id', true), '')::uuid",
            "admin_activo", "select coalesce(current_setting('app.admin', true), '') = 'true'",
            "negocio_activo", "select nullif(current_setting('app.negocio_id', true), '')::uuid",
            // V5: la marca de lectura pública de la transacción (solo la fija TransaccionSpring.ejecutarComoPublico).
            "publico_activo", "select coalesce(current_setting('app.publico', true), '') = 'true'",
            // V7: la marca de servicio de la transacción (solo la fija TransaccionSpring.ejecutarComoServicio).
            "servicio_activo", "select coalesce(current_setting('app.servicio', true), '') = 'true'");

    private static final String TABLAS_QUE_EXISTEN = """
            SELECT c.relname FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
            WHERE n.nspname = 'catalogo' AND c.relkind IN ('r', 'p')
            """;

    private static final String POLITICAS_DETALLE = """
            SELECT c.relname AS tabla, p.polname AS politica, p.polcmd AS comando, p.polpermissive AS permisiva,
                   (p.polroles = '{0}'::oid[]) AS para_todos
            FROM pg_policy p JOIN pg_class c ON c.oid = p.polrelid JOIN pg_namespace n ON n.oid = c.relnamespace
            WHERE n.nspname = 'catalogo'
            """;

    private static final String DISPARADORES_PRESENTES = """
            SELECT c.relname AS tabla, t.tgname AS disparador, t.tgenabled AS habilitado, t.tgtype AS tipo,
                   p.proname AS funcion, (t.tgqual IS NOT NULL) AS con_condicion,
                   t.tgdeferrable AS diferible, t.tginitdeferred AS diferido,
                   coalesce((SELECT string_agg(a.attname::text, ',' ORDER BY a.attname::text) FROM pg_attribute a
                             WHERE a.attrelid = t.tgrelid AND a.attnum = ANY (t.tgattr::int2[])), '') AS columnas,
                   (length(p.prosrc) - length(replace(lower(p.prosrc), 'raise exception', ''))) / 15 AS reglas
            FROM pg_trigger t JOIN pg_class c ON c.oid = t.tgrelid JOIN pg_namespace n ON n.oid = c.relnamespace
            JOIN pg_proc p ON p.oid = t.tgfoid
            WHERE n.nspname = 'catalogo' AND NOT t.tgisinternal
            """;

    private static final String INDICES_PRESENTES = """
            SELECT i.relname AS indice, c.relname AS tabla, x.indisunique AS unico, x.indisvalid AS valido,
                   x.indisready AS listo, (x.indpred IS NOT NULL) AS parcial,
                   lower(pg_get_indexdef(x.indexrelid)) AS definicion
            FROM pg_index x JOIN pg_class i ON i.oid = x.indexrelid JOIN pg_class c ON c.oid = x.indrelid
            JOIN pg_namespace n ON n.oid = c.relnamespace
            WHERE n.nspname = 'catalogo'
            """;

    /** Las reglas ({@code CREATE RULE}) de las tablas: ninguna es legítima (las vistas, que no hay, llevan {@code _RETURN}). */
    private static final String REGLAS_PRESENTES = """
            SELECT c.relname || '.' || r.rulename
            FROM pg_rewrite r JOIN pg_class c ON c.oid = r.ev_class JOIN pg_namespace n ON n.oid = c.relnamespace
            WHERE n.nspname = 'catalogo' AND r.rulename <> '_RETURN'
            """;

    /**
     * Las columnas de {@code UPDATE OF} de cada disparador, separadas por coma y ordenadas; el que no está aquí no lleva lista
     * (vigila todo el {@code UPDATE}). Un disparador recreado con otra lista dejaría de vigilar lo que protege.
     */
    private static final Map<String, String> COLUMNAS_DE_DISPARADORES = Map.of("articulo.trg_articulo_disponibilidad", "stock");

    /** Las únicas restricciones diferibles (V5: el orden de las fotos se reordena dentro de una transacción). */
    private static final Set<String> RESTRICCIONES_DIFERIBLES = Set.of("uq_imagen_producto_orden");

    private static final String RESTRICCIONES_PRESENTES = """
            SELECT k.conname AS nombre, k.convalidated AS validada, k.condeferrable AS diferible, k.contype AS tipo,
                   regexp_replace(lower(pg_get_constraintdef(k.oid)), '\\s+', ' ', 'g') AS definicion
            FROM pg_constraint k JOIN pg_class c ON c.oid = k.conrelid JOIN pg_namespace n ON n.oid = c.relnamespace
            WHERE n.nspname = 'catalogo'
            """;

    private static final String FUNCIONES_PRESENTES = """
            SELECT p.proname AS nombre, p.provolatile AS volatilidad, p.prosecdef AS con_privilegios_de_dueno,
                   (p.proconfig IS NULL) AS sin_configuracion, p.proparallel AS paralelismo,
                   p.pronargs AS argumentos, p.prorettype::regtype::text AS devuelve,
                   regexp_replace(lower(btrim(p.prosrc)), '\\s+', ' ', 'g') AS cuerpo,
                   md5(regexp_replace(lower(btrim(p.prosrc)), '\\s+', ' ', 'g')) AS cuerpo_md5,
                   has_function_privilege(current_user, p.oid, 'EXECUTE') AS la_aplicacion_ejecuta,
                   EXISTS (SELECT 1 FROM aclexplode(coalesce(p.proacl, acldefault('f', p.proowner))) a
                           WHERE a.grantee = 0 AND a.privilege_type = 'EXECUTE') AS publico_ejecuta
            FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace
            WHERE n.nspname = 'catalogo'
            """;

    private static final String PRIVILEGIO_EFECTIVO = """
            SELECT has_table_privilege(current_user, ('catalogo.' || quote_ident(?))::regclass, ?)
            """;

    private static final String PROHIBIDAS_DE_ARRANQUE = """
            SELECT count(*) FROM catalogo.categoria WHERE estado_apertura = 'PROHIBIDA'
            """;

    private static final String ROLES_QUE_SE_SALTAN_LA_RLS = """
            SELECT r.rolname FROM pg_roles r
            WHERE pg_has_role(current_user, r.oid, 'MEMBER') AND (r.rolsuper OR r.rolbypassrls)
            """;

    private static final String OBJETOS_DE_MIS_ROLES = """
            SELECT c.relname FROM pg_class c
            JOIN pg_namespace n ON n.oid = c.relnamespace
            WHERE n.nspname = 'catalogo' AND pg_has_role(current_user, c.relowner, 'MEMBER')
            UNION ALL
            SELECT n.nspname FROM pg_namespace n
            WHERE n.nspname = 'catalogo' AND pg_has_role(current_user, n.nspowner, 'MEMBER')
            UNION ALL
            SELECT p.proname FROM pg_proc p
            JOIN pg_namespace n ON n.oid = p.pronamespace
            WHERE n.nspname = 'catalogo' AND pg_has_role(current_user, p.proowner, 'MEMBER')
            """;

    private static final String TABLAS_SIN_RLS_FORZADA = """
            SELECT c.relname FROM pg_class c
            JOIN pg_namespace n ON n.oid = c.relnamespace
            WHERE n.nspname = 'catalogo' AND c.relkind IN ('r', 'p')
              AND c.relname <> 'flyway_schema_history'
              AND NOT (c.relrowsecurity AND c.relforcerowsecurity)
            """;

    private static final String VISTAS_Y_FORANEAS = """
            SELECT c.relname FROM pg_class c
            JOIN pg_namespace n ON n.oid = c.relnamespace
            WHERE n.nspname = 'catalogo' AND c.relkind IN ('v', 'm', 'f')
            """;

    private static final String POLITICAS = """
            SELECT c.relname AS tabla, p.polname AS politica, p.polcmd AS comando,
                   concat_ws(' ', pg_get_expr(p.polqual, p.polrelid), pg_get_expr(p.polwithcheck, p.polrelid)) AS expresion
            FROM pg_policy p
            JOIN pg_class c ON c.oid = p.polrelid
            JOIN pg_namespace n ON n.oid = c.relnamespace
            WHERE n.nspname = 'catalogo'
            """;

    private static final String PRIVILEGIOS = """
            SELECT c.relname AS tabla, priv AS privilegio
            FROM pg_class c
            JOIN pg_namespace n ON n.oid = c.relnamespace,
                 unnest(ARRAY['SELECT', 'INSERT', 'UPDATE', 'DELETE', 'TRUNCATE', 'REFERENCES', 'TRIGGER']) AS priv
            WHERE n.nspname = 'catalogo' AND c.relkind IN ('r', 'p') AND c.relname <> 'flyway_schema_history'
              AND (has_table_privilege(current_user, c.oid, priv)
                   OR (priv IN ('SELECT', 'INSERT', 'UPDATE', 'REFERENCES')
                       AND has_any_column_privilege(current_user, c.oid, priv)))
            """;

    private static final String PUEDE_CREAR_EN_EL_ESQUEMA = """
            SELECT has_schema_privilege(current_user, 'catalogo', 'CREATE')
            """;

    private static final String TABLAS_DE_OTROS_ESQUEMAS_SIN_RLS = """
            SELECT n.nspname || '.' || c.relname FROM pg_class c
            JOIN pg_namespace n ON n.oid = c.relnamespace
            JOIN pg_attribute a ON a.attrelid = c.oid AND a.attname = 'negocio_id' AND NOT a.attisdropped
            WHERE c.relkind IN ('r', 'p', 'v', 'm', 'f')
              AND n.nspname NOT IN ('catalogo', 'pg_catalog', 'information_schema') AND n.nspname NOT LIKE 'pg_toast%'
              AND (has_table_privilege(current_user, c.oid, 'SELECT')
                   OR has_any_column_privilege(current_user, c.oid, 'SELECT')
                   OR has_any_column_privilege(current_user, c.oid, 'INSERT')
                   OR has_any_column_privilege(current_user, c.oid, 'UPDATE')
                   OR has_table_privilege(current_user, c.oid, 'DELETE'))
              AND NOT (c.relkind IN ('r', 'p') AND c.relrowsecurity AND c.relforcerowsecurity)
            """;

    private static final String MENSAJE_BYPASS =
            "El usuario de base de datos de la aplicacion es superusuario o tiene BYPASSRLS (o es miembro de un rol que lo es): se salta el aislamiento por negocio. Usa un usuario miembro de catalogo_aplicacion";

    private static final String MENSAJE_DUENO =
            "El usuario de base de datos de la aplicacion es dueno de objetos de catalogo (o miembro de su dueno): debe conectarse con un usuario que NO sea dueno (el dueno solo migra)";

    private final JdbcTemplate jdbc;

    public GuardiaDeAislamiento(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void afterSingletonsInstantiated() {
        if (!jdbc.queryForList(ROLES_QUE_SE_SALTAN_LA_RLS, String.class).isEmpty()) {
            throw new IllegalStateException(MENSAJE_BYPASS);
        }
        if (!jdbc.queryForList(OBJETOS_DE_MIS_ROLES, String.class).isEmpty()) {
            throw new IllegalStateException(MENSAJE_DUENO);
        }
        List<String> sinRls = jdbc.queryForList(TABLAS_SIN_RLS_FORZADA, String.class);
        if (!sinRls.isEmpty()) {
            throw new IllegalStateException("Tablas de catalogo sin RLS activada y forzada: %s".formatted(sinRls));
        }
        List<String> vistas = jdbc.queryForList(VISTAS_Y_FORANEAS, String.class);
        if (!vistas.isEmpty()) {
            throw new IllegalStateException(
                    "Catalogo no admite vistas ni tablas foraneas (una vista del dueno se salta la RLS): %s".formatted(vistas));
        }
        comprobarPoliticas();
        comprobarPrivilegios();
        comprobarQueEstaLoNecesario();
        comprobarPrivilegiosNecesarios();
        comprobarLaSemilla();
        List<String> otrasTablas = jdbc.queryForList(TABLAS_DE_OTROS_ESQUEMAS_SIN_RLS, String.class);
        if (!otrasTablas.isEmpty()) {
            throw new IllegalStateException(
                    "Hay tablas con negocio_id fuera de catalogo, accesibles para la aplicacion y sin RLS forzada: %s"
                            .formatted(otrasTablas));
        }
        REGISTRO.info("Aislamiento por negocio verificado: usuario sin BYPASSRLS, no dueno, RLS forzada, politicas por negocio y privilegios minimos");
    }

    /** Lo que debe existir: si falta algo, el aislamiento no es el que se probó, y el servicio no arranca. */
    private void comprobarQueEstaLoNecesario() {
        List<String> faltan = new ArrayList<>();
        Set<String> tablas = new TreeSet<>(jdbc.queryForList(TABLAS_QUE_EXISTEN, String.class));
        PRIVILEGIOS_ESPERADOS.keySet().stream().filter(t -> !tablas.contains(t)).forEach(t -> faltan.add("tabla %s".formatted(t)));
        comprobarPoliticasPresentes(faltan);
        comprobarDisparadores(faltan);
        comprobarIndices(faltan);
        comprobarRestricciones(faltan);
        comprobarFunciones(faltan);
        comprobarColumnas(faltan);
        jdbc.queryForList(LLAVES_FORANEAS_CON_ACCION, String.class)
                .forEach(k -> faltan.add("llave foranea con ON DELETE/UPDATE distinto de NO ACTION %s".formatted(k)));
        if (!faltan.isEmpty()) {
            throw new IllegalStateException("Falta en la base de catalogo lo que protege el aislamiento: %s".formatted(faltan));
        }
    }

    /** Las prohibidas de arranque no se pueden borrar ni cambiar: si no queda ninguna, la semilla no corrió o la borraron. */
    private void comprobarLaSemilla() {
        if (Long.valueOf(0L).equals(jdbc.queryForObject(PROHIBIDAS_DE_ARRANQUE, Long.class))) {
            throw new IllegalStateException(
                    "Falta en la base de catalogo lo que protege el aislamiento: [categorias prohibidas de arranque]");
        }
    }

    private void comprobarPoliticasPresentes(List<String> faltan) {
        Map<String, Map<String, Map<String, Object>>> presentes = new TreeMap<>();
        for (Map<String, Object> fila : jdbc.queryForList(POLITICAS_DETALLE)) {
            presentes.computeIfAbsent((String) fila.get("tabla"), t -> new TreeMap<>()).put((String) fila.get("politica"), fila);
        }
        POLITICAS_EXACTAS.forEach((tabla, esperadas) -> {
            Map<String, Map<String, Object>> deLaTabla = presentes.getOrDefault(tabla, Map.of());
            esperadas.forEach((nombre, comando) -> {
                Map<String, Object> fila = deLaTabla.get(nombre);
                boolean buena = fila != null && Boolean.TRUE.equals(fila.get("permisiva")) && Boolean.TRUE.equals(fila.get("para_todos"))
                        && comando.equals(String.valueOf(fila.get("comando")));
                if (!buena) {
                    faltan.add("politica %s.%s".formatted(tabla, nombre));
                }
            });
            deLaTabla.keySet().stream().filter(n -> !esperadas.containsKey(n))
                    .forEach(n -> faltan.add("politica de mas %s.%s".formatted(tabla, n)));
        });
    }

    private void comprobarDisparadores(List<String> faltan) {
        List<Map<String, Object>> presentes = jdbc.queryForList(DISPARADORES_PRESENTES);
        for (Map<String, Object> t : presentes) {
            boolean esperado = DISPARADORES.stream()
                    .anyMatch(d -> d[0].equals(t.get("tabla")) && d[1].equals(t.get("disparador")))
                    || DISPARADORES_DE_LA_AUDITORIA.contains("%s.%s".formatted(t.get("tabla"), t.get("disparador")));
            if (!esperado) {
                faltan.add("disparador de mas %s.%s".formatted(t.get("tabla"), t.get("disparador")));
            }
        }
        for (String[] esperado : DISPARADORES) {
            boolean bueno = presentes.stream().anyMatch(t -> esperado[0].equals(t.get("tabla")) && esperado[1].equals(t.get("disparador"))
                    && "O".equals(String.valueOf(t.get("habilitado")))
                    // el tipo es fila (1) + antes (2) + insertar (4) + actualizar (16), según el disparador
                    && Integer.parseInt(esperado[4]) == ((Number) t.get("tipo")).intValue()
                    && esperado[2].equals(t.get("funcion")) && Boolean.FALSE.equals(t.get("con_condicion"))
                    && Boolean.valueOf(DISPARADORES_DIFERIDOS.contains("%s.%s".formatted(esperado[0], esperado[1])))
                            .equals(t.get("diferible"))
                    && Boolean.valueOf(DISPARADORES_DIFERIDOS.contains("%s.%s".formatted(esperado[0], esperado[1])))
                            .equals(t.get("diferido"))
                    && Integer.parseInt(esperado[3]) == ((Number) t.get("reglas")).intValue()
                    && COLUMNAS_DE_DISPARADORES.getOrDefault("%s.%s".formatted(esperado[0], esperado[1]), "").equals(t.get("columnas")));
            if (!bueno) {
                faltan.add("disparador %s.%s".formatted(esperado[0], esperado[1]));
            }
        }
    }

    private void comprobarIndices(List<String> faltan) {
        List<Map<String, Object>> presentes = jdbc.queryForList(INDICES_PRESENTES);
        INDICES_UNICOS.forEach((nombre, esperado) -> {
            boolean bueno = presentes.stream().anyMatch(i -> nombre.equals(i.get("indice")) && esperado[0].equals(i.get("tabla"))
                    && Boolean.TRUE.equals(i.get("unico")) && Boolean.TRUE.equals(i.get("valido"))
                    && Boolean.TRUE.equals(i.get("listo")) && Boolean.FALSE.equals(i.get("parcial"))
                    && String.valueOf(i.get("definicion")).contains(esperado[1]));
            if (!bueno) {
                faltan.add("indice unico %s".formatted(nombre));
            }
        });
        INDICES_DE_BUSQUEDA.forEach((nombre, esperado) -> {
            boolean bueno = presentes.stream().anyMatch(i -> nombre.equals(i.get("indice")) && esperado[0].equals(i.get("tabla"))
                    && Boolean.FALSE.equals(i.get("unico")) && Boolean.TRUE.equals(i.get("valido"))
                    && Boolean.TRUE.equals(i.get("listo"))
                    && esperado[1].equals(String.valueOf(i.get("definicion")).replace("catalogo.", "").replaceAll("\\s+", " ")));
            if (!bueno) {
                faltan.add("indice de busqueda %s".formatted(nombre));
            }
        });
        INDICES_UNICOS_PARCIALES.forEach((nombre, esperado) -> {
            boolean bueno = presentes.stream().anyMatch(i -> nombre.equals(i.get("indice")) && esperado[0].equals(i.get("tabla"))
                    && Boolean.TRUE.equals(i.get("unico")) && Boolean.TRUE.equals(i.get("valido"))
                    && Boolean.TRUE.equals(i.get("listo")) && Boolean.TRUE.equals(i.get("parcial"))
                    && String.valueOf(i.get("definicion")).contains(esperado[1])
                    && String.valueOf(i.get("definicion")).endsWith(esperado[2]));
            if (!bueno) {
                faltan.add("indice unico parcial %s".formatted(nombre));
            }
        });
    }

    private void comprobarRestricciones(List<String> faltan) {
        List<Map<String, Object>> presentes = jdbc.queryForList(RESTRICCIONES_PRESENTES);
        DEFINICIONES_COMPLETAS.forEach((nombre, definicion) -> {
            boolean buena = presentes.stream().anyMatch(k -> nombre.equals(k.get("nombre")) && Boolean.TRUE.equals(k.get("validada"))
                    && definicion.equals(k.get("definicion")));
            if (!buena) {
                faltan.add("restriccion completa %s".formatted(nombre));
            }
        });
        // Una llave foránea o un CHECK diferido se comprobaría al confirmar, no al escribir: solo se permite la de las fotos.
        presentes.stream()
                .filter(k -> Boolean.TRUE.equals(k.get("diferible")) && !"t".equals(String.valueOf(k.get("tipo")))
                        && !RESTRICCIONES_DIFERIBLES.contains(String.valueOf(k.get("nombre"))))
                .forEach(k -> faltan.add("restriccion diferible de mas %s".formatted(k.get("nombre"))));
        jdbc.queryForList(REGLAS_PRESENTES, String.class).forEach(r -> faltan.add("regla de mas %s".formatted(r)));
        RESTRICCIONES.forEach((nombre, fragmentos) -> {
            boolean buena = presentes.stream().anyMatch(k -> nombre.equals(k.get("nombre")) && Boolean.TRUE.equals(k.get("validada"))
                    && fragmentos.stream().allMatch(f -> String.valueOf(k.get("definicion")).contains(f)));
            if (!buena) {
                faltan.add("restriccion %s".formatted(nombre));
            }
        });
    }

    private void comprobarFunciones(List<String> faltan) {
        List<Map<String, Object>> presentes = jdbc.queryForList(FUNCIONES_PRESENTES);
        FUNCIONES_DE_POLITICAS.forEach((nombre, cuerpo) -> {
            boolean buena = presentes.stream().anyMatch(f -> nombre.equals(f.get("nombre"))
                    && "s".equals(String.valueOf(f.get("volatilidad")))
                    && Boolean.FALSE.equals(f.get("con_privilegios_de_dueno")) && Boolean.TRUE.equals(f.get("sin_configuracion"))
                    && ((Number) f.get("argumentos")).intValue() == 0
                    && cuerpo.equals(f.get("cuerpo"))
                    && Boolean.TRUE.equals(f.get("la_aplicacion_ejecuta"))
                    && Boolean.FALSE.equals(f.get("publico_ejecuta")));
            if (!buena) {
                faltan.add("funcion %s()".formatted(nombre));
            }
        });
        // V6: la función de plegado es IMMUTABLE (la usa un índice), de un texto, devuelve texto, sin privilegios de dueño y con
        // EXECUTE solo para la aplicación.
        boolean plegado = presentes.stream().anyMatch(f -> "normalizar_busqueda".equals(f.get("nombre"))
                && "i".equals(String.valueOf(f.get("volatilidad"))) && "s".equals(String.valueOf(f.get("paralelismo")))
                && Boolean.FALSE.equals(f.get("con_privilegios_de_dueno")) && Boolean.TRUE.equals(f.get("sin_configuracion"))
                && ((Number) f.get("argumentos")).intValue() == 1 && "text".equals(f.get("devuelve"))
                && Boolean.TRUE.equals(f.get("la_aplicacion_ejecuta")) && Boolean.FALSE.equals(f.get("publico_ejecuta")));
        if (!plegado) {
            faltan.add("funcion normalizar_busqueda(text)");
        }
        CUERPOS_DE_REGLAS.forEach((nombre, md5) -> {
            // Además del cuerpo: sin SECURITY DEFINER (correría como el dueño y se saltaría la RLS) y sin SET (search_path...).
            if (presentes.stream().noneMatch(f -> nombre.equals(f.get("nombre")) && md5.equals(f.get("cuerpo_md5"))
                    && Boolean.FALSE.equals(f.get("con_privilegios_de_dueno")) && Boolean.TRUE.equals(f.get("sin_configuracion")))) {
                faltan.add("cuerpo de la funcion %s()".formatted(nombre));
            }
        });
    }

    private void comprobarColumnas(List<String> faltan) {
        Map<String, Set<String>> presentes = new TreeMap<>();
        for (Map<String, Object> fila : jdbc.queryForList(COLUMNAS_PRESENTES)) {
            presentes.computeIfAbsent((String) fila.get("tabla"), t -> new TreeSet<>()).add((String) fila.get("columna"));
        }
        COLUMNAS_ESPERADAS.forEach((tabla, esperadas) -> {
            Set<String> deLaTabla = presentes.getOrDefault(tabla, Set.of());
            esperadas.stream().filter(c -> !deLaTabla.contains(c)).forEach(c -> faltan.add("columna %s.%s".formatted(tabla, c)));
            deLaTabla.stream().filter(c -> !esperadas.contains(c)).forEach(c -> faltan.add("columna de mas %s.%s".formatted(tabla, c)));
        });
        Map<String, Set<String>> actualizables = new TreeMap<>();
        for (Map<String, Object> fila : jdbc.queryForList(COLUMNAS_QUE_LA_APP_ACTUALIZA)) {
            if (COLUMNAS_ACTUALIZABLES.containsKey(fila.get("tabla"))) {
                actualizables.computeIfAbsent((String) fila.get("tabla"), t -> new TreeSet<>()).add((String) fila.get("columna"));
            }
        }
        COLUMNAS_ACTUALIZABLES.forEach((tabla, esperadas) -> {
            Set<String> reales = actualizables.getOrDefault(tabla, Set.of());
            if (!reales.equals(esperadas)) {
                faltan.add("columnas actualizables de %s (esperadas %s)".formatted(tabla, new TreeSet<>(esperadas)));
            }
        });
    }

    /** Lo que la aplicación necesita poder hacer de verdad (a nivel de tabla), no solo lo que no debe poder. */
    private void comprobarPrivilegiosNecesarios() {
        List<String> faltan = new ArrayList<>();
        new TreeMap<>(PRIVILEGIOS_ESPERADOS).forEach((tabla, privilegios) -> {
            for (String privilegio : new TreeSet<>(privilegios)) {
                if (COLUMNAS_ACTUALIZABLES.containsKey(tabla) && "UPDATE".equals(privilegio)) {
                    continue; // su UPDATE es por columna: lo vigila comprobarColumnas
                }
                if (!Boolean.TRUE.equals(jdbc.queryForObject(PRIVILEGIO_EFECTIVO, Boolean.class, tabla, privilegio))) {
                    faltan.add("%s:%s".formatted(tabla, privilegio));
                }
            }
        });
        if (!faltan.isEmpty()) {
            throw new IllegalStateException("A la aplicacion le faltan privilegios en catalogo: %s".formatted(faltan));
        }
    }

    private void comprobarPoliticas() {
        List<String> sospechosas = new ArrayList<>();
        for (Map<String, Object> politica : jdbc.queryForList(POLITICAS)) {
            String tabla = (String) politica.get("tabla");
            String nombre = (String) politica.get("politica");
            if (TABLAS_GLOBALES.contains(tabla)) {
                if (!esPoliticaValidaDeTablaGlobal(nombre, String.valueOf(politica.get("comando")),
                        String.valueOf(politica.get("expresion")))) {
                    sospechosas.add("%s.%s".formatted(tabla, nombre));
                }
                continue;
            }
            String expresion = String.valueOf(politica.get("expresion")).toLowerCase(java.util.Locale.ROOT);
            boolean esLaDeAuditoria = TABLA_DE_AUDITORIA.equals(tabla) && POLITICA_SOLO_AGREGAR.equals(nombre)
                    && "a".equals(String.valueOf(politica.get("comando")));
            if (esLaDeAuditoria) {
                continue;
            }
            String especial = POLITICAS_ESPECIALES.get("%s.%s".formatted(tabla, nombre));
            if (especial != null) {
                if (!especial.equals(normalizar(expresion))) {
                    sospechosas.add("%s.%s".formatted(tabla, nombre));
                }
                continue;
            }
            if (!expresion.contains("negocio_activo()") || expresion.contains(" or ")) {
                sospechosas.add("%s.%s".formatted(tabla, nombre));
            }
        }
        if (!sospechosas.isEmpty()) {
            throw new IllegalStateException(
                    "Politicas de catalogo que no filtran por catalogo.negocio_activo() (o abren con OR): %s".formatted(sospechosas));
        }
    }

    /**
     * Una política de tabla global es válida solo si es una de las tres documentadas, para su comando, y su
     * expresión es EXACTAMENTE {@code true} (lectura) o solo {@code admin_activo()} (escritura): nada más.
     */
    private static boolean esPoliticaValidaDeTablaGlobal(String nombre, String comando, String expresion) {
        if (!comando.equals(POLITICAS_DE_TABLAS_GLOBALES.get(nombre))) {
            return false;
        }
        String limpia = expresion.toLowerCase(java.util.Locale.ROOT);
        if (POLITICA_DE_LECTURA_GLOBAL.equals(nombre)) {
            return limpia.strip().equals("true");
        }
        String sinLaFuncion = limpia.replace("catalogo.admin_activo()", "").replace("admin_activo()", "");
        return limpia.contains("admin_activo()") && sinLaFuncion.replaceAll("[\\s()]", "").isEmpty();
    }

    /** Minúsculas y sin {@code catalogo.}, {@code ::text}, espacios ni paréntesis: la forma en que se comparan las especiales. */
    static String normalizar(String expresion) {
        return expresion.toLowerCase(java.util.Locale.ROOT).replace("catalogo.", "").replace("::text", "")
                .replaceAll("[\\s()]", "");
    }

    private void comprobarPrivilegios() {
        Map<String, Set<String>> concedidos = new TreeMap<>();
        for (Map<String, Object> fila : jdbc.queryForList(PRIVILEGIOS)) {
            concedidos.computeIfAbsent((String) fila.get("tabla"), t -> new TreeSet<>()).add((String) fila.get("privilegio"));
        }
        List<String> deSobra = new ArrayList<>();
        concedidos.forEach((tabla, privilegios) -> {
            Set<String> esperados = PRIVILEGIOS_ESPERADOS.getOrDefault(tabla, Set.of());
            for (String privilegio : privilegios) {
                if (!esperados.contains(privilegio)) {
                    deSobra.add("%s:%s".formatted(tabla, privilegio));
                }
            }
        });
        if (!deSobra.isEmpty()) {
            throw new IllegalStateException(
                    "La aplicacion tiene mas privilegios de los esperados en catalogo: %s".formatted(deSobra));
        }
        if (Boolean.TRUE.equals(jdbc.queryForObject(PUEDE_CREAR_EN_EL_ESQUEMA, Boolean.class))) {
            throw new IllegalStateException("La aplicacion puede crear objetos en el esquema catalogo: no debe");
        }
    }
}
