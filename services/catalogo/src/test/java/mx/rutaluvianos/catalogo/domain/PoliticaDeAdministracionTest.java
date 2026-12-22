package mx.rutaluvianos.catalogo.domain;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.domain.error.SegundoPasoRequerido;
import mx.rutaluvianos.catalogo.domain.error.SinPermisoDeAdministracion;
import mx.rutaluvianos.catalogo.domain.estado.RolDeNegocio;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeAdministracion;
import mx.rutaluvianos.catalogo.domain.valor.Actor;
import mx.rutaluvianos.catalogo.domain.valor.AsignacionDeRol;

/** docs/86 K5 (quien no es admin, nunca) y K6 (admin sin segundo paso, nunca). */
class PoliticaDeAdministracionTest {

    private static final UUID USUARIO = UUID.randomUUID();

    @Test
    void k5_quien_no_es_admin_no_administra_aunque_tenga_el_segundo_paso() {
        Actor dueno = new Actor(USUARIO, List.of(new AsignacionDeRol(RolDeNegocio.DUENO, UUID.randomUUID())), false, true);
        assertThatThrownBy(() -> PoliticaDeAdministracion.exigirAdmin(dueno)).isInstanceOf(SinPermisoDeAdministracion.class);
        assertThatThrownBy(() -> PoliticaDeAdministracion.exigirAdmin(new Actor(USUARIO, List.of(), false, false)))
                .isInstanceOf(SinPermisoDeAdministracion.class);
    }

    @Test
    void el_actor_que_se_arma_sin_indicadores_no_es_admin_ni_tiene_segundo_paso() {
        Actor comun = new Actor(USUARIO, List.of());
        assertThatThrownBy(() -> PoliticaDeAdministracion.exigirAdmin(comun)).isInstanceOf(SinPermisoDeAdministracion.class);
    }

    @Test
    void k6_un_admin_sin_segundo_paso_no_entra() {
        assertThatThrownBy(() -> PoliticaDeAdministracion.exigirAdmin(new Actor(USUARIO, List.of(), true, false)))
                .isInstanceOf(SegundoPasoRequerido.class);
    }

    @Test
    void un_admin_con_segundo_paso_entra() {
        assertThatCode(() -> PoliticaDeAdministracion.exigirAdmin(new Actor(USUARIO, List.of(), true, true)))
                .doesNotThrowAnyException();
    }
}
