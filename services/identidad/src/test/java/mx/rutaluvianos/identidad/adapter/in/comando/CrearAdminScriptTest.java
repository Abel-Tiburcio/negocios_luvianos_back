package mx.rutaluvianos.identidad.adapter.in.comando;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import mx.rutaluvianos.identidad.adapter.in.rest.ClavesDeJwtDePrueba;
import mx.rutaluvianos.identidad.adapter.out.persistencia.repositorio.ControlDelPrimerAdminJpa;
import mx.rutaluvianos.identidad.adapter.out.seguridad.ServicioHashArgon2id;
import mx.rutaluvianos.identidad.soporte.ClaveDeCifradoDePrueba;

/**
 * El script {@code infra/scripts/crear-admin.sh} de punta a punta, con PROCESOS reales (bash, y la JVM
 * del servicio en modo comando) contra un PostgreSQL 16 real (docs/83 §5, casos A1 a A11).
 *
 * <p>Cada prueba parte de una base vacia (se borra el esquema) y habla con el script como lo haria una
 * persona: por la entrada estandar. Las de abuso llevan {@code [abuso]}. La JVM se arranca con el
 * classpath de esta misma prueba ({@code IDENTIDAD_CLASSPATH}), porque en {@code mvn test} todavia no
 * hay {@code .jar}.</p>
 *
 * <p>Cada proceso arranca Spring y Flyway (unos segundos): por eso esta clase tiene pocas pruebas y las
 * combina con cuidado. Los casos finos (cada regla de dominio, cada rama de la conversacion) estan en
 * {@code CrearPrimerAdminTest}, {@code ConsolaDelPrimerAdminTest} y {@code CrearPrimerAdminIntegracionTest}.</p>
 */
@Testcontainers(disabledWithoutDocker = true)
class CrearAdminScriptTest {

    private static final Path RAIZ = Path.of(System.getProperty("user.dir")).resolve("../..").normalize();
    private static final Path SCRIPT = RAIZ.resolve("infra/scripts/crear-admin.sh");
    private static final Pattern FORMA_DE_CONTRASENA =
            Pattern.compile("[a-km-zA-HJ-NP-Z2-9]{5}(?:-[a-km-zA-HJ-NP-Z2-9]{5}){4}");
    private static final String DATOS = "Rafael\nVega Torres\ndueno@rutaluvianos.com\n7221234567\n";
    private static final String OTROS = "Lucia\nPerez Luna\notro@rutaluvianos.com\n7229876543\n";

    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("rutaluvianos")
                    .withUsername("rutaluvianos")
                    .withPassword("rutaluvianos_dev");

    record Resultado(int codigo, String salida, String errores) {
        String todo() {
            return salida + "\n" + errores;
        }
    }

    @BeforeEach
    void baseVacia() throws SQLException {
        ejecutarSql("DROP SCHEMA IF EXISTS identidad CASCADE");
    }

    // ------------------------------------------------------------------
    // A1, A2, A6, A9: el camino feliz
    // ------------------------------------------------------------------

