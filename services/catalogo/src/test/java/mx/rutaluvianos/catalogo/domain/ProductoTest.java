package mx.rutaluvianos.catalogo.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.domain.error.NombreDeProductoInvalido;
import mx.rutaluvianos.catalogo.domain.estado.EstadoProducto;
import mx.rutaluvianos.catalogo.domain.modelo.Producto;

class ProductoTest {

    private static final Instant AHORA = Instant.parse("2026-12-22T10:00:00Z");

    @Test
    void un_producto_nuevo_siempre_nace_en_borrador_en_su_negocio() {
        UUID negocio = UUID.randomUUID();
        Producto p = Producto.borrador(UUID.randomUUID(), negocio, "  Tortillas  ", "  ", AHORA);
        assertThat(p.estado()).isEqualTo(EstadoProducto.BORRADOR);
        assertThat(p.negocioId()).isEqualTo(negocio);
        assertThat(p.nombre()).isEqualTo("Tortillas");
        assertThat(p.descripcion()).isNull();
    }

    @Test
    void el_nombre_es_obligatorio_y_tiene_largo_maximo() {
        for (String malo : new String[] {null, "", "   "}) {
            assertThatThrownBy(() -> Producto.borrador(UUID.randomUUID(), UUID.randomUUID(), malo, null, AHORA))
                    .isInstanceOf(NombreDeProductoInvalido.class);
        }
        assertThatThrownBy(() -> Producto.borrador(UUID.randomUUID(), UUID.randomUUID(),
                "x".repeat(Producto.LARGO_MAXIMO_NOMBRE + 1), null, AHORA)).isInstanceOf(NombreDeProductoInvalido.class);
        assertThatThrownBy(() -> Producto.borrador(UUID.randomUUID(), UUID.randomUUID(), "ok",
                "x".repeat(Producto.LARGO_MAXIMO_DESCRIPCION + 1), AHORA)).isInstanceOf(NombreDeProductoInvalido.class);
    }

    @Test
    void sin_negocio_o_sin_identificador_no_existe() {
        assertThatThrownBy(() -> Producto.borrador(UUID.randomUUID(), null, "ok", null, AHORA)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> Producto.borrador(null, UUID.randomUUID(), "ok", null, AHORA)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void el_nombre_no_admite_nul_ni_caracteres_de_control_ni_sustitutos_sueltos_aunque_esten_en_las_puntas() {
        String[] malos = {"a\u0000b", "\u0000", "\u0000abc", "abc\u0000", "a\u0007b", "\u001babc", "a\nb", "a\tb", "a\rb",
                "a\u007fb", "a\u0085b", "\ud800", "a\udc00b", "ab\ud83d"};
        for (String malo : malos) {
            assertThatThrownBy(() -> Producto.borrador(UUID.randomUUID(), UUID.randomUUID(), malo, null, AHORA))
                    .as("nombre %s", malo.chars().boxed().toList()).isInstanceOf(NombreDeProductoInvalido.class);
        }
        assertThat(Producto.borrador(UUID.randomUUID(), UUID.randomUUID(), "Café \ud83c\udf2e niño", null, AHORA).nombre())
                .as("acentos, emojis (par de sustitutos valido) y espacios si").isEqualTo("Café \ud83c\udf2e niño");
    }

    @Test
    void la_descripcion_no_admite_nul_ni_control_pero_si_saltos_de_linea_y_tabuladores() {
        for (String mala : new String[] {"a\u0000b", "\u0000abc", "abc\u0000", "a\u0008b", "a\u001bb", "a\u007fb", "\ud800"}) {
            assertThatThrownBy(() -> Producto.borrador(UUID.randomUUID(), UUID.randomUUID(), "ok", mala, AHORA))
                    .isInstanceOf(NombreDeProductoInvalido.class);
        }
        assertThat(Producto.borrador(UUID.randomUUID(), UUID.randomUUID(), "ok", "linea 1\nlinea 2\r\n\tsangria", AHORA).descripcion())
                .isEqualTo("linea 1\nlinea 2\r\n\tsangria");
    }
}
