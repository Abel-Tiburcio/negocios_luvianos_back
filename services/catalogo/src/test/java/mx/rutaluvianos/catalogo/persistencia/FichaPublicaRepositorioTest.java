package mx.rutaluvianos.catalogo.persistencia;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import mx.rutaluvianos.catalogo.application.port.salida.RepositorioNegocios;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDeAdministracion;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDelDueno;
import mx.rutaluvianos.catalogo.soporte.EscenarioDeApi;
import mx.rutaluvianos.catalogo.soporte.PostgresDePrueba;
import mx.rutaluvianos.catalogo.soporte.ServidorDeJwks;
import mx.rutaluvianos.catalogo.soporte.TokensDePrueba;

/**
 * La consulta de la ficha pública filtra {@code ACTIVO} POR SI MISMA, no solo gracias a la política RLS: dentro de una
 * transacción que ve más filas (la del admin o la de la persona dueña) un BORRADOR o un SUSPENDIDO sigue sin salir.
 */
@SpringBootTest
class FichaPublicaRepositorioTest {

    private static final String BASE = PostgresDePrueba.baseMigrada();
    private static final ServidorDeJwks IDENTIDAD = new ServidorDeJwks();

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        PostgresDePrueba.propiedades(registro, BASE);
        IDENTIDAD.publicar(TokensDePrueba.nuevoPar());
        registro.add("rutaluvianos.jwt.jwks-url", IDENTIDAD::url);
    }

    @AfterAll
    static void apagar() {
        IDENTIDAD.close();
    }

    @Autowired
    RepositorioNegocios negocios;

    @Autowired
    TransaccionDeAdministracion administracion;

    @Autowired
    TransaccionDelDueno dueno;

    @Test
    void la_ficha_de_un_borrador_o_un_suspendido_no_sale_ni_en_una_transaccion_que_los_ve() {
        UUID duena = UUID.randomUUID();
        UUID borrador = UUID.randomUUID();
        UUID enRevision = UUID.randomUUID();
        UUID suspendido = UUID.randomUUID();
        UUID activo = UUID.randomUUID();
        EscenarioDeApi.ejecutar(BASE, "SET session_replication_role = replica",
                "INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, estado, creado_en) VALUES ('%s', '%s', 'b', 'BORRADOR', now())"
                        .formatted(borrador, duena),
                "INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, estado, creado_en) VALUES ('%s', '%s', 'r', 'EN_REVISION', now())"
                        .formatted(enRevision, duena),
                "INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, estado, motivo_suspension, creado_en) VALUES ('%s', '%s', 's', 'SUSPENDIDO', 'm', now())"
                        .formatted(suspendido, duena),
                "INSERT INTO catalogo.negocio (id, usuario_dueno_id, nombre_comercial, estado, creado_en) VALUES ('%s', '%s', 'a', 'ACTIVO', now())"
                        .formatted(activo, duena));
        for (UUID id : new UUID[] {borrador, enRevision, suspendido}) {
            assertThat(administracion.ejecutarComoAdmin(() -> negocios.buscarFichaPublica(id))).as("admin %s", id).isEmpty();
            assertThat(dueno.ejecutarComoDueno(duena, () -> negocios.buscarFichaPublica(id))).as("duena %s", id).isEmpty();
        }
        assertThat(administracion.ejecutarComoAdmin(() -> negocios.buscarFichaPublica(activo))).isPresent();
        assertThat(dueno.ejecutarComoDueno(duena, () -> negocios.buscarFichaPublica(activo))).isPresent();
    }
}