    @Test
    @DisplayName("A1/A2/A6/A9: el script crea al admin, muestra la contraseña UNA vez y la deja en ningun otro lado")
    void caminoFeliz() throws Exception {
        Resultado r = correr(entornoBase("desarrollo"), DATOS + "si\n", "--permitir-sin-terminal");

        assertEquals(0, r.codigo(), r.todo());
        String contrasena = contrasenaMostrada(r.salida());
        Map<String, Object> usuario = unaFila("""
                SELECT id, estado, correo_verificado_en IS NOT NULL AS correo_ok,
                       telefono_verificado_en IS NOT NULL AS telefono_ok, contrasena_hash
                FROM identidad.usuario""");
        Map<String, Object> auditoria = unaFila("""
                SELECT accion, resultado, origen, usuario_id, datos_despues::text AS despues
                FROM identidad.auditoria WHERE accion = 'CREAR_PRIMER_ADMIN'""");
        assertAll(
                () -> assertEquals("ACTIVO", usuario.get("estado")),
                () -> assertEquals(true, usuario.get("correo_ok")),
                () -> assertEquals(true, usuario.get("telefono_ok")),
                () -> assertEquals(1, cuenta("SELECT count(*) FROM identidad.usuario_rol WHERE rol = 'admin' AND estado = 'ACTIVO' AND usuario_id = '%s'".formatted(usuario.get("id")))),
                () -> assertTrue(new ServicioHashArgon2id().coincide(contrasena, (String) usuario.get("contrasena_hash")),
                        "lo guardado es el hash de la contraseña mostrada"),
                // A2/A6: una sola vez en pantalla, nunca en los errores ni en ningun otro lugar
                () -> assertEquals(1, apariciones(r.salida(), contrasena), "una sola vez en la salida"),
                () -> assertEquals(0, apariciones(r.errores(), contrasena), "nunca en la salida de errores"),
                () -> assertEquals(List.of(), tablasQueContienen(contrasena), "ninguna tabla la guarda"),
                // A9: quien y desde donde
                () -> assertEquals("ok", auditoria.get("resultado")),
                () -> assertEquals("sistema", auditoria.get("origen")),
                () -> assertTrue(((String) auditoria.get("despues")).contains("\"usuario_del_sistema\": \"%s\"".formatted(System.getProperty("user.name")))),
                () -> assertTrue(((String) auditoria.get("despues")).contains("\"host\": \""), "dice desde que host"),
                () -> assertFalse(((String) auditoria.get("despues")).contains(contrasena)),
                () -> assertFalse(((String) auditoria.get("despues")).contains("dueno@rutaluvianos.com"), "correo enmascarado"));
    }

    // ------------------------------------------------------------------
    // A3 y A5: se niega
    // ------------------------------------------------------------------

    @Test
    @DisplayName("A3 [abuso]: la segunda corrida se niega (codigo 1), no cambia nada y no muestra otra contraseña")
    void segundaCorridaSeNiega() throws Exception {
        Resultado primera = correr(entornoBase("desarrollo"), DATOS + "si\n", "--permitir-sin-terminal");
        assertEquals(0, primera.codigo(), primera.todo());
        String hash = unaFila("SELECT contrasena_hash FROM identidad.usuario").get("contrasena_hash").toString();

        Resultado segunda = correr(entornoBase("desarrollo"), OTROS + "si\n", "--permitir-sin-terminal");

        assertAll(
                () -> assertEquals(1, segunda.codigo(), segunda.todo()),
                () -> assertTrue(segunda.errores().contains("Ya existe un admin"), segunda.errores()),
                () -> assertFalse(FORMA_DE_CONTRASENA.matcher(segunda.salida()).find(), "no muestra contraseña"),
                () -> assertEquals(1, cuenta("SELECT count(*) FROM identidad.usuario")),
                () -> assertEquals(1, cuenta("SELECT count(*) FROM identidad.usuario_rol")),
                () -> assertEquals(hash, unaFila("SELECT contrasena_hash FROM identidad.usuario").get("contrasena_hash")),
                () -> assertEquals(1, cuenta("SELECT count(*) FROM identidad.auditoria WHERE accion = 'CREAR_PRIMER_ADMIN' AND resultado = 'negado'")));
    }

    @Test
    @DisplayName("A5 [abuso]: si el correo es de una cuenta que NO es admin, el script se niega y no la convierte")
    void correoDeUnaCuentaSeNiega() throws Exception {
        migrar();
        ejecutarSql("""
                INSERT INTO identidad.usuario (id, correo, telefono, nombre, apellidos, estado, creado_en, actualizado_en)
                VALUES (gen_random_uuid(), 'dueno@rutaluvianos.com', '+527000000001', 'Ana', 'Lopez', 'PENDIENTE', now(), now())""");

        Resultado r = correr(entornoBase("desarrollo"), DATOS + "si\n", "--permitir-sin-terminal");

        assertAll(
                () -> assertEquals(1, r.codigo(), r.todo()),
                () -> assertTrue(r.errores().contains("ya pertenece a una cuenta"), r.errores()),
                () -> assertEquals(0, cuenta("SELECT count(*) FROM identidad.usuario_rol")),
                () -> assertEquals("PENDIENTE", unaFila("SELECT estado FROM identidad.usuario").get("estado")),
                () -> assertFalse(FORMA_DE_CONTRASENA.matcher(r.salida()).find()));
    }

