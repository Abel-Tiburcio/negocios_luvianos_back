package mx.rutaluvianos.catalogo.soporte;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import mx.rutaluvianos.catalogo.adapter.out.persistencia.soporte.ConstructorDeConsultaDeBusqueda;

/** Pone los parámetros nombrados de la consulta de búsqueda como literales, para correrla con SQL directo en las pruebas. */
public final class SqlDeBusquedaDePrueba {

    private SqlDeBusquedaDePrueba() {
    }

    private static String literal(Object valor) {
        return switch (valor) {
            case Integer n -> n.toString();
            case Long n -> n.toString();
            case BigDecimal d -> d.toPlainString();
            case UUID u -> "'%s'".formatted(u);
            default -> "'%s'".formatted(valor.toString().replace("'", "''"));
        };
    }

    public static String conLiterales(ConstructorDeConsultaDeBusqueda.ConsultaSql consulta) {
        String sql = consulta.sql();
        // Del nombre más largo al más corto (:a10v antes que :a1).
        List<Map.Entry<String, Object>> nombres = new ArrayList<>(consulta.parametros().entrySet());
        nombres.sort((x, y) -> y.getKey().length() - x.getKey().length());
        for (Map.Entry<String, Object> e : nombres) {
            sql = sql.replace(":%s".formatted(e.getKey()), literal(e.getValue()));
        }
        assertThat(sql).as("no queda ningún parámetro sin valor").doesNotContainPattern(":[a-z]");
        return sql;
    }
}
