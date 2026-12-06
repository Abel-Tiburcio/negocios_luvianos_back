package mx.rutaluvianos.identidad.application;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.application.dto.CanalEnvio;
import mx.rutaluvianos.identidad.application.dto.CodigoEnviado;
import mx.rutaluvianos.identidad.application.dto.SolicitudCodigo;
import mx.rutaluvianos.identidad.application.dto.UsuarioCreado;
import mx.rutaluvianos.identidad.domain.CodigoAcceso;
import mx.rutaluvianos.identidad.domain.Correo;
import mx.rutaluvianos.identidad.domain.Telefono;
import mx.rutaluvianos.identidad.domain.TipoCodigo;
import mx.rutaluvianos.identidad.domain.Usuario;
import mx.rutaluvianos.identidad.domain.error.CodigoInvalido;
import mx.rutaluvianos.identidad.domain.error.CuentaBloqueada;
import mx.rutaluvianos.identidad.domain.error.DemasiadosEnvios;

class SolicitarCodigoTest {

    private final ContextoDePrueba contexto = new ContextoDePrueba();
    private final Correo correo = new Correo(ContextoDePrueba.CORREO);

    @Test
    @DisplayName("Una cuenta que no existe responde igual que un envío real y no manda nada")
    void cuentaInexistenteRespondeIgualSinEnviar() {
        contexto.registrar();
        CodigoEnviado real = contexto.solicitarCodigo().ejecutar(
                new SolicitudCodigo(ContextoDePrueba.CORREO, TipoCodigo.RECUPERAR));
        int codigosAntes = contexto.codigos.cuantos();
        int enviosAntes = contexto.enviador.porCorreo().size() + contexto.enviador.porSms().size();

        CodigoEnviado neutra = contexto.solicitarCodigo().ejecutar(
                new SolicitudCodigo("nadie@correo.com", TipoCodigo.RECUPERAR));

        assertAll(
                () -> assertEquals(real, neutra),
                () -> assertTrue(neutra.enviado()),
                () -> assertEquals(CanalEnvio.CORREO, neutra.canal()),
                () -> assertEquals(2, neutra.codigosRestantesEnLaHora()),
                () -> assertEquals(codigosAntes, contexto.codigos.cuantos()),
                () -> assertEquals(enviosAntes,
                        contexto.enviador.porCorreo().size() + contexto.enviador.porSms().size()));
    }

    @Test
    @DisplayName("Un dato que no es correo ni teléfono también responde neutro")
    void identificadorIlegibleRespondeNeutro() {
        int codigosAntes = contexto.codigos.cuantos();

        CodigoEnviado neutra = contexto.solicitarCodigo().ejecutar(
                new SolicitudCodigo("no-es-un-dato", TipoCodigo.VERIFICAR_CORREO));

        assertAll(
                () -> assertTrue(neutra.enviado()),
                () -> assertEquals(CanalEnvio.CORREO, neutra.canal()),
                () -> assertEquals(codigosAntes, contexto.codigos.cuantos()),
                () -> assertTrue(contexto.enviador.porCorreo().isEmpty()));
    }

    @Test
    @DisplayName("Una cuenta bloqueada no recibe códigos: CuentaBloqueada y nada enviado")
    void cuentaBloqueadaSeRechaza() {
        UsuarioCreado creado = contexto.registrar();
        Usuario bloqueada = contexto.usuario(creado.id());
        bloqueada.bloquear("fraude", contexto.reloj.ahora());
        contexto.usuarios.guardar(bloqueada);
        int codigosAntes = contexto.codigos.cuantos();
        int enviosAntes = contexto.enviador.porCorreo().size() + contexto.enviador.porSms().size();

        CuentaBloqueada error = assertThrows(CuentaBloqueada.class,
                () -> contexto.solicitarCodigo().ejecutar(
                        new SolicitudCodigo(ContextoDePrueba.CORREO, TipoCodigo.VERIFICAR_CORREO)));

        assertAll(
                () -> assertEquals("Tu cuenta está bloqueada. Escríbenos", error.getMessage()),
                () -> assertEquals(codigosAntes, contexto.codigos.cuantos()),
                () -> assertEquals(enviosAntes,
                        contexto.enviador.porCorreo().size() + contexto.enviador.porSms().size()));
    }

