package mx.rutaluvianos.catalogo.persistencia;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.adapter.out.persistencia.soporte.ConstructorDeConsultaDeBusqueda;
import mx.rutaluvianos.catalogo.domain.valor.ConsultaDeBusqueda;
import mx.rutaluvianos.catalogo.domain.valor.LimitesDeBusqueda;
import mx.rutaluvianos.catalogo.soporte.DatosDeBusqueda;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.SqlDeBusquedaDePrueba;

/**
 * Defensa en profundidad (docs/93 B2, B3, B12): la consulta de la búsqueda por sí sola, SIN la RLS (corre como superusuario, que la
 * salta), ya deja fuera lo que no está publicado. Si alguien debilita una política, la consulta sigue sin mostrar un borrador, un
 * negocio suspendido ni una sucursal inactiva.
 */
class BusquedaSqlSinRlsTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final DatosDeBusqueda DATOS = new DatosDeBusqueda(BASE);
    private static final LimitesDeBusqueda LIMITES = new LimitesDeBusqueda(80, 8, 5, 20, 50, 10_000);

    private static List<String> ids(String categoria, String zona) throws Exception {
        ConsultaDeBusqueda c = ConsultaDeBusqueda.de(LIMITES, null, categoria, List.of(), null, null, zona, null, null, null);
        String sql = SqlDeBusquedaDePrueba.conLiterales(ConstructorDeConsultaDeBusqueda.construir(c));
        List<String> ids = new ArrayList<>();
        try (Connection con = PostgresDePrueba.superusuario(BASE); Statement s = con.createStatement(); ResultSet r = s.executeQuery(sql)) {
            while (r.next()) {
                if (r.getString("id") != null) {
                    ids.add(r.getString("id"));
                }
            }
        }
        return ids;
    }

    @Test
    void la_consulta_sola_excluye_borradores_pausados_agotados_negocios_no_activos_y_sucursales_inactivas() throws Exception {
        UUID categoria = DATOS.categoria("SinRls %s".formatted(UUID.randomUUID()), null);
        UUID zona = UUID.randomUUID();
        UUID bueno = DATOS.negocioActivo("Bueno");
        DATOS.sucursal(bueno, zona, true);
        UUID publicado = DATOS.productoConArticulo(bueno, "Publicado", "5.00", 2);
        moverDeCategoria(publicado, categoria);
        for (String estado : List.of("BORRADOR", "PAUSADO", "AGOTADO")) {
            UUID p = DATOS.producto(bueno, estado, null, estado, categoria, Instant.now());
            DATOS.articulo(bueno, p, "Pieza", "5.00", 2, 0);
        }
        for (String estado : List.of("EN_REVISION", "BORRADOR", "SUSPENDIDO")) {
            UUID n = DATOS.negocio("N %s".formatted(estado), estado);
            DATOS.sucursal(n, zona, true);
            UUID p = DATOS.producto(n, "De %s".formatted(estado), null, "ACTIVO", categoria, Instant.now());
            DATOS.articulo(n, p, "Pieza", "5.00", 2, 0);
        }
        UUID inactiva = DATOS.negocioActivo("Sucursal inactiva");
        DATOS.sucursal(inactiva, zona, false);
        UUID pInactiva = DATOS.producto(inactiva, "Inactiva", null, "ACTIVO", categoria, Instant.now());
        DATOS.articulo(inactiva, pInactiva, "Pieza", "5.00", 2, 0);

        assertThat(ids(categoria.toString(), null)).containsExactlyInAnyOrder(publicado.toString(), pInactiva.toString());
        assertThat(ids(categoria.toString(), zona.toString())).as("solo el negocio con sucursal ACTIVA en la zona")
                .containsExactly(publicado.toString());
    }

    private static void moverDeCategoria(UUID producto, UUID categoria) {
        mx.rutaluvianos.catalogo.soporte.EscenarioDeApi.ejecutar(BASE, "SET session_replication_role = replica",
                "UPDATE catalogo.producto SET categoria_id = '%s' WHERE id = '%s'".formatted(categoria, producto));
    }
}
