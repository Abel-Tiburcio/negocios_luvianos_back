package mx.rutaluvianos.catalogo.adapter.out.persistencia.soporte;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.domain.estado.OrdenDeBusqueda;
import mx.rutaluvianos.catalogo.domain.valor.ConsultaDeBusqueda;
import mx.rutaluvianos.catalogo.domain.valor.LimitesDeBusqueda;

/** B8: el SQL de la búsqueda nunca lleva valores del usuario; el orden sale de una lista cerrada; todo va en una sola sentencia. */
class ConstructorDeConsultaDeBusquedaTest {

    private static final LimitesDeBusqueda LIMITES = new LimitesDeBusqueda(80, 8, 5, 20, 50, 10_000);

    @Test
    void ningun_valor_del_usuario_entra_al_texto_del_sql_solo_parametros_con_nombre() {
        UUID cat = UUID.randomUUID();
        UUID zona = UUID.randomUUID();
        UUID atr = UUID.randomUUID();
        String veneno = "x'; DROP TABLE catalogo.producto; --";
        ConsultaDeBusqueda c = ConsultaDeBusqueda.de(LIMITES, "%s_ ñandú".formatted(veneno.substring(0, 2)), cat.toString(),
                List.of("%s:Ro'jo".formatted(atr)), "10", "20.50", zona.toString(), "precio_asc", "2", "7");
        ConstructorDeConsultaDeBusqueda.ConsultaSql q = ConstructorDeConsultaDeBusqueda.construir(c);

        assertThat(q.sql()).doesNotContain(cat.toString()).doesNotContain(zona.toString()).doesNotContain(atr.toString())
                .doesNotContain("Ro'jo").doesNotContain("ñandú").doesNotContain("20.50").doesNotContain("DROP");
        assertThat(q.parametros().values()).contains(cat, zona, atr, "Ro'jo");
        assertThat(((Number) q.parametros().get("limite")).intValue()).isEqualTo(7);
        assertThat(((Number) q.parametros().get("desde")).intValue()).isEqualTo(14);
        // Todo parámetro nombrado en el SQL tiene valor y todo valor tiene su lugar.
        Matcher m = Pattern.compile("(?<![:\\w]):([a-z][a-z0-9]*)").matcher(q.sql());
        java.util.Set<String> usados = new java.util.TreeSet<>();
        while (m.find()) {
            usados.add(m.group(1));
        }
        assertThat(usados).containsExactlyInAnyOrderElementsOf(q.parametros().keySet());
    }

    @Test
    void es_una_sola_sentencia_de_lectura() {
        ConsultaDeBusqueda c = ConsultaDeBusqueda.de(LIMITES, "pan", null, List.of(), null, null, null, null, null, null);
        String sql = ConstructorDeConsultaDeBusqueda.construir(c).sql();
        assertThat(sql).doesNotContain(";").startsWith("WITH").doesNotContainIgnoringCase("INSERT").doesNotContainIgnoringCase("UPDATE ")
                .doesNotContainIgnoringCase("DELETE").doesNotContainIgnoringCase("LIKE");
        assertThat(sql).as("el estado y el negocio activos se piden en la consulta además de la RLS").contains("p.estado = 'ACTIVO'")
                .contains("n.estado = 'ACTIVO'").contains("a.stock > a.stock_reservado");
    }

    @Test
    void cada_orden_tiene_su_clausula_fija_con_desempate_por_id() {
        assertThat(ConstructorDeConsultaDeBusqueda.orden(OrdenDeBusqueda.PRECIO_ASC, "")).isEqualTo("precio_desde ASC, id ASC");
        assertThat(ConstructorDeConsultaDeBusqueda.orden(OrdenDeBusqueda.PRECIO_DESC, "")).isEqualTo("precio_desde DESC, id ASC");
        assertThat(ConstructorDeConsultaDeBusqueda.orden(OrdenDeBusqueda.RECIENTE, "")).isEqualTo("creado_en DESC, id DESC");
        assertThat(ConstructorDeConsultaDeBusqueda.orden(OrdenDeBusqueda.RELEVANCIA, "pg."))
                .isEqualTo("pg.puntos DESC, pg.creado_en DESC, pg.id DESC");
    }

    @Test
    void sin_filtros_no_hay_parametros_de_filtro_y_con_texto_hay_uno_por_palabra() {
        ConsultaDeBusqueda sin = ConsultaDeBusqueda.de(LIMITES, null, null, List.of(), null, null, null, null, null, null);
        assertThat(ConstructorDeConsultaDeBusqueda.construir(sin).parametros()).containsOnlyKeys("limite", "desde");
        ConsultaDeBusqueda con = ConsultaDeBusqueda.de(LIMITES, "uno dos tres", null, List.of(), null, null, null, null, null, null);
        assertThat(ConstructorDeConsultaDeBusqueda.construir(con).parametros()).containsOnlyKeys("t0", "t1", "t2", "limite", "desde");
    }
}
