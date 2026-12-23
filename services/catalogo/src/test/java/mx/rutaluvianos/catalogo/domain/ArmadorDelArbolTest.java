package mx.rutaluvianos.catalogo.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.domain.estado.EstadoDeApertura;
import mx.rutaluvianos.catalogo.domain.estado.NivelDeAtributo;
import mx.rutaluvianos.catalogo.domain.modelo.AtributoDeCategoria;
import mx.rutaluvianos.catalogo.domain.modelo.Categoria;
import mx.rutaluvianos.catalogo.domain.politica.ArmadorDelArbol;
import mx.rutaluvianos.catalogo.domain.valor.NodoDelArbol;
import mx.rutaluvianos.catalogo.domain.valor.NombreDeCatalogo;

/** docs/86 K2 (público: solo abiertas), K3 (2 niveles) y K12 (las hijas heredan los atributos del padre). */
class ArmadorDelArbolTest {

    private static final Instant T = Instant.parse("2026-12-22T10:00:00Z");

    private static Categoria cat(UUID padre, String nombre, EstadoDeApertura estado) {
        return new Categoria(UUID.randomUUID(), padre, NombreDeCatalogo.de(nombre), estado, 0L, T, T);
    }

    private static AtributoDeCategoria attr(Categoria c, String nombre) {
        return new AtributoDeCategoria(UUID.randomUUID(), c.id(), NombreDeCatalogo.de(nombre), NivelDeAtributo.PRODUCTO,
                false, false, 0L, T, T);
    }

    private static List<String> nombres(List<NodoDelArbol> nodos) {
        return nodos.stream().map(n -> n.categoria().nombre().texto()).toList();
    }

    @Test
    void k2_el_publico_no_ve_cerradas_ni_prohibidas_ni_las_hijas_de_una_cerrada() {
        Categoria alimentos = cat(null, "Alimentos", EstadoDeApertura.ABIERTA);
        Categoria abarrotes = cat(alimentos.id(), "Abarrotes", EstadoDeApertura.ABIERTA);
        Categoria vinos = cat(alimentos.id(), "Vinos", EstadoDeApertura.CERRADA);
        Categoria alcohol = cat(null, "Alcohol", EstadoDeApertura.CERRADA);
        Categoria cervezas = cat(alcohol.id(), "Cervezas", EstadoDeApertura.ABIERTA);
        Categoria armas = cat(null, "Armas", EstadoDeApertura.PROHIBIDA);

        List<NodoDelArbol> arbol = ArmadorDelArbol.publico(List.of(alimentos, abarrotes, vinos, alcohol, cervezas, armas), List.of());

        assertThat(nombres(arbol)).containsExactly("Alimentos");
        assertThat(nombres(arbol.getFirst().hijas())).containsExactly("Abarrotes");
    }

    @Test
    void el_completo_trae_todo_para_el_admin() {
        Categoria alcohol = cat(null, "Alcohol", EstadoDeApertura.CERRADA);
        Categoria armas = cat(null, "Armas", EstadoDeApertura.PROHIBIDA);
        Categoria cervezas = cat(alcohol.id(), "Cervezas", EstadoDeApertura.ABIERTA);
        List<NodoDelArbol> arbol = ArmadorDelArbol.completo(List.of(armas, cervezas, alcohol), List.of());
        assertThat(nombres(arbol)).containsExactly("Alcohol", "Armas");
        assertThat(nombres(arbol.getFirst().hijas())).containsExactly("Cervezas");
    }

    @Test
    void k3_el_arbol_tiene_dos_niveles_las_hijas_no_traen_hijas() {
        Categoria raiz = cat(null, "Hogar", EstadoDeApertura.ABIERTA);
        Categoria hija = cat(raiz.id(), "Limpieza", EstadoDeApertura.ABIERTA);
        NodoDelArbol nodo = ArmadorDelArbol.completo(List.of(raiz, hija), List.of()).getFirst();
        assertThat(nodo.hijas()).hasSize(1);
        assertThat(nodo.hijas().getFirst().hijas()).isEmpty();
    }

    @Test
    void k12_la_hija_trae_sus_atributos_y_los_del_padre_el_padre_solo_los_suyos() {
        Categoria hogar = cat(null, "Hogar", EstadoDeApertura.ABIERTA);
        Categoria limpieza = cat(hogar.id(), "Limpieza", EstadoDeApertura.ABIERTA);
        Categoria ferreteria = cat(hogar.id(), "Ferretería", EstadoDeApertura.ABIERTA);
        AtributoDeCategoria marca = attr(hogar, "Marca");
        AtributoDeCategoria aroma = attr(limpieza, "Aroma");

        NodoDelArbol nodo = ArmadorDelArbol.publico(List.of(hogar, limpieza, ferreteria), List.of(marca, aroma)).getFirst();

        assertThat(nodo.propios()).containsExactly(marca);
        assertThat(nodo.heredados()).isEmpty();
        NodoDelArbol conAroma = nodo.hijas().stream().filter(h -> h.categoria().equals(limpieza)).findFirst().orElseThrow();
        assertThat(conAroma.propios()).containsExactly(aroma);
        assertThat(conAroma.heredados()).containsExactly(marca);
        NodoDelArbol sinPropios = nodo.hijas().stream().filter(h -> h.categoria().equals(ferreteria)).findFirst().orElseThrow();
        assertThat(sinPropios.propios()).isEmpty();
        assertThat(sinPropios.heredados()).containsExactly(marca);
    }

    @Test
    void el_orden_es_estable_por_nombre_sin_acentos_ni_mayusculas() {
        Categoria b = cat(null, "bebidas", EstadoDeApertura.ABIERTA);
        Categoria a = cat(null, "Árboles", EstadoDeApertura.ABIERTA);
        Categoria c = cat(null, "Comida", EstadoDeApertura.ABIERTA);
        assertThat(nombres(ArmadorDelArbol.publico(List.of(c, b, a), List.of()))).containsExactly("Árboles", "bebidas", "Comida");
    }
}
