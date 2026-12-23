package mx.rutaluvianos.catalogo.soporte;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * PostgreSQL 16 real (Testcontainers) para las pruebas. Un solo contenedor por JVM y <strong>una base nueva
 * por cada clase de prueba</strong>: así cada clase migra «desde cero» y no hereda filas de otra.
 *
 * <p>Tres usuarios, como en producción: el superusuario del contenedor (solo para armar y comprobar), el
 * {@code catalogo_migrador} (dueño de las tablas, migra, NO es superusuario) y {@code catalogo_app_prueba}
 * (miembro de {@code catalogo_aplicacion}: el que usa la aplicación, sin BYPASSRLS ni propiedad). Todas las
 * contraseñas son {@code cambiar_en_produccion}: el contenedor muere al terminar la prueba.</p>
 */
public final class PostgresDePrueba {

    public static final String CONTRASENA = "cambiar_en_produccion";
    public static final String MIGRADOR = "catalogo_migrador";
    public static final String APLICACION = "catalogo_app_prueba";

    private static final PostgreSQLContainer<?> CONTENEDOR = new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        CONTENEDOR.start();
        try (Connection c = superusuario("postgres"); Statement s = c.createStatement()) {
            s.execute("CREATE ROLE %s LOGIN CREATEROLE PASSWORD '%s'".formatted(MIGRADOR, CONTRASENA));
            s.execute("CREATE ROLE %s LOGIN PASSWORD '%s'".formatted(APLICACION, CONTRASENA));
        } catch (SQLException e) {
            throw new IllegalStateException("No se pudieron crear los usuarios de prueba", e);
        }
    }

    private PostgresDePrueba() {
    }

    /** Base nueva y vacía, ya migrada con {@code catalogo_migrador}; devuelve su nombre. */
    public static String baseMigrada() {
        String base = crearBaseVacia();
        migrar(base);
        darleLaAplicacionAlUsuarioDePrueba(base);
        return base;
    }

    /** Base nueva y vacía, sin migrar. */
    public static String crearBaseVacia() {
        String base = "catalogo_%s".formatted(UUID.randomUUID().toString().replace("-", ""));
        try (Connection c = superusuario("postgres"); Statement s = c.createStatement()) {
            s.execute("CREATE DATABASE %s OWNER %s".formatted(base, MIGRADOR));
        } catch (SQLException e) {
            throw new IllegalStateException("No se pudo crear la base de prueba", e);
        }
        return base;
    }

    /** Aplica las migraciones del servicio como el dueño (no superusuario). */
    public static void migrar(String base) {
        Flyway.configure()
                .dataSource(url(base), MIGRADOR, CONTRASENA)
                .schemas("catalogo")
                .defaultSchema("catalogo")
                .locations("classpath:db/migration")
                .load()
                .migrate();
    }

    /** El usuario de prueba entra al grupo que tiene los privilegios de la aplicación. */
    public static void darleLaAplicacionAlUsuarioDePrueba(String base) {
        try (Connection c = superusuario(base); Statement s = c.createStatement()) {
            s.execute("GRANT catalogo_aplicacion TO %s".formatted(APLICACION));
        } catch (SQLException e) {
            throw new IllegalStateException("No se pudo dar el rol de aplicacion", e);
        }
    }

    public static String url(String base) {
        return "jdbc:postgresql://%s:%d/%s".formatted(CONTENEDOR.getHost(), CONTENEDOR.getMappedPort(5432), base);
    }

    public static Connection superusuario(String base) throws SQLException {
        return DriverManager.getConnection(url(base), CONTENEDOR.getUsername(), CONTENEDOR.getPassword());
    }

    public static Connection migrador(String base) throws SQLException {
        return DriverManager.getConnection(url(base), MIGRADOR, CONTRASENA);
    }

    public static Connection aplicacion(String base) throws SQLException {
        return DriverManager.getConnection(url(base), APLICACION, CONTRASENA);
    }

    /** Propiedades de Spring para que la aplicación use esta base con sus dos usuarios. */
    public static void propiedades(org.springframework.test.context.DynamicPropertyRegistry registro, String base) {
        registro.add("spring.datasource.url", () -> url(base));
        registro.add("spring.datasource.username", () -> APLICACION);
        registro.add("spring.datasource.password", () -> CONTRASENA);
        registro.add("spring.flyway.url", () -> url(base));
        registro.add("spring.flyway.user", () -> MIGRADOR);
        registro.add("spring.flyway.password", () -> CONTRASENA);
    }
}
