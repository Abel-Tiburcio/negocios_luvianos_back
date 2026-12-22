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
 *   <li>la aplicación no tiene más privilegios de los esperados (ver {@link #PRIVILEGIOS_ESPERADOS}): nunca
 *       {@code UPDATE}/{@code DELETE} en producto ni negocio, ni {@code SELECT}/{@code UPDATE}/{@code DELETE} en la
 *       auditoría, ni {@code CREATE} en el esquema;</li>
 *   <li>ninguna tabla con {@code negocio_id} de OTRO esquema, a la que la aplicación llegue, queda sin RLS forzada.</li>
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
            "auditoria", Set.of("INSERT"));

    /** La política de la auditoría que no usa {@code negocio_activo()} a propósito: solo agregar filas. */
    private static final String TABLA_DE_AUDITORIA = "auditoria";
    private static final String POLITICA_SOLO_AGREGAR = "solo_agregar";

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
        List<String> otrasTablas = jdbc.queryForList(TABLAS_DE_OTROS_ESQUEMAS_SIN_RLS, String.class);
        if (!otrasTablas.isEmpty()) {
            throw new IllegalStateException(
                    "Hay tablas con negocio_id fuera de catalogo, accesibles para la aplicacion y sin RLS forzada: %s"
                            .formatted(otrasTablas));
        }
        REGISTRO.info("Aislamiento por negocio verificado: usuario sin BYPASSRLS, no dueno, RLS forzada, politicas por negocio y privilegios minimos");
    }

    private void comprobarPoliticas() {
        List<String> sospechosas = new ArrayList<>();
        for (Map<String, Object> politica : jdbc.queryForList(POLITICAS)) {
            String tabla = (String) politica.get("tabla");
            String nombre = (String) politica.get("politica");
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