    @Test
    @DisplayName("Una cuenta dada de baja recibe la respuesta neutra y no se le manda nada")
    void cuentaDeBajaRespondeNeutroSinEnviar() {
        UsuarioCreado creado = contexto.registrar();
        Usuario baja = contexto.usuario(creado.id());
        baja.darDeBaja("ya no la quiero", contexto.reloj.ahora());
        contexto.usuarios.guardar(baja);
        int enviosAntes = contexto.enviador.porCorreo().size() + contexto.enviador.porSms().size();

        CodigoEnviado neutra = contexto.solicitarCodigo().ejecutar(
                new SolicitudCodigo(ContextoDePrueba.CORREO, TipoCodigo.VERIFICAR_CORREO));

        assertAll(
                () -> assertTrue(neutra.enviado()),
                () -> assertEquals(2, neutra.codigosRestantesEnLaHora()),
                () -> assertEquals(enviosAntes,
                        contexto.enviador.porCorreo().size() + contexto.enviador.porSms().size()));
    }

    @Test
    @DisplayName("El cuarto código de la misma hora se rechaza y no se manda")
    void cuartoEnvioEnLaMismaHoraSeRechaza() {
        contexto.registrar();
        SolicitudCodigo solicitud =
                new SolicitudCodigo(ContextoDePrueba.CORREO, TipoCodigo.VERIFICAR_CORREO);

        // El registro ya mando uno a esta misma hora: quedan dos del limite de tres.
        assertEquals(1, contexto.solicitarCodigo().ejecutar(solicitud).codigosRestantesEnLaHora());
        assertEquals(0, contexto.solicitarCodigo().ejecutar(solicitud).codigosRestantesEnLaHora());
        int enviosAntes = contexto.enviador.porCorreo().size();

        DemasiadosEnvios error = assertThrows(DemasiadosEnvios.class,
                () -> contexto.solicitarCodigo().ejecutar(solicitud));

        assertAll(
                () -> assertEquals(DemasiadosEnvios.MENSAJE, error.getMessage()),
                () -> assertEquals(Duration.ofHours(1), error.espera()),
                () -> assertEquals(enviosAntes, contexto.enviador.porCorreo().size()));
    }

    @Test
    @DisplayName("El envío número once en 24 h se rechaza aunque la hora esté libre")
    void onceavoEnvioEnElDiaSeRechaza() {
        contexto.registrar();
        SolicitudCodigo solicitud =
                new SolicitudCodigo(ContextoDePrueba.CORREO, TipoCodigo.VERIFICAR_CORREO);
        for (int pedido = 2; pedido <= 10; pedido++) {
            contexto.reloj.avanzar(Duration.ofMinutes(61));
            contexto.solicitarCodigo().ejecutar(solicitud);
        }
        int enviosAntes = contexto.enviador.porCorreo().size();

        DemasiadosEnvios error = assertThrows(DemasiadosEnvios.class,
                () -> contexto.solicitarCodigo().ejecutar(solicitud));

        assertAll(
                () -> assertEquals(DemasiadosEnvios.MENSAJE, error.getMessage()),
                () -> assertEquals(Duration.ofHours(24), error.espera()),
                () -> assertEquals(enviosAntes, contexto.enviador.porCorreo().size()));
    }

