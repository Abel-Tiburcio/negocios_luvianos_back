package mx.rutaluvianos.identidad.domain.modelo;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import mx.rutaluvianos.identidad.domain.evento.CorreoVerificado;
import mx.rutaluvianos.identidad.domain.evento.TelefonoConfirmado;
import mx.rutaluvianos.identidad.domain.evento.UsuarioRegistrado;
import mx.rutaluvianos.identidad.domain.evento.UsuarioSuspendido;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.Dinero;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class UsuarioEventosTest {

    private static final Instant AHORA = UsuarioDePrueba.REGISTRO;

    @Test
    @DisplayName("tomarEventos devuelve los pendientes y deja la lista vacia")
    void tomarEventosVaciaLaLista() {
        Usuario usuario = UsuarioDePrueba.registrado();
        usuario.verificarCorreo(AHORA);

        List<Object> eventos = usuario.tomarEventos();

        assertAll(
                () -> assertEquals(2, eventos.size()),
                () -> assertTrue(usuario.eventosPendientes().isEmpty()),
                () -> assertTrue(usuario.tomarEventos().isEmpty()));
    }

    @Test
    @DisplayName("La lista de eventos entregada no se puede modificar por fuera")
    void eventosSonInmutables() {
        Usuario usuario = UsuarioDePrueba.registrado();
        List<Object> eventos = usuario.tomarEventos();

        assertThrows(UnsupportedOperationException.class, () -> eventos.add("intruso"));
    }

    @Test
    @DisplayName("Los eventos se acumulan en orden de las acciones del agregado")
    void eventosSeAcumulan() {
        Usuario usuario = UsuarioDePrueba.registrado();
        usuario.verificarCorreo(AHORA);
        usuario.confirmarTelefono(AHORA);
        usuario.activar(AHORA);
        usuario.suspender("Revisión", AHORA);

        List<Object> eventos = usuario.tomarEventos();

        assertAll(
                () -> assertEquals(4, eventos.size()),
                () -> assertEquals("UsuarioRegistrado", eventos.getFirst().getClass().getSimpleName()),
                () -> assertEquals("CorreoVerificado", eventos.get(1).getClass().getSimpleName()),
                () -> assertEquals("TelefonoConfirmado", eventos.get(2).getClass().getSimpleName()),
                () -> assertEquals("UsuarioSuspendido", eventos.get(3).getClass().getSimpleName()));
    }

    @Test
    @DisplayName("El agregado no expone setters ni campos publicos: el estado solo cambia por negocio")
    void sinSettersNiCamposPublicos() {
        assertAll(
                () -> assertTrue(Modifier.isFinal(Usuario.class.getModifiers())),
                () -> assertTrue(java.util.Arrays.stream(Usuario.class.getMethods())
                        .noneMatch(m -> m.getName().startsWith("set")), "no debe haber setters"),
                () -> assertTrue(java.util.Arrays.stream(Usuario.class.getFields())
                        .noneMatch(f -> Modifier.isPublic(f.getModifiers())), "no debe haber campos publicos"));
    }

    @Test
    @DisplayName("H-02: ninguna operacion de estado tiene una sobrecarga sin fecha")
    void ningunaOperacionDeEstadoOmiteLaFecha() {
        assertAll(
                () -> assertThrows(NoSuchMethodException.class, () -> Usuario.class.getMethod("activar")),
                () -> assertThrows(NoSuchMethodException.class, () -> Usuario.class.getMethod("reactivar")),
                () -> assertThrows(NoSuchMethodException.class,
                        () -> Usuario.class.getMethod("bloquear", String.class)),
                () -> assertThrows(NoSuchMethodException.class,
                        () -> Usuario.class.getMethod("cambiarContrasena", String.class)),
                () -> assertThrows(NoSuchMethodException.class,
                        () -> Usuario.class.getMethod("registrarPedidoEntregado", Dinero.class)),
                () -> assertThrows(NoSuchMethodException.class,
                        () -> Usuario.class.getMethod("actualizarCalificacion", BigDecimal.class)),
                () -> assertThrows(NoSuchMethodException.class,
                        () -> Usuario.class.getMethod("solicitarCambioCorreo", Correo.class)));
    }

    @Test
    @DisplayName("Solicitar cambio de correo recibe la fecha y la guarda (docs/50 seccion 3.2)")
    void solicitarCambioCorreoEscribeLaFechaDeSolicitud() {
        Usuario usuario = UsuarioDePrueba.activo();
        Instant solicitud = AHORA.plusSeconds(60);

        usuario.solicitarCambioCorreo(new Correo("nueva@correo.com"), solicitud);

        assertEquals(solicitud, usuario.correoPendienteVerificacionEn().orElseThrow());
    }

    @Test
    @DisplayName("H-13: toString identifica al usuario sin imprimir datos personales")
    void toStringNoMuestraDatosPersonales() {
        Usuario usuario = UsuarioDePrueba.activo();
        String texto = usuario.toString();

        assertAll(
                () -> assertEquals("Usuario[" + usuario.id() + ", Activo]", texto),
                () -> assertFalse(texto.contains(usuario.correo().valor())),
                () -> assertFalse(texto.contains(usuario.telefono().valor())),
                () -> assertFalse(texto.contains(usuario.nombre().nombreCompleto())));
    }
}