    // ------------------------------------------------------------------
    // A4: dos corridas al mismo tiempo, con procesos de verdad
    // ------------------------------------------------------------------

    @Test
    @DisplayName("A4 [abuso]: dos procesos a la vez esperan el candado de la base; al soltarlo solo UNO crea al admin")
    void dosProcesosSimultaneos() throws Exception {
        migrar();
        Process uno;
        Process dos;
        try (Connection candado = conexion()) {
            candado.setAutoCommit(false);
            try (Statement sentencia = candado.createStatement()) {
                // Quien tiene el candado simula «una corrida en curso»: las dos corridas reales tienen que esperar.
                sentencia.execute("SELECT pg_advisory_xact_lock(%d)".formatted(ControlDelPrimerAdminJpa.LLAVE_DEL_CANDADO));
            }
            uno = lanzar(entornoBase("desarrollo"), "--permitir-sin-terminal");
            dos = lanzar(entornoBase("desarrollo"), "--permitir-sin-terminal");
            escribir(uno, DATOS + "si\n");
            escribir(dos, OTROS + "si\n");

            try {
                esperarA(() -> cuenta("SELECT count(*) FROM pg_locks WHERE locktype = 'advisory' AND NOT granted") >= 2,
                        120, "las dos corridas deberian estar esperando el candado");
            } catch (AssertionError sinEspera) {
                // Diagnostico: que les paso a los procesos.
                uno.destroyForcibly();
                dos.destroyForcibly();
                throw new AssertionError("%s%nPROCESO 1: %s%nPROCESO 2: %s".formatted(
                        sinEspera.getMessage(), salidaDe(uno), salidaDe(dos)), sinEspera);
            }
            Process enEspera1 = uno;
            Process enEspera2 = dos;
            // A8: mientras corre el comando no escucha en NINGUN puerto TCP (ni el 8070 del servicio).
            boolean hayLsof = new ProcessBuilder("sh", "-c", "command -v lsof").start().waitFor() == 0;
            if (hayLsof) {
                for (Process proceso : List.of(uno, dos)) {
                    Process lsof = new ProcessBuilder("lsof", "-a", "-p", Long.toString(proceso.pid()),
                            "-iTCP", "-sTCP:LISTEN", "-P", "-n").redirectErrorStream(true).start();
                    String escuchando = new String(lsof.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
                    lsof.waitFor();
                    assertEquals("", escuchando, "el comando no debe escuchar en ningun puerto");
                }
            }
            assertAll("mientras el candado esta tomado ninguna crea nada",
                    () -> assertTrue(enEspera1.isAlive() && enEspera2.isAlive(), "las dos siguen esperando"),
                    () -> assertEquals(0, cuenta("SELECT count(*) FROM identidad.usuario")),
                    () -> assertEquals(0, cuenta("SELECT count(*) FROM identidad.usuario_rol")));
            candado.commit();
        }

        Resultado a = terminar(uno);
        Resultado b = terminar(dos);
        List<Integer> codigos = new ArrayList<>(List.of(a.codigo(), b.codigo()));
        codigos.sort(Integer::compare);
        assertAll(
                () -> assertEquals(List.of(0, 1), codigos, "una crea y la otra se niega: " + a.todo() + b.todo()),
                () -> assertEquals(1, cuenta("SELECT count(*) FROM identidad.usuario")),
                () -> assertEquals(1, cuenta("SELECT count(*) FROM identidad.usuario_rol WHERE rol = 'admin'")),
                () -> assertTrue((a.codigo() == 1 ? a : b).errores().contains("Ya existe un admin")));
    }

    // ------------------------------------------------------------------
    // A10: sin configuracion o sin base
    // ------------------------------------------------------------------

    @Test
    @DisplayName("A10 [abuso]: sin la configuracion de la base falla con un mensaje claro, sin arrancar nada")
    void sinConfiguracion() throws Exception {
        for (String faltante : List.of("IDENTIDAD_DB_URL", "IDENTIDAD_DB_USUARIO", "IDENTIDAD_DB_CONTRASENA", "ENTORNO",
                "IDENTIDAD_SEGUNDO_PASO_CLAVE", "IDENTIDAD_JWT_CLAVE_PRIVADA")) {
            Map<String, String> entorno = entornoBase("desarrollo");
            entorno.remove(faltante);

            Resultado r = correr(entorno, DATOS + "si\n", "--permitir-sin-terminal");

            assertAll(faltante,
                    () -> assertEquals(2, r.codigo(), r.todo()),
                    () -> assertTrue(r.errores().contains("falta configuración"), r.errores()),
                    () -> assertTrue(r.errores().contains(faltante), "dice cual falta: " + r.errores()),
                    () -> assertTrue(r.errores().contains("No se creó nada")),
                    () -> assertFalse(r.todo().contains("Spring"), "ni siquiera arranco el servicio"));
        }
        assertEquals(0, cuenta("SELECT count(*) FROM identidad.usuario"), "la base sigue vacia");
    }

    @Test
    @DisplayName("A10 [abuso]: con una base inalcanzable sale con codigo 4, un mensaje claro y sin pila de Spring")
    void baseInalcanzable() throws Exception {
        Map<String, String> entorno = entornoBase("desarrollo");
        entorno.put("IDENTIDAD_DB_URL", "jdbc:postgresql://127.0.0.1:1/rutaluvianos");

        Resultado r = correr(entorno, DATOS + "si\n", "--permitir-sin-terminal");

        assertAll(
                () -> assertEquals(4, r.codigo(), r.todo()),
                () -> assertTrue(r.errores().contains("NO se creó nada"), r.errores()),
                () -> assertTrue(r.errores().contains("IDENTIDAD_DB_URL"), "dice que revisar"),
                () -> assertFalse(r.todo().contains("\tat org.springframework"), "sin pila de Spring"),
                () -> assertFalse(r.todo().contains("rutaluvianos_dev"), "ni la contraseña de la base"),
                () -> assertFalse(FORMA_DE_CONTRASENA.matcher(r.salida()).find()));
    }

    @Test
    @DisplayName("A10 [abuso]: si falla la auditoria a mitad del comando no queda NADA a medias (codigo 3)")
    void nadaAMedias() throws Exception {
        migrar();
        ejecutarSql("""
                CREATE FUNCTION identidad.falla_auditoria_fn() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN IF NEW.accion = 'CREAR_PRIMER_ADMIN' AND NEW.resultado = 'ok' THEN
                    RAISE EXCEPTION 'auditoria caida'; END IF; RETURN NEW; END; $$""");
        ejecutarSql("""
                CREATE TRIGGER falla_auditoria BEFORE INSERT ON identidad.auditoria
                FOR EACH ROW EXECUTE FUNCTION identidad.falla_auditoria_fn()""");

        Resultado r = correr(entornoBase("desarrollo"), DATOS + "si\n", "--permitir-sin-terminal");

        assertAll(
                () -> assertEquals(3, r.codigo(), r.todo()),
                () -> assertTrue(r.errores().contains("NO se creó nada"), r.errores()),
                () -> assertFalse(FORMA_DE_CONTRASENA.matcher(r.salida()).find(), "no hay contraseña que mostrar"),
                () -> assertEquals(0, cuenta("SELECT count(*) FROM identidad.usuario")),
                () -> assertEquals(0, cuenta("SELECT count(*) FROM identidad.usuario_rol")));
    }

    // ------------------------------------------------------------------
    // A11: produccion
    // ------------------------------------------------------------------

    @Test
    @DisplayName("A11: en produccion pide la frase escrita; sin ella (o con «si») NO crea nada, y con ella SI")
    void produccionPideConfirmacion() throws Exception {
        for (String respuesta : List.of("si", "crear admin en produccion", "")) {
            Resultado r = correr(entornoBase("produccion"), DATOS + respuesta + "\n", "--permitir-sin-terminal");
            assertAll("«" + respuesta + "»",
                    () -> assertEquals(2, r.codigo(), r.todo()),
                    () -> assertTrue(r.salida().contains(ConsolaDelPrimerAdmin.FRASE_DE_PRODUCCION), "la pide"),
                    () -> assertEquals(0, cuenta("SELECT count(*) FROM identidad.usuario"), "no creo nada"),
                    () -> assertFalse(FORMA_DE_CONTRASENA.matcher(r.salida()).find()));
        }

        Resultado r = correr(entornoBase("produccion"),
                DATOS + ConsolaDelPrimerAdmin.FRASE_DE_PRODUCCION + "\n", "--permitir-sin-terminal");

        assertEquals(0, r.codigo(), r.todo());
        assertEquals(1, cuenta("SELECT count(*) FROM identidad.usuario_rol WHERE rol = 'admin'"));
    }

    @Test
    @DisplayName("A11 [abuso]: en produccion un valor de ejemplo «cambiar_en_produccion» sin cambiar se rechaza antes de arrancar")
    void produccionConValoresDeEjemplo() throws Exception {
        for (String variable : List.of("IDENTIDAD_DB_CONTRASENA", "IDENTIDAD_SEGUNDO_PASO_CLAVE")) {
            Map<String, String> entorno = entornoBase("produccion");
            entorno.put(variable, "cambiar_en_produccion");

            Resultado r = correr(entorno, DATOS + ConsolaDelPrimerAdmin.FRASE_DE_PRODUCCION + "\n", "--permitir-sin-terminal");

            assertAll(variable,
                    () -> assertEquals(2, r.codigo(), r.todo()),
                    () -> assertTrue(r.errores().contains(variable) && r.errores().contains("cambiar_en_produccion")),
                    () -> assertFalse(r.todo().contains("Spring"), "ni arranco"));
        }
    }

    // ------------------------------------------------------------------
    // A6, A8: la superficie del script
    // ------------------------------------------------------------------

    @Test
    @DisplayName("A6 [abuso]: sin terminal el script se niega ANTES de crear (la contraseña saldria a un archivo)")
    void sinTerminalSeNiega() throws Exception {
        Resultado r = correr(entornoBase("desarrollo"), DATOS + "si\n");

        assertAll(
                () -> assertEquals(2, r.codigo(), r.todo()),
                () -> assertTrue(r.errores().contains("terminal"), r.errores()),
                () -> assertEquals(0, cuenta("SELECT count(*) FROM identidad.usuario")),
                () -> assertFalse(FORMA_DE_CONTRASENA.matcher(r.todo()).find()));
    }

    @Test
    @DisplayName("A6 [abuso]: el script no acepta datos ni contraseñas por argumentos y no los repite en pantalla")
    void noAceptaArgumentos() throws Exception {
        for (String argumento : List.of("--contrasena=SuperSecreta123", "dueno@x.com", "--correo=a@b.com")) {
            Resultado r = correr(entornoBase("desarrollo"), "", argumento);
            assertAll(argumento,
                    () -> assertEquals(2, r.codigo(), r.todo()),
                    () -> assertTrue(r.errores().contains("no recibe argumentos")),
                    () -> assertFalse(r.todo().contains(argumento.substring(argumento.indexOf('=') + 1)), "no repite lo que le pasaron"));
        }
    }

    @Test
    @DisplayName("H-05 [abuso]: RUTALUVIANOS_COMANDO_PERMITIR_SIN_TERMINAL en el entorno NO permite mostrar la contraseña sin terminal")
    void h05_variableNoPermiteSinTerminal() throws Exception {
        Map<String, String> entorno = entornoBase("desarrollo");
        entorno.put("RUTALUVIANOS_COMANDO_PERMITIR_SIN_TERMINAL", "true");

        Resultado r = correr(entorno, DATOS + "si\n");

        assertAll(
                () -> assertEquals(2, r.codigo(), r.todo()),
                () -> assertTrue(r.errores().contains("terminal"), r.todo()),
                () -> assertEquals(0, cuenta("SELECT count(*) FROM identidad.usuario")));
    }

    @Test
    @DisplayName("H-05 [abuso]: RUTALUVIANOS_ENTORNO=desarrollo en el entorno NO relaja a un ENTORNO=produccion: sigue pidiendo la frase")
    void h05_variableNoCambiaElEntorno() throws Exception {
        Map<String, String> entorno = entornoBase("produccion");
        entorno.put("RUTALUVIANOS_ENTORNO", "desarrollo");

        Resultado r = correr(entorno, DATOS + "si\n", "--permitir-sin-terminal");

        assertAll(
                () -> assertEquals(2, r.codigo(), r.todo()),
                () -> assertTrue(r.todo().contains(ConsolaDelPrimerAdmin.FRASE_DE_PRODUCCION), r.todo()),
                () -> assertEquals(0, cuenta("SELECT count(*) FROM identidad.usuario")));
    }

    @Test
    @DisplayName("H-06 [abuso]: un .env de escritura para grupo u otros se rechaza con codigo 2 antes de leerlo")
    void h06_envEscribibleSeRechaza() throws Exception {
        for (String permisos : List.of("rw-rw----", "rw----rw-", "rwxrwxrwx")) {
            Path env = Files.createTempFile("env-de-prueba", ".env");
            try {
                Files.writeString(env, "IDENTIDAD_X=1\n");
                Files.setPosixFilePermissions(env, java.nio.file.attribute.PosixFilePermissions.fromString(permisos));
                Map<String, String> entorno = entornoBase("desarrollo");
                entorno.put("IDENTIDAD_ENV_FILE", env.toString());

                Resultado r = correr(entorno, DATOS + "si\n", "--permitir-sin-terminal");

                assertAll(permisos,
                        () -> assertEquals(2, r.codigo(), r.todo()),
                        () -> assertTrue(r.errores().contains("escritura para el grupo u otros") && r.errores().contains("chmod 600"), r.todo()),
                        () -> assertEquals(0, cuenta("SELECT count(*) FROM identidad.usuario")));
            } finally {
                Files.deleteIfExists(env);
            }
        }
    }

    @Test
    @DisplayName("H-06: un .env con permisos 600 o 640 se acepta")
    void h06_envConPermisosSanosSeAcepta() throws Exception {
        for (String permisos : List.of("rw-------", "rw-r-----")) {
            Path env = Files.createTempFile("env-de-prueba", ".env");
            try {
                Files.writeString(env, "IDENTIDAD_X=1\n");
                Files.setPosixFilePermissions(env, java.nio.file.attribute.PosixFilePermissions.fromString(permisos));
                Map<String, String> entorno = entornoBase("desarrollo");
                entorno.put("IDENTIDAD_ENV_FILE", env.toString());

                Resultado r = correr(entorno, "\n", "--permitir-sin-terminal");

                assertFalse(r.errores().contains("escritura para el grupo u otros"), permisos + ": " + r.todo());
            } finally {
                Files.deleteIfExists(env);
            }
        }
    }

    @Test
    @DisplayName("A8 [abuso]: el comando solo se activa con el ARGUMENTO explicito; una variable de entorno no lo activa")
    void unaVariableDeEntornoNoActivaElComando() throws Exception {
        Map<String, String> entorno = entornoBase("desarrollo");
        entorno.put("RUTALUVIANOS_COMANDO", "crear-admin");
        List<String> orden = new ArrayList<>(List.of("java", "-cp", System.getProperty("java.class.path"),
                "mx.rutaluvianos.identidad.AplicacionIdentidad", "--server.port=0"));
        ProcessBuilder pb = new ProcessBuilder(orden);
        pb.environment().clear();
        pb.environment().put("PATH", System.getenv("PATH"));
        pb.environment().putAll(entorno);
        pb.environment().put("IDENTIDAD_JWT_CLAVE_PRIVADA", ClavesDeJwtDePrueba.pem());
        // A archivo: si la regla se rompe y el servicio se queda sirviendo, la prueba falla en 120 s en vez de colgarse.
        Path registro = Files.createTempFile("servicio-con-variable", ".txt");
        pb.redirectErrorStream(true).redirectOutput(registro.toFile());
        Process proceso = pb.start();
        proceso.getOutputStream().close();
        boolean termino = proceso.waitFor(120, TimeUnit.SECONDS);
        if (!termino) {
            proceso.destroyForcibly().waitFor();
        }
        String todo = Files.readString(registro, StandardCharsets.UTF_8);
        Files.deleteIfExists(registro);

        assertAll(
                () -> assertTrue(termino, "el servicio debia negarse a arrancar, no quedarse sirviendo"),
                () -> assertNotEquals(0, proceso.exitValue()),
                () -> assertTrue(todo.contains("--rutaluvianos.comando=crear-admin"), todo),
                () -> assertEquals(0, cuenta("SELECT count(*) FROM identidad.usuario")));
    }

    @Test
    @DisplayName("el script es sintaxis bash valida y tiene permiso de ejecucion")
    void sintaxisValida() throws Exception {
        Process bash = new ProcessBuilder("bash", "-n", SCRIPT.toString()).redirectErrorStream(true).start();
        String salidaBash = new String(bash.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, bash.waitFor(), salidaBash);
        assertTrue(Files.isExecutable(SCRIPT), "el script tiene permiso de ejecucion");
    }

    @Test
    @DisplayName("shellcheck (si esta instalado) no encuentra problemas en el script; si no, queda NO verificado")
    void shellcheck() throws Exception {
        boolean hayShellcheck = new ProcessBuilder("sh", "-c", "command -v shellcheck").start().waitFor() == 0;
        assumeTrue(hayShellcheck, "shellcheck no esta instalado: NO verificado");
        Process sc = new ProcessBuilder("shellcheck", SCRIPT.toString()).redirectErrorStream(true).start();
        String salida = new String(sc.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, sc.waitFor(), salida);
    }

    // ------------------------------------------------------------------
    // Apoyo: procesos
    // ------------------------------------------------------------------

    /** Configuracion completa y valida del servicio, SIN leer el .env real del repo. */
    private static Map<String, String> entornoBase(String entorno) {
        Map<String, String> variables = new LinkedHashMap<>();
        variables.put("ENTORNO", entorno);
        variables.put("IDENTIDAD_DB_URL", POSTGRES.getJdbcUrl());
        variables.put("IDENTIDAD_DB_USUARIO", POSTGRES.getUsername());
        variables.put("IDENTIDAD_DB_CONTRASENA", POSTGRES.getPassword());
        variables.put("IDENTIDAD_JWT_CLAVE_PRIVADA", ClavesDeJwtDePrueba.pem());
        variables.put("IDENTIDAD_SEGUNDO_PASO_CLAVE", ClaveDeCifradoDePrueba.clave());
        return variables;
    }

    /** Donde cada proceso escribe su salida: archivos temporales, para no bloquearse por una tuberia llena. */
    private static final Map<Process, Path[]> SALIDAS = new java.util.concurrent.ConcurrentHashMap<>();

    private static Process lanzar(Map<String, String> entorno, String... argumentos) throws IOException {
        List<String> orden = new ArrayList<>(List.of("bash", SCRIPT.toString()));
        orden.addAll(List.of(argumentos));
        ProcessBuilder pb = new ProcessBuilder(orden);
        pb.environment().clear();
        pb.environment().put("PATH", System.getenv("PATH"));
        pb.environment().put("HOME", System.getProperty("java.io.tmpdir"));
        // Que el script no cargue el .env real del repo ni use el .jar de un build anterior.
        pb.environment().put("IDENTIDAD_ENV_FILE", "/no/existe/.env");
        pb.environment().put("IDENTIDAD_CLASSPATH", System.getProperty("java.class.path"));
        pb.environment().putAll(entorno);
        Path salida = Files.createTempFile("crear-admin-salida", ".txt");
        Path errores = Files.createTempFile("crear-admin-errores", ".txt");
        pb.redirectOutput(salida.toFile());
        pb.redirectError(errores.toFile());
        Process proceso = pb.start();
        SALIDAS.put(proceso, new Path[] {salida, errores});
        return proceso;
    }

    private static void escribir(Process proceso, String texto) throws IOException {
        proceso.getOutputStream().write(texto.getBytes(StandardCharsets.UTF_8));
        proceso.getOutputStream().close();
    }

    private static Resultado terminar(Process proceso) throws Exception {
        boolean termino = proceso.waitFor(150, TimeUnit.SECONDS);
        if (!termino) {
            proceso.destroyForcibly().waitFor();
        }
        Path[] archivos = SALIDAS.remove(proceso);
        Resultado resultado = new Resultado(proceso.exitValue(),
                Files.readString(archivos[0], StandardCharsets.UTF_8),
                Files.readString(archivos[1], StandardCharsets.UTF_8));
        Files.deleteIfExists(archivos[0]);
        Files.deleteIfExists(archivos[1]);
        if (!termino) {
            throw new AssertionError("el script no termino en 150 s:\n" + resultado.todo());
        }
        return resultado;
    }

    private static Resultado correr(Map<String, String> entorno, String entrada, String... argumentos) throws Exception {
        Process proceso = lanzar(entorno, argumentos);
        escribir(proceso, entrada);
        return terminar(proceso);
    }

    private static String salidaDe(Process proceso) throws Exception {
        proceso.waitFor(30, TimeUnit.SECONDS);
        Path[] archivos = SALIDAS.get(proceso);
        return Files.readString(archivos[0], StandardCharsets.UTF_8) + Files.readString(archivos[1], StandardCharsets.UTF_8);
    }

    private static String contrasenaMostrada(String salida) {
        Matcher m = FORMA_DE_CONTRASENA.matcher(salida);
        assertTrue(m.find(), "la salida debia mostrar la contraseña temporal:\n" + salida);
        return m.group();
    }

    private static int apariciones(String texto, String buscado) {
        return texto.split(Pattern.quote(buscado), -1).length - 1;
    }

    private static void esperarA(java.util.function.BooleanSupplier condicion, int segundos, String mensaje)
            throws InterruptedException {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(segundos);
        while (System.nanoTime() < limite) {
            if (condicion.getAsBoolean()) {
                return;
            }
            Thread.sleep(250);
        }
        throw new AssertionError("Tiempo agotado: " + mensaje);
    }

    // ------------------------------------------------------------------
    // Apoyo: base de datos
    // ------------------------------------------------------------------

    private static Connection conexion() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private static void ejecutarSql(String sql) throws SQLException {
        try (Connection c = conexion(); Statement s = c.createStatement()) {
            s.execute(sql);
        }
    }

    private static void migrar() {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .schemas("identidad").defaultSchema("identidad").locations("classpath:db/migration")
                .load().migrate();
    }

    /** Cuenta filas; si el esquema ni existe todavia, cuenta 0 (nadie creo nada). */
    private static int cuenta(String sql) {
        try (Connection c = conexion(); Statement s = c.createStatement(); ResultSet r = s.executeQuery(sql)) {
            r.next();
            return r.getInt(1);
        } catch (SQLException fallo) {
            if ("42P01".equals(fallo.getSQLState()) || "3F000".equals(fallo.getSQLState())) {
                return 0;
            }
            throw new IllegalStateException(fallo);
        }
    }

    private static Map<String, Object> unaFila(String sql) throws SQLException {
        try (Connection c = conexion(); Statement s = c.createStatement(); ResultSet r = s.executeQuery(sql)) {
            assertTrue(r.next(), "se esperaba una fila: " + sql);
            Map<String, Object> fila = new LinkedHashMap<>();
            for (int i = 1; i <= r.getMetaData().getColumnCount(); i++) {
                fila.put(r.getMetaData().getColumnLabel(i), r.getObject(i));
            }
            assertFalse(r.next(), "se esperaba UNA sola fila: " + sql);
            return fila;
        }
    }

    private static List<String> tablasQueContienen(String texto) throws SQLException {
        List<String> tablas = new ArrayList<>();
        try (Connection c = conexion(); Statement s = c.createStatement();
                ResultSet r = s.executeQuery("""
                        SELECT table_name FROM information_schema.tables
                        WHERE table_schema = 'identidad' AND table_type = 'BASE TABLE'
                        """)) {
            while (r.next()) {
                tablas.add(r.getString(1));
            }
        }
        List<String> contaminadas = new ArrayList<>();
        for (String tabla : tablas) {
            if (cuenta("SELECT count(*) FROM identidad.\"%s\" t WHERE t::text LIKE '%%%s%%'".formatted(tabla, texto)) > 0) {
                contaminadas.add(tabla);
            }
        }
        return contaminadas;
    }
}