    @Test
    @DisplayName("Al pedir uno nuevo, el anterior deja de servir")
    void alPedirUnoNuevoElAnteriorDejaDeServir() {
        UsuarioCreado creado = contexto.registrar();
        contexto.reloj.avanzar(Duration.ofMinutes(1));
        contexto.sembrarCodigo(creado.id(), TipoCodigo.VERIFICAR_CORREO, "654321");
        contexto.reloj.avanzar(Duration.ofMinutes(1));

        contexto.solicitarCodigo().ejecutar(
                new SolicitudCodigo(ContextoDePrueba.CORREO, TipoCodigo.VERIFICAR_CORREO));
        contexto.verificarCorreo().ejecutar(correo, GeneradorCodigoFijo.CODIGO);

        assertAll(
                () -> assertTrue(contexto.usuario(creado.id()).estaCorreoVerificado()),
                () -> assertThrows(CodigoInvalido.class,
                        () -> contexto.verificarCorreo().ejecutar(correo, "654321")));
    }

    @Test
    @DisplayName("El código del teléfono sale por SMS y el del correo por correo")
    void elCanalLoDecideElTipo() {
        UsuarioCreado creado = contexto.registrar();

        CodigoEnviado porSms = contexto.solicitarCodigo().ejecutar(
                new SolicitudCodigo(ContextoDePrueba.TELEFONO, TipoCodigo.VERIFICAR_TELEFONO));
        CodigoEnviado porCorreo = contexto.solicitarCodigo().ejecutar(
                new SolicitudCodigo(ContextoDePrueba.CORREO, TipoCodigo.VERIFICAR_CORREO));

        assertAll(
                () -> assertEquals(CanalEnvio.SMS, porSms.canal()),
                () -> assertEquals(1, contexto.enviador.porSms().size()),
                () -> assertEquals(new Telefono(ContextoDePrueba.TELEFONO).valor(),
                        contexto.enviador.porSms().get(0).destino()),
                () -> assertEquals(GeneradorCodigoFijo.CODIGO,
                        contexto.enviador.porSms().get(0).codigo()),
                () -> assertEquals(CanalEnvio.CORREO, porCorreo.canal()),
                () -> assertEquals(2, contexto.enviador.porCorreo().size()),
                () -> assertEquals(ContextoDePrueba.CORREO,
                        contexto.enviador.porCorreo().get(1).destino()),
                () -> assertEquals(TipoCodigo.VERIFICAR_TELEFONO, contexto.codigos
                        .buscarVigente(creado.id(), TipoCodigo.VERIFICAR_TELEFONO)
                        .orElseThrow()
                        .tipo()));
    }

    @Test
    @DisplayName("Lo guardado es el hash del código, nunca el código en claro")
    void guardaElHashYNoElCodigo() {
        UsuarioCreado creado = contexto.registrar();

        contexto.solicitarCodigo().ejecutar(
                new SolicitudCodigo(ContextoDePrueba.CORREO, TipoCodigo.RECUPERAR));

        CodigoAcceso guardado = contexto.codigos
                .buscarVigente(creado.id(), TipoCodigo.RECUPERAR)
                .orElseThrow();
        assertAll(
                () -> assertEquals("hash:" + GeneradorCodigoFijo.CODIGO, guardado.hash()),
                () -> assertNotEquals(GeneradorCodigoFijo.CODIGO, guardado.hash()),
                () -> assertEquals(GeneradorCodigoFijo.CODIGO,
                        contexto.enviador.porCorreo().get(1).codigo()));
    }

    @Test
    @DisplayName("El código del dueño no se pide por aquí (docs/54 §6.9.2)")
    void noSePuedePedirElCodigoDelDueno() {
        contexto.registrar();

        assertAll(
                () -> assertThrows(CodigoInvalido.class, () -> contexto.solicitarCodigo()
                        .ejecutar(new SolicitudCodigo(ContextoDePrueba.CORREO,
                                TipoCodigo.AUTORIZAR_ACCESO))),
                () -> assertThrows(CodigoInvalido.class, () -> contexto.solicitarCodigo()
                        .ejecutar(new SolicitudCodigo(ContextoDePrueba.CORREO, null))),
                () -> assertEquals(1, contexto.enviador.porCorreo().size()));
    }
}
