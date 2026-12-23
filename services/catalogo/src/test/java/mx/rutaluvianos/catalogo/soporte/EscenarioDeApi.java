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

    /**
     * Un negocio ya aprobado ({@code ACTIVO}) con un plan SIN límites (todos nulos). Se inserta saltándose los disparadores
     * (solo el superusuario puede): el camino normal de aprobación se prueba en sus propias pruebas.
     */
    public static UUID crearNegocioActivo(String base, String nombre) {
        return crearNegocioActivoConPlan(base, nombre, null, null);
    }

    /** Un negocio {@code ACTIVO} con los límites que se pidan ({@code null} = sin límite). */
    public static UUID crearNegocioActivoConPlan(String base, String nombre, Integer maxProductos, Integer maxUnidades) {
        UUID id = UUID.randomUUID();
        ejecutar(base, "SET session_replication_role = replica", """
                INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, estado, creado_en)
                VALUES ('%s', gen_random_uuid(), '%s', 'ACTIVO', now())
                """.formatted(id, nombre));
        fijarPlan(base, id, maxProductos, maxUnidades);
        return id;
    }

    /** Fija (o reemplaza) la fila de límites de un negocio, como superusuario. */
    public static void fijarPlan(String base, UUID negocioId, Integer maxProductos, Integer maxUnidades) {
        ejecutar(base, """
                INSERT INTO catalogo.limite_de_plan_negocio (negocio_id, max_productos, max_unidades, creado_en, actualizado_en)
                VALUES ('%s', %s, %s, now(), now())
                ON CONFLICT (negocio_id) DO UPDATE SET max_productos = EXCLUDED.max_productos, max_unidades = EXCLUDED.max_unidades
                """.formatted(negocioId, maxProductos == null ? "NULL" : maxProductos, maxUnidades == null ? "NULL" : maxUnidades));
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
