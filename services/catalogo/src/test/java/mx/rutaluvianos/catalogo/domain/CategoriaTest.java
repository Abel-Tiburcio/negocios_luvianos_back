package mx.rutaluvianos.catalogo.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.domain.error.AperturaNoPermitida;
import mx.rutaluvianos.catalogo.domain.error.CategoriaDemasiadoProfunda;
import mx.rutaluvianos.catalogo.domain.error.CategoriaProhibidaNoCambia;
import mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeApertura;
import mx.rutaluvianos.catalogo.domain.modelo.Categoria;
import mx.rutaluvianos.catalogo.domain.valor.NombreDeCatalogo;

/** docs/86 K3 (2 niveles), K7 (prohibidas nunca cambian), K8/K9 (abrir y cerrar), K16 (versión). */
class CategoriaTest {

    private static final Instant T0 = Instant.parse("2026-12-22T10:00:00Z");
    private static final Instant T1 = Instant.parse("2026-12-22T11:00:00Z");

    private static NombreDeCatalogo n(String texto) {
        return NombreDeCatalogo.de(texto);
    }

    private static Categoria raiz(EstadoDeApertura estado) {
        if (estado == EstadoDeApertura.PROHIBIDA) {
            // Las prohibidas entran por migración: no hay otra forma de tenerlas.
            return new Categoria(UUID.randomUUID(), null, n("Alimentos"), estado, 0L, T0, T0);
        }
        return Categoria.nueva(UUID.randomUUID(), null, n("Alimentos"), estado, T0);
    }

    @Test
    void k3_una_categoria_de_nivel_1_no_tiene_padre_y_nace_en_version_cero() {
        Categoria raiz = raiz(EstadoDeApertura.ABIERTA);
        assertThat(raiz.padreId()).isNull();
        assertThat(raiz.esRaiz()).isTrue();
        assertThat(raiz.version()).isZero();
        assertThat(raiz.creadoEn()).isEqualTo(T0);
    }

    @Test
    void h01_nadie_crea_una_categoria_prohibida_ni_de_nivel_1_ni_hija() {
        Categoria raiz = raiz(EstadoDeApertura.ABIERTA);
        assertThatThrownBy(() -> Categoria.nueva(UUID.randomUUID(), null, n("Pirotecnia"), EstadoDeApertura.PROHIBIDA, T0))
                .isInstanceOf(AperturaNoPermitida.class);
        assertThatThrownBy(() -> Categoria.nueva(UUID.randomUUID(), raiz, n("Cohetes"), EstadoDeApertura.PROHIBIDA, T0))
                .isInstanceOf(AperturaNoPermitida.class);
    }

    @Test
    void k3_una_hija_cuelga_de_una_raiz() {
        Categoria raiz = raiz(EstadoDeApertura.ABIERTA);
        Categoria hija = Categoria.nueva(UUID.randomUUID(), raiz, n("Abarrotes"), EstadoDeApertura.ABIERTA, T0);
        assertThat(hija.padreId()).isEqualTo(raiz.id());
        assertThat(hija.esRaiz()).isFalse();
    }

    @Test
    void k3_no_hay_tercer_nivel() {
        Categoria raiz = raiz(EstadoDeApertura.ABIERTA);
        Categoria hija = Categoria.nueva(UUID.randomUUID(), raiz, n("Abarrotes"), EstadoDeApertura.ABIERTA, T0);
        assertThatThrownBy(() -> Categoria.nueva(UUID.randomUUID(), hija, n("Enlatados"), EstadoDeApertura.ABIERTA, T0))
                .isInstanceOf(CategoriaDemasiadoProfunda.class);
    }

    @Test
    void k7_no_se_crean_hijas_dentro_de_una_prohibida() {
        Categoria prohibida = raiz(EstadoDeApertura.PROHIBIDA);
        assertThatThrownBy(() -> Categoria.nueva(UUID.randomUUID(), prohibida, n("Cohetes"), EstadoDeApertura.ABIERTA, T0))
                .isInstanceOf(CategoriaProhibidaNoCambia.class);
    }

