package mx.rutaluvianos.catalogo.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.domain.error.SinPermiso;
import mx.rutaluvianos.catalogo.domain.estado.RolDeNegocio;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeAcceso;
import mx.rutaluvianos.catalogo.domain.valor.Actor;
import mx.rutaluvianos.catalogo.domain.valor.AsignacionDeRol;

/** Quién puede tocar el catálogo de qué negocio (docs/84 §5.2, R13, R14). */
class PoliticaDeAccesoTest {

    private static final UUID NEGOCIO = UUID.randomUUID();
    private static final UUID OTRO = UUID.randomUUID();

    private static Actor con(RolDeNegocio rol, UUID negocio) {
        return new Actor(UUID.randomUUID(), List.of(new AsignacionDeRol(rol, negocio)));
    }

    @Test
    void dueno_y_encargado_escriben_en_su_negocio() {
        assertThatCode(() -> PoliticaDeAcceso.exigirEscribir(con(RolDeNegocio.DUENO, NEGOCIO), NEGOCIO)).doesNotThrowAnyException();
        assertThatCode(() -> PoliticaDeAcceso.exigirEscribir(con(RolDeNegocio.ENCARGADO, NEGOCIO), NEGOCIO)).doesNotThrowAnyException();
    }

    @Test
    void el_empleado_no_escribe_pero_si_lee() {
        Actor empleado = con(RolDeNegocio.EMPLEADO, NEGOCIO);
        assertThatThrownBy(() -> PoliticaDeAcceso.exigirEscribir(empleado, NEGOCIO)).isInstanceOf(SinPermiso.class);
        assertThat(PoliticaDeAcceso.exigirLeer(empleado, NEGOCIO).rol()).isEqualTo(RolDeNegocio.EMPLEADO);
    }

    @Test
    void un_rol_en_otro_negocio_no_sirve_ni_para_leer_ni_para_escribir() {
        for (RolDeNegocio rol : RolDeNegocio.values()) {
            Actor actor = con(rol, OTRO);
            assertThatThrownBy(() -> PoliticaDeAcceso.exigirEscribir(actor, NEGOCIO)).isInstanceOf(SinPermiso.class);
            assertThatThrownBy(() -> PoliticaDeAcceso.exigirLeer(actor, NEGOCIO)).isInstanceOf(SinPermiso.class);
        }
    }

    @Test
    void sin_roles_no_hay_acceso_y_el_mensaje_es_siempre_el_mismo() {
        Actor sinRoles = new Actor(UUID.randomUUID(), List.of());
        String m1 = catchMensaje(() -> PoliticaDeAcceso.exigirLeer(sinRoles, NEGOCIO));
        String m2 = catchMensaje(() -> PoliticaDeAcceso.exigirLeer(sinRoles, OTRO));
        assertThat(m1).isEqualTo(m2).isEqualTo(SinPermiso.MENSAJE).doesNotContain(NEGOCIO.toString());
    }

    @Test
    void con_varios_roles_vale_el_del_negocio_pedido() {
        Actor actor = new Actor(UUID.randomUUID(), List.of(
                new AsignacionDeRol(RolDeNegocio.EMPLEADO, NEGOCIO), new AsignacionDeRol(RolDeNegocio.DUENO, OTRO)));
        assertThatThrownBy(() -> PoliticaDeAcceso.exigirEscribir(actor, NEGOCIO)).isInstanceOf(SinPermiso.class);
        assertThatCode(() -> PoliticaDeAcceso.exigirEscribir(actor, OTRO)).doesNotThrowAnyException();
    }

    @Test
    void los_roles_se_copian_y_no_se_pueden_agregar_despues() {
        java.util.ArrayList<AsignacionDeRol> lista = new java.util.ArrayList<>();
        Actor actor = new Actor(UUID.randomUUID(), lista);
        lista.add(new AsignacionDeRol(RolDeNegocio.DUENO, NEGOCIO));
        assertThat(actor.roles()).isEmpty();
        assertThatThrownBy(() -> actor.roles().add(new AsignacionDeRol(RolDeNegocio.DUENO, NEGOCIO)))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void los_codigos_de_rol_se_comparan_exactos() {
        assertThat(RolDeNegocio.deCodigo("dueno")).contains(RolDeNegocio.DUENO);
        assertThat(RolDeNegocio.deCodigo("DUENO")).isEmpty();
        assertThat(RolDeNegocio.deCodigo("admin")).isEmpty();
        assertThat(RolDeNegocio.deCodigo(null)).isEmpty();
    }

    private static String catchMensaje(Runnable accion) {
        try {
            accion.run();
            return "no lanzo";
        } catch (SinPermiso e) {
            return e.getMessage();
        }
    }
}
