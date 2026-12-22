package mx.rutaluvianos.catalogo.infra;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * {@code infra/scripts/preparar-catalogo.sh} de punta a punta con PROCESOS reales (H-05, H-06, H-11).
 *
 * <ul>
 *   <li>Las validaciones (ENTORNO, largo de la contraseña, nombre del usuario) corren con un {@code docker} de mentira
 *       que apunta si se le llamó: una configuración mala debe fallar ANTES de tocar nada.</li>
 *   <li>La prueba de los registros usa un PostgreSQL real arrancado con {@code log_statement=all}: la contraseña no
 *       puede aparecer en sus logs.</li>
 * </ul>
 */
class PrepararCatalogoScriptTest {

    private static final Path RAIZ = Path.of(System.getProperty("user.dir")).resolve("../..").normalize();
    private static final Path SCRIPT = RAIZ.resolve("infra/scripts/preparar-catalogo.sh");
    private static final String CLAVE_BUENA = "una-clave-larga-de-prueba-9X";

    private static PostgreSQLContainer<?> postgres;

    record Resultado(int codigo, String salida, String errores) {
        String todo() {
            return "%s\n%s".formatted(salida, errores);
        }
    }

    @BeforeAll
    static void arrancarPostgres() {
        postgres = new PostgreSQLContainer<>("postgres:16-alpine").withCommand(
                "postgres", "-c", "log_statement=all", "-c", "log_min_duration_statement=0", "-c", "log_min_messages=info");
        postgres.start();
    }

    @AfterAll
    static void apagarPostgres() {
        postgres.stop();
    }