    @Test
    void k7_una_prohibida_no_pasa_a_abierta_ni_a_cerrada_ni_se_renombra_ni_se_repite_en_prohibida() {
        Categoria prohibida = raiz(EstadoDeApertura.PROHIBIDA);
        for (EstadoDeApertura destino : EstadoDeApertura.values()) {
            assertThatThrownBy(() -> prohibida.cambiar(n("Otro nombre"), destino, 0L, T1))
                    .as("a %s", destino).isInstanceOf(CategoriaProhibidaNoCambia.class);
            assertThatThrownBy(() -> prohibida.cambiar(prohibida.nombre(), destino, 0L, T1))
                    .as("mismo nombre a %s", destino).isInstanceOf(CategoriaProhibidaNoCambia.class);
        }
    }

    @Test
    void k7_una_prohibida_no_cambia_ni_con_version_vieja() {
        Categoria prohibida = raiz(EstadoDeApertura.PROHIBIDA);
        assertThatThrownBy(() -> prohibida.cambiar(prohibida.nombre(), EstadoDeApertura.ABIERTA, 99L, T1))
                .isInstanceOf(CategoriaProhibidaNoCambia.class);
    }

    @Test
    void una_existente_no_pasa_a_prohibida() {
        for (EstadoDeApertura origen : new EstadoDeApertura[] {EstadoDeApertura.ABIERTA, EstadoDeApertura.CERRADA}) {
            Categoria categoria = raiz(origen);
            assertThatThrownBy(() -> categoria.cambiar(categoria.nombre(), EstadoDeApertura.PROHIBIDA, 0L, T1))
                    .as("desde %s", origen).isInstanceOf(AperturaNoPermitida.class);
        }
    }

    @Test
    void k8_una_cerrada_se_abre_y_conserva_todo_lo_demas() {
        Categoria cerrada = raiz(EstadoDeApertura.CERRADA);
        Categoria abierta = cerrada.cambiar(cerrada.nombre(), EstadoDeApertura.ABIERTA, 0L, T1);
        assertThat(abierta.estado()).isEqualTo(EstadoDeApertura.ABIERTA);
        assertThat(abierta.id()).isEqualTo(cerrada.id());
        assertThat(abierta.padreId()).isEqualTo(cerrada.padreId());
        assertThat(abierta.nombre()).isEqualTo(cerrada.nombre());
        assertThat(abierta.creadoEn()).isEqualTo(T0);
        assertThat(abierta.actualizadoEn()).isEqualTo(T1);
        assertThat(cerrada.estado()).as("la original no cambia (inmutable)").isEqualTo(EstadoDeApertura.CERRADA);
    }

    @Test
    void k9_una_abierta_se_cierra() {
        Categoria abierta = raiz(EstadoDeApertura.ABIERTA);
        assertThat(abierta.cambiar(abierta.nombre(), EstadoDeApertura.CERRADA, 0L, T1).estado())
                .isEqualTo(EstadoDeApertura.CERRADA);
    }

    @Test
    void k16_con_una_version_que_no_es_la_vigente_no_se_cambia_nada() {
        Categoria categoria = new Categoria(UUID.randomUUID(), null, n("Hogar"), EstadoDeApertura.ABIERTA, 3L, T0, T0);
        assertThatThrownBy(() -> categoria.cambiar(n("Casa"), EstadoDeApertura.CERRADA, 2L, T1))
                .isInstanceOf(VersionDesactualizada.class);
        assertThatThrownBy(() -> categoria.cambiar(n("Casa"), EstadoDeApertura.CERRADA, 4L, T1))
                .isInstanceOf(VersionDesactualizada.class);
        assertThat(categoria.cambiar(n("Casa"), EstadoDeApertura.CERRADA, 3L, T1).nombre().texto()).isEqualTo("Casa");
    }
}
