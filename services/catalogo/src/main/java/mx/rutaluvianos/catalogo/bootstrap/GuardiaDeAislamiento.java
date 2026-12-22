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
 *       él para la aplicación) y que sigan las categorías prohibidas de arranque (nada puede borrarlas ni cambiarlas).</li>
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
    static final Map<String, Set<String>> PRIVILEGIOS_ESPERADOS = Map.of(
            "negocio", Set.of("SELECT"),
            "producto", Set.of("SELECT", "INSERT"),
            "auditoria", Set.of("INSERT"),
            // Tablas GLOBALES (sin negocio_id): se leen para todos y solo las escribe el administrador (V2).
            "categoria", Set.of("SELECT", "INSERT", "UPDATE"),
            "atributo_categoria", Set.of("SELECT", "INSERT", "UPDATE"));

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
    private static final Map<String, Map<String, String>> POLITICAS_EXACTAS = Map.of(
            "negocio", Map.of("aislamiento_por_negocio", "*"),
            "producto", Map.of("aislamiento_por_negocio", "*"),
            "auditoria", Map.of(POLITICA_SOLO_AGREGAR, "a"),
            "categoria", POLITICAS_DE_TABLAS_GLOBALES,
            "atributo_categoria", POLITICAS_DE_TABLAS_GLOBALES);

    private static final String DISPARADOR_DE_CATEGORIA = "trg_categoria_reglas";
    private static final String DISPARADOR_DE_ATRIBUTO = "trg_atributo_categoria_reglas";

    /** tabla, disparador, función y cuántos {@code RAISE EXCEPTION} lleva su cuerpo (cada uno es una regla). */
    private static final List<String[]> DISPARADORES = List.of(
            new String[] {"categoria", DISPARADOR_DE_CATEGORIA, "categoria_reglas", "5"},
            new String[] {"atributo_categoria", DISPARADOR_DE_ATRIBUTO, "atributo_categoria_reglas", "2"});

    /** nombre del índice -> tabla y un fragmento que debe aparecer en su definición (único, sin condición parcial). */
    private static final Map<String, String[]> INDICES_UNICOS = Map.of(
            "uq_categoria_nombre", new String[] {"categoria", "coalesce(padre_id, '00000000-0000-0000-0000-000000000000'::uuid), nombre_normalizado"},
            "uq_atributo_categoria_nombre", new String[] {"atributo_categoria", "(categoria_id, nombre_normalizado)"});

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
            Map.entry("chk_atributo_normalizado", List.of("nombre_normalizado")));

    /** Las funciones de las que dependen las políticas: estables, sin privilegios de dueño y con este cuerpo. */
    private static final Map<String, String> FUNCIONES_DE_POLITICAS = Map.of(
            "admin_activo", "select coalesce(current_setting('app.admin', true), '') = 'true'",
            "negocio_activo", "select nullif(current_setting('app.negocio_id', true), '')::uuid");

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

    private static final String RESTRICCIONES_PRESENTES = """
            SELECT k.conname AS nombre, k.convalidated AS validada, lower(pg_get_constraintdef(k.oid)) AS definicion
            FROM pg_constraint k JOIN pg_class c ON c.oid = k.conrelid JOIN pg_namespace n ON n.oid = c.relnamespace
            WHERE n.nspname = 'catalogo'
            """;

    private static final String FUNCIONES_PRESENTES = """
            SELECT p.proname AS nombre, p.provolatile AS volatilidad, p.prosecdef AS con_privilegios_de_dueno,
                   p.pronargs AS argumentos, p.prorettype::regtype::text AS devuelve,
                   regexp_replace(lower(btrim(p.prosrc)), '\\s+', ' ', 'g') AS cuerpo,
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
        for (String[] esperado : DISPARADORES) {
            boolean bueno = presentes.stream().anyMatch(t -> esperado[0].equals(t.get("tabla")) && esperado[1].equals(t.get("disparador"))
                    && "O".equals(String.valueOf(t.get("habilitado")))
                    // fila (1) + antes (2) + insertar (4) + actualizar (16)
                    && Integer.valueOf(23).equals(((Number) t.get("tipo")).intValue())
                    && esperado[2].equals(t.get("funcion")) && Boolean.FALSE.equals(t.get("con_condicion"))
                    && Integer.parseInt(esperado[3]) == ((Number) t.get("reglas")).intValue());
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
    }

    private void comprobarRestricciones(List<String> faltan) {
        List<Map<String, Object>> presentes = jdbc.queryForList(RESTRICCIONES_PRESENTES);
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
                    && Boolean.FALSE.equals(f.get("con_privilegios_de_dueno"))
                    && ((Number) f.get("argumentos")).intValue() == 0
                    && cuerpo.equals(f.get("cuerpo"))
                    && Boolean.TRUE.equals(f.get("la_aplicacion_ejecuta"))
                    && Boolean.FALSE.equals(f.get("publico_ejecuta")));
            if (!buena) {
                faltan.add("funcion %s()".formatted(nombre));
            }
        });
    }

    /** Lo que la aplicación necesita poder hacer de verdad (a nivel de tabla), no solo lo que no debe poder. */
    private void comprobarPrivilegiosNecesarios() {
        List<String> faltan = new ArrayList<>();
        new TreeMap<>(PRIVILEGIOS_ESPERADOS).forEach((tabla, privilegios) -> {
            for (String privilegio : new TreeSet<>(privilegios)) {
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