    private static Resultado correr(Map<String, String> entorno, Path directorioConDockerFalso) throws IOException, InterruptedException {
        ProcessBuilder pb = new ProcessBuilder("bash", SCRIPT.toString());
        pb.environment().remove("ENTORNO");
        pb.environment().remove("CATALOGO_APP_CONTRASENA");
        pb.environment().remove("CATALOGO_DB_USUARIO");
        pb.environment().putAll(entorno);
        if (directorioConDockerFalso != null) {
            pb.environment().put("PATH", "%s:%s".formatted(directorioConDockerFalso, System.getenv("PATH")));
        }
        Path salida = Files.createTempFile("preparar-out", ".txt");
        Path errores = Files.createTempFile("preparar-err", ".txt");
        pb.redirectOutput(salida.toFile()).redirectError(errores.toFile()).redirectInput(ProcessBuilder.Redirect.from(new java.io.File("/dev/null")));
        Process p = pb.start();
        if (!p.waitFor(90, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new IllegalStateException("el script no termino");
        }
        Resultado r = new Resultado(p.exitValue(), Files.readString(salida), Files.readString(errores));
        Files.delete(salida);
        Files.delete(errores);
        return r;
    }

    /** Un {@code docker} que no hace nada salvo anotar que lo llamaron, con qué argumentos, con qué entrada y con qué entorno. */
    private static Path dockerFalso(Path directorio) throws IOException {
        Path docker = directorio.resolve("docker");
        Files.writeString(docker, """
                #!/usr/bin/env bash
                printf '%s\\n' "$@" > "$MARCA/args"
                cat > "$MARCA/stdin"
                env | grep '^CATALOGO_APP_CONTRASENA=' > "$MARCA/env" || true
                exit 0
                """, StandardCharsets.UTF_8);
        Files.setPosixFilePermissions(docker, PosixFilePermissions.fromString("rwxr-xr-x"));
        return directorio;
    }

    private static Map<String, String> base(String entorno, String clave, Path marca) {
        Map<String, String> e = new LinkedHashMap<>();
        if (entorno != null) {
            e.put("ENTORNO", entorno);
        }
        if (clave != null) {
            e.put("CATALOGO_APP_CONTRASENA", clave);
        }
        e.put("MARCA", marca.toString());
        return e;
    }

    // ------------------------------------------------------------------ H-05: ENTORNO -------------------------------

    @Test
    void entorno_obligatorio_y_solo_desarrollo_qa_o_produccion_exactos_sin_tocar_docker(@TempDir Path tmp) throws Exception {
        Path falso = dockerFalso(Files.createDirectory(tmp.resolve("bin")));
        Path marca = Files.createDirectory(tmp.resolve("marca"));
        String[] malos = {null, "", " ", "Produccion", "PRODUCCION", "prod", "production", "Desarrollo", "DEV", "dev", "qa ", " qa",
                "produccion ", "produccion\n", "test", "desarrollo;qa"};
        for (String entorno : malos) {
            Resultado r = correr(base(entorno, CLAVE_BUENA, marca), falso);
            assertThat(r.codigo()).as("ENTORNO=[%s]", entorno).isEqualTo(2);
            assertThat(r.errores()).contains("ENTORNO debe ser desarrollo, qa o produccion");
            assertThat(Files.exists(marca.resolve("args"))).as("no se llamo a docker con ENTORNO=[%s]", entorno).isFalse();
        }
    }

    @Test
    void los_tres_entornos_validos_llegan_hasta_docker(@TempDir Path tmp) throws Exception {
        Path falso = dockerFalso(Files.createDirectory(tmp.resolve("bin")));
        Path marca = Files.createDirectory(tmp.resolve("marca"));
        for (String entorno : new String[] {"desarrollo", "qa", "produccion"}) {
            Files.deleteIfExists(marca.resolve("args"));
            Resultado r = correr(base(entorno, CLAVE_BUENA, marca), falso);
            assertThat(r.codigo()).as(entorno).isZero();
            assertThat(Files.exists(marca.resolve("args"))).as(entorno).isTrue();
        }
    }

    // ------------------------------------------------------------------ H-11 (b): contraseña ------------------------

    @Test
    void la_contrasena_corta_o_ausente_o_de_ejemplo_fuera_de_desarrollo_se_rechaza_antes_de_tocar_docker(@TempDir Path tmp) throws Exception {
        Path falso = dockerFalso(Files.createDirectory(tmp.resolve("bin")));
        Path marca = Files.createDirectory(tmp.resolve("marca"));
        Object[][] casos = {
                {"desarrollo", null}, {"desarrollo", ""}, {"desarrollo", "corta"}, {"desarrollo", "once-chars-"}, {"qa", "12345678901"},
                {"produccion", "cambiar_en_produccion"}, {"qa", "cambiar_en_produccion"}, {"produccion", "x"}};
        for (Object[] caso : casos) {
            Resultado r = correr(base((String) caso[0], (String) caso[1], marca), falso);
            assertThat(r.codigo()).as("%s con [%s]", caso[0], caso[1]).isEqualTo(2);
            assertThat(Files.exists(marca.resolve("args"))).as("no se llamo a docker: %s con [%s]", caso[0], caso[1]).isFalse();
        }
    }

    @Test
    void la_contrasena_de_ejemplo_sigue_sirviendo_en_desarrollo_y_una_de_12_caracteres_pasa(@TempDir Path tmp) throws Exception {
        Path falso = dockerFalso(Files.createDirectory(tmp.resolve("bin")));
        Path marca = Files.createDirectory(tmp.resolve("marca"));
        assertThat(correr(base("desarrollo", "cambiar_en_produccion", marca), falso).codigo()).isZero();
        assertThat(correr(base("produccion", "doce-chars-1", marca), falso).codigo()).isZero();
    }

    @Test
    void el_nombre_de_usuario_solo_acepta_identificadores_simples_y_no_los_reservados(@TempDir Path tmp) throws Exception {
        Path falso = dockerFalso(Files.createDirectory(tmp.resolve("bin")));
        Path marca = Files.createDirectory(tmp.resolve("marca"));
        for (String malo : new String[] {"x; drop role y", "Mayusculas", "con espacio", "a\"b", "postgres", "rutaluvianos", "catalogo_aplicacion", "1abc"}) {
            Map<String, String> e = base("desarrollo", CLAVE_BUENA, marca);
            e.put("CATALOGO_DB_USUARIO", malo);
            Resultado r = correr(e, falso);
            assertThat(r.codigo()).as("usuario [%s]", malo).isIn(2);
        }
        assertThat(Files.exists(marca.resolve("args"))).isFalse();
    }

    // ------------------------------------------------------------------ la contraseña no viaja en claro ---------------

    @Test
    void la_contrasena_no_va_ni_en_los_argumentos_ni_en_el_sql_y_el_sql_apaga_los_registros_antes_de_usarla(@TempDir Path tmp) throws Exception {
        Path falso = dockerFalso(Files.createDirectory(tmp.resolve("bin")));
        Path marca = Files.createDirectory(tmp.resolve("marca"));
        Resultado r = correr(base("desarrollo", CLAVE_BUENA, marca), falso);
        assertThat(r.codigo()).isZero();
        String args = Files.readString(marca.resolve("args"));
        String sql = Files.readString(marca.resolve("stdin"));
        assertThat(args).doesNotContain(CLAVE_BUENA).contains("CATALOGO_APP_CONTRASENA").doesNotContain("CATALOGO_APP_CONTRASENA=");
        assertThat(sql).doesNotContain(CLAVE_BUENA);
        assertThat(r.todo()).doesNotContain(CLAVE_BUENA);
        int apagar = sql.indexOf("SET log_statement = 'none'");
        int errores = sql.indexOf("SET log_min_error_statement = 'panic'");
        int duracion = sql.indexOf("SET log_min_duration_statement = -1");
        int usar = sql.indexOf("\\set clave");
        int alter = sql.indexOf("ALTER ROLE");
        assertThat(apagar).isGreaterThanOrEqualTo(0);
        assertThat(errores).isGreaterThanOrEqualTo(0);
        assertThat(duracion).isGreaterThanOrEqualTo(0);
        assertThat(Math.max(apagar, Math.max(errores, duracion))).as("los SET van antes de leer la contraseña").isLessThan(usar);
        assertThat(usar).isLessThan(alter);
    }

    // ------------------------------------------------------------------ contra un PostgreSQL real --------------------

    private static Resultado correrContraPostgres(String entorno, String clave, String usuario) throws Exception {
        Map<String, String> e = new LinkedHashMap<>();
        e.put("ENTORNO", entorno);
        e.put("CATALOGO_APP_CONTRASENA", clave);
        e.put("CATALOGO_PG_CONTENEDOR", postgres.getContainerId());
        e.put("CATALOGO_PG_ADMIN", postgres.getUsername());
        e.put("CATALOGO_PG_BASE", postgres.getDatabaseName());
        if (usuario != null) {
            e.put("CATALOGO_DB_USUARIO", usuario);
        }
        return correr(e, null);
    }

    private static Connection conectar(String usuario, String clave) throws SQLException {
        return DriverManager.getConnection(postgres.getJdbcUrl(), usuario, clave);
    }

    private static Connection admin() throws SQLException {
        return conectar(postgres.getUsername(), postgres.getPassword());
    }

    @Test
    void con_log_statement_all_la_contrasena_nunca_aparece_en_los_logs_de_postgres() throws Exception {
        String clave = "Clave-Que-No-Debe-Aparecer-%d".formatted(System.nanoTime());
        // Control: una sentencia normal de otra sesion SI queda en el log (el servidor esta registrando todo).
        String centinela = "centinela_%d".formatted(System.nanoTime());
        try (Connection c = admin(); Statement s = c.createStatement()) {
            s.execute("SELECT '%s'".formatted(centinela));
            s.execute("CREATE ROLE ejemplo_en_claro LOGIN PASSWORD '%s'".formatted("control-%s".formatted(clave)));
        }
        Resultado r = correrContraPostgres("desarrollo", clave, "catalogo_app_log");
        assertThat(r.codigo()).as(r.todo()).isZero();
        String logs = postgres.getLogs();
        assertThat(logs).as("el servidor si registra las sentencias normales").contains(centinela).contains("control-%s".formatted(clave));
        assertThat(logs.replace("control-%s".formatted(clave), "")).as("la contrasena del script no debe estar en los logs")
                .doesNotContain(clave);
        assertThat(r.todo()).doesNotContain(clave);
        // Y la contraseña quedó puesta: el usuario entra con ella.
        try (Connection c = conectar("catalogo_app_log", clave)) {
            assertThat(c.isValid(5)).isTrue();
        }
    }

    @Test
    void el_usuario_queda_sin_superusuario_ni_bypassrls_y_miembro_del_grupo_y_es_idempotente() throws Exception {
        Resultado primera = correrContraPostgres("qa", CLAVE_BUENA, "catalogo_app_idem");
        Resultado segunda = correrContraPostgres("qa", "otra-clave-larga-123", "catalogo_app_idem");
        assertThat(primera.codigo()).as(primera.todo()).isZero();
        assertThat(segunda.codigo()).as(segunda.todo()).isZero();
        try (Connection c = admin(); Statement s = c.createStatement();
                ResultSet rs = s.executeQuery("""
                        SELECT rolsuper, rolbypassrls, rolcanlogin, rolcreatedb, rolcreaterole,
                               pg_has_role('catalogo_app_idem', 'catalogo_aplicacion', 'MEMBER')
                        FROM pg_roles WHERE rolname = 'catalogo_app_idem'
                        """)) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getBoolean(1)).isFalse();
            assertThat(rs.getBoolean(2)).isFalse();
            assertThat(rs.getBoolean(3)).isTrue();
            assertThat(rs.getBoolean(4)).isFalse();
            assertThat(rs.getBoolean(5)).isFalse();
            assertThat(rs.getBoolean(6)).isTrue();
        }
        try (Connection c = conectar("catalogo_app_idem", "otra-clave-larga-123")) {
            assertThat(c.isValid(5)).as("la contrasena cambio a la segunda").isTrue();
        }
        org.junit.jupiter.api.Assertions.assertThrows(SQLException.class, () -> conectar("catalogo_app_idem", CLAVE_BUENA));
    }

    @Test
    void si_el_usuario_existia_como_superusuario_se_le_quita_y_se_avisa_en_pantalla() throws Exception {
        try (Connection c = admin(); Statement s = c.createStatement()) {
            s.execute("CREATE ROLE catalogo_app_super LOGIN SUPERUSER BYPASSRLS PASSWORD 'vieja-clave-123456'");
        }
        Resultado r = correrContraPostgres("desarrollo", CLAVE_BUENA, "catalogo_app_super");
        assertThat(r.codigo()).as(r.todo()).isZero();
        assertThat(r.errores()).contains("ADVERTENCIA").contains("SUPERUSER");
        try (Connection c = admin(); Statement s = c.createStatement();
                ResultSet rs = s.executeQuery("SELECT rolsuper, rolbypassrls FROM pg_roles WHERE rolname = 'catalogo_app_super'")) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getBoolean(1)).isFalse();
            assertThat(rs.getBoolean(2)).isFalse();
        }
    }

    @Test
    void un_usuario_normal_no_dispara_la_advertencia() throws Exception {
        Resultado r = correrContraPostgres("desarrollo", CLAVE_BUENA, "catalogo_app_normal");
        assertThat(r.codigo()).as(r.todo()).isZero();
        assertThat(r.errores()).doesNotContain("ADVERTENCIA");
    }
}
