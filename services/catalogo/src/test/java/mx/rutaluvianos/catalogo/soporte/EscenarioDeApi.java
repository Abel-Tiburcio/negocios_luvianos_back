package mx.rutaluvianos.catalogo.soporte;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;

/**
 * Ayudas comunes de las pruebas de API: crear negocios reales como superusuario (no hay endpoint que los cree
 * todavía) y contar filas saltándose la RLS, que es lo único que sabe «la verdad» sin pasar por la aplicación.
 */
public final class EscenarioDeApi {

    private EscenarioDeApi() {
    }

    public static UUID crearNegocio(String base, String nombre) {
        UUID id = UUID.randomUUID();
        try (Connection c = PostgresDePrueba.superusuario(base); Statement s = c.createStatement()) {
            s.execute("""
                    INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, creado_en)
                    VALUES ('%s', gen_random_uuid(), '%s', now())
                    """.formatted(id, nombre));
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
        return id;
    }

    /** Cuántas filas hay de verdad (como superusuario). */
    public static long contar(String base, String sql) {
        try (Connection c = PostgresDePrueba.superusuario(base); Statement s = c.createStatement();
                var r = s.executeQuery(sql)) {
            r.next();
            return r.getLong(1);
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    public static void ejecutar(String base, String... sentencias) {
        try (Connection c = PostgresDePrueba.superusuario(base); Statement s = c.createStatement()) {
            for (String sentencia : sentencias) {
                s.execute(sentencia);
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    public static List<String> textos(String base, String sql) {
        try (Connection c = PostgresDePrueba.superusuario(base); Statement s = c.createStatement();
                var r = s.executeQuery(sql)) {
            List<String> filas = new java.util.ArrayList<>();
            while (r.next()) {
                filas.add(r.getString(1));
            }
            return filas;
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }
}
