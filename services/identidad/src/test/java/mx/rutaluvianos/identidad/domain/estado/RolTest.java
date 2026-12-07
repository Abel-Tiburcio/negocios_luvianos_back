package mx.rutaluvianos.identidad.domain.estado;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.error.RolInvalido;

/**
 * El catálogo de roles de docs/43 §1 y el ámbito de cada uno (docs/69 §4).
 *
 * <p>La prueba que de verdad importa aquí es la del <strong>ámbito</strong>: es lo que decide si la base
 * exige {@code negocio_id} o lo prohíbe, y equivocarse significa dejar «dueño de nada» o «admin del
 * negocio de alguien».</p>
 */
class RolTest {

    @Test
    @DisplayName("son diez, con los códigos exactos de docs/43 §1 (sin inventar ni sobrar)")
    void losDiezRolesDelDocumento() {
        List<String> esperados = List.of(
                "admin", "operador", "cobranza", "soporte", "dueno",
                "encargado", "empleado", "repartidor", "transportista", "cliente");

        assertAll(
                () -> assertEquals(10, Rol.values().length),
                () -> assertEquals(esperados,
                        Arrays.stream(Rol.values()).map(Rol::codigo).toList()));
    }

    @Test
    @DisplayName("admin, operador, cobranza y soporte son de plataforma: sin negocio")
    void losCuatroDePlataforma() {
        assertAll(
                () -> assertEquals(Ambito.PLATAFORMA, Rol.ADMIN.ambito()),
                () -> assertEquals(Ambito.PLATAFORMA, Rol.OPERADOR.ambito()),
                () -> assertEquals(Ambito.PLATAFORMA, Rol.COBRANZA.ambito()),
                () -> assertEquals(Ambito.PLATAFORMA, Rol.SOPORTE.ambito()),
                () -> assertFalse(Rol.ADMIN.esDeNegocio()),
                () -> assertFalse(Rol.SOPORTE.esDeNegocio()),
                () -> assertFalse(Rol.ADMIN.ambito().exigeNegocio()));
    }

    @Test
    @DisplayName("dueno, encargado y empleado son de negocio: exigen negocio_id")
    void losTresDeNegocio() {
        assertAll(
                () -> assertEquals(Ambito.NEGOCIO, Rol.DUENO.ambito()),
                () -> assertEquals(Ambito.NEGOCIO, Rol.ENCARGADO.ambito()),
                () -> assertEquals(Ambito.NEGOCIO, Rol.EMPLEADO.ambito()),
                () -> assertTrue(Rol.DUENO.esDeNegocio()),
                () -> assertTrue(Rol.ENCARGADO.esDeNegocio()),
                () -> assertTrue(Rol.EMPLEADO.esDeNegocio()),
                () -> assertTrue(Rol.DUENO.ambito().exigeNegocio()));
    }

    @Test
    @DisplayName("repartidor, transportista y cliente son globales: no son plantilla de un negocio")
    void losTresGlobales() {
        assertAll(
                () -> assertEquals(Ambito.GLOBAL, Rol.REPARTIDOR.ambito()),
                () -> assertEquals(Ambito.GLOBAL, Rol.TRANSPORTISTA.ambito()),
                () -> assertEquals(Ambito.GLOBAL, Rol.CLIENTE.ambito()),
                () -> assertFalse(Rol.REPARTIDOR.esDeNegocio()),
                () -> assertFalse(Rol.TRANSPORTISTA.esDeNegocio()),
                () -> assertFalse(Rol.CLIENTE.esDeNegocio()),
                () -> assertFalse(Rol.CLIENTE.ambito().exigeNegocio()));
    }

    @Test
    @DisplayName("solo tres roles exigen negocio; los otros siete viajan sin él (docs/69 §4)")
    void soloTresExigenNegocio() {
        long conNegocio = Arrays.stream(Rol.values()).filter(Rol::esDeNegocio).count();

        assertEquals(3, conNegocio);
        assertAll(
                () -> assertEquals(4, Arrays.stream(Rol.values())
                        .filter(rol -> rol.ambito() == Ambito.PLATAFORMA).count()),
                () -> assertEquals(3, Arrays.stream(Rol.values())
                        .filter(rol -> rol.ambito() == Ambito.GLOBAL).count()));
    }

    @Test
    @DisplayName("deCodigo acepta la forma del documento sin importar mayúsculas ni espacios")
    void deCodigoEsToleranteConLaForma() {
        assertAll(
                () -> assertEquals(Rol.DUENO, Rol.deCodigo("dueno")),
                () -> assertEquals(Rol.DUENO, Rol.deCodigo("  DUENO ")),
                () -> assertEquals(Rol.TRANSPORTISTA, Rol.deCodigo("Transportista")));
    }

    @Test
    @DisplayName("deCodigo rechaza un rol inventado en vez de mapearlo a otro (docs/43 §10)")
    void deCodigoRechazaLoQueNoEstaEnElCatalogo() {
        RolInvalido inventado = assertThrows(RolInvalido.class, () -> Rol.deCodigo("superadmin"));
        RolInvalido nulo = assertThrows(RolInvalido.class, () -> Rol.deCodigo(null));

        assertAll(
                () -> assertTrue(inventado.getMessage().contains("superadmin")),
                () -> assertTrue(nulo.getMessage().contains("catálogo")),
                () -> assertTrue(Rol.buscar("superadmin").isEmpty()));
    }
}
