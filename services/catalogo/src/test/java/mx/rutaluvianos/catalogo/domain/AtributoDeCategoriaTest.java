package mx.rutaluvianos.catalogo.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.domain.error.CategoriaProhibidaNoCambia;
import mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeApertura;
import mx.rutaluvianos.catalogo.domain.estado.NivelDeAtributo;
import mx.rutaluvianos.catalogo.domain.modelo.AtributoDeCategoria;
import mx.rutaluvianos.catalogo.domain.modelo.Categoria;
import mx.rutaluvianos.catalogo.domain.valor.NombreDeCatalogo;

/** docs/86 K10: el atributo lleva nivel, obligatorio y visible_en_filtro; K7: una prohibida no lleva atributos. */
class AtributoDeCategoriaTest {

    private static final Instant T0 = Instant.parse("2026-12-22T10:00:00Z");
    private static final Instant T1 = Instant.parse("2026-12-22T11:00:00Z");

    private static Categoria categoria(EstadoDeApertura estado) {
        if (estado == EstadoDeApertura.PROHIBIDA) {
            return new Categoria(UUID.randomUUID(), null, NombreDeCatalogo.de("Juguetes"), estado, 0L, T0, T0);
        }
        return Categoria.nueva(UUID.randomUUID(), null, NombreDeCatalogo.de("Juguetes"), estado, T0);
    }

    @Test
    void k10_el_atributo_nuevo_lleva_nivel_obligatorio_y_filtro() {
        Categoria juguetes = categoria(EstadoDeApertura.ABIERTA);
        AtributoDeCategoria marca = AtributoDeCategoria.nuevo(UUID.randomUUID(), juguetes, NombreDeCatalogo.de("Marca"),
                NivelDeAtributo.PRODUCTO, true, true, T0);
        assertThat(marca.categoriaId()).isEqualTo(juguetes.id());
        assertThat(marca.nivel()).isEqualTo(NivelDeAtributo.PRODUCTO);
        assertThat(marca.obligatorio()).isTrue();
        assertThat(marca.visibleEnFiltro()).isTrue();
        assertThat(marca.version()).isZero();
        AtributoDeCategoria piezas = AtributoDeCategoria.nuevo(UUID.randomUUID(), juguetes, NombreDeCatalogo.de("Piezas"),
                NivelDeAtributo.ARTICULO, false, false, T0);
        assertThat(piezas.nivel()).isEqualTo(NivelDeAtributo.ARTICULO);
        assertThat(piezas.obligatorio()).isFalse();
        assertThat(piezas.visibleEnFiltro()).isFalse();
    }

    @Test
    void k7_una_prohibida_no_lleva_atributos_nuevos_ni_cambios() {
        Categoria prohibida = categoria(EstadoDeApertura.PROHIBIDA);
        assertThatThrownBy(() -> AtributoDeCategoria.nuevo(UUID.randomUUID(), prohibida, NombreDeCatalogo.de("Calibre"),
                NivelDeAtributo.PRODUCTO, false, false, T0)).isInstanceOf(CategoriaProhibidaNoCambia.class);
        AtributoDeCategoria existente = new AtributoDeCategoria(UUID.randomUUID(), prohibida.id(),
                NombreDeCatalogo.de("Calibre"), NivelDeAtributo.PRODUCTO, false, false, 0L, T0, T0);
        assertThatThrownBy(() -> existente.cambiar(prohibida, existente.nombre(), true, true, 0L, T1))
                .isInstanceOf(CategoriaProhibidaNoCambia.class);
    }

    @Test
    void cambiar_conserva_el_nivel_y_exige_la_version_vigente() {
        Categoria juguetes = categoria(EstadoDeApertura.ABIERTA);
        AtributoDeCategoria original = new AtributoDeCategoria(UUID.randomUUID(), juguetes.id(),
                NombreDeCatalogo.de("Material"), NivelDeAtributo.ARTICULO, false, false, 2L, T0, T0);
        AtributoDeCategoria cambiado = original.cambiar(juguetes, NombreDeCatalogo.de("Material principal"), true, true, 2L, T1);
        assertThat(cambiado.nivel()).isEqualTo(NivelDeAtributo.ARTICULO);
        assertThat(cambiado.obligatorio()).isTrue();
        assertThat(cambiado.visibleEnFiltro()).isTrue();
        assertThat(cambiado.nombre().texto()).isEqualTo("Material principal");
        assertThat(cambiado.actualizadoEn()).isEqualTo(T1);
        assertThatThrownBy(() -> original.cambiar(juguetes, original.nombre(), true, true, 1L, T1))
                .isInstanceOf(VersionDesactualizada.class);
    }
}
