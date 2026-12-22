package mx.rutaluvianos.identidad.application.caso;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import mx.rutaluvianos.identidad.application.dobles.GeneradorCodigoFijo;
import java.lang.reflect.RecordComponent;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.application.caso.SolicitarCodigo;
import mx.rutaluvianos.identidad.application.dto.CanalEnvio;
import mx.rutaluvianos.identidad.application.dto.CodigoEnviado;
import mx.rutaluvianos.identidad.application.dto.SolicitudCodigo;
import mx.rutaluvianos.identidad.application.dto.UsuarioCreado;
import mx.rutaluvianos.identidad.application.port.salida.EnviadorCodigo;
import mx.rutaluvianos.identidad.application.port.salida.Transaccion;
import mx.rutaluvianos.identidad.domain.modelo.CodigoAcceso;
import mx.rutaluvianos.identidad.domain.valor.CodigoId;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.estado.TipoCodigo;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.error.CodigoInvalido;

class SolicitarCodigoTest {

    /** Los campos que la respuesta puede tener (docs/54 seccion 6.9.8): ninguno depende de la cuenta. */
    private static final List<String> CAMPOS_DE_LA_RESPUESTA = List.of("enviado", "canal");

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
                () -> assertEquals(codigosAntes, contexto.codigos.cuantos()),
                () -> assertEquals(enviosAntes,
                        contexto.enviador.porCorreo().size() + contexto.enviador.porSms().size()));
    }

    @Test
    @DisplayName("H-01: una cuenta con 2 envíos previos responde idéntico a un correo inexistente")
    void cuentaConEnviosPreviosRespondeIgualQueUnInexistente() {
        contexto.registrar();
        SolicitudCodigo solicitud =
                new SolicitudCodigo(ContextoDePrueba.CORREO, TipoCodigo.RECUPERAR);

        // Dos envios previos de este tipo. Con el contador viejo, la siguiente respuesta de esta
        // cuenta habria dicho "quedan 0" y la de un correo inexistente "quedan 2": con dos
        // peticiones cualquiera sabria quien esta registrado.
        assertAll(
                () -> assertTrue(contexto.solicitarCodigo().ejecutar(solicitud).enviado()),
                () -> assertTrue(contexto.solicitarCodigo().ejecutar(solicitud).enviado()));
        CodigoEnviado real = contexto.solicitarCodigo().ejecutar(solicitud);
        CodigoEnviado inexistente = contexto.solicitarCodigo().ejecutar(
                new SolicitudCodigo("nadie@correo.com", TipoCodigo.RECUPERAR));

        assertAll(
                () -> assertEquals(real, inexistente),
                () -> assertTrue(inexistente.enviado()),
                () -> assertEquals(CanalEnvio.CORREO, inexistente.canal()),
                () -> assertEquals(CAMPOS_DE_LA_RESPUESTA, camposDeLaRespuesta()));
    }

    @Test
    @DisplayName("H-01: una cuenta sin envíos previos responde idéntico a un correo inexistente")
    void cuentaSinEnviosPreviosRespondeIgualQueUnInexistente() {
        contexto.registrar();

        CodigoEnviado real = contexto.solicitarCodigo().ejecutar(
                new SolicitudCodigo(ContextoDePrueba.CORREO, TipoCodigo.RECUPERAR));
        CodigoEnviado inexistente = contexto.solicitarCodigo().ejecutar(
                new SolicitudCodigo("nadie@correo.com", TipoCodigo.RECUPERAR));

        assertAll(
                () -> assertEquals(real, inexistente),
                () -> assertTrue(inexistente.enviado()),
                () -> assertEquals(CanalEnvio.CORREO, inexistente.canal()),
                () -> assertEquals(CAMPOS_DE_LA_RESPUESTA, camposDeLaRespuesta()));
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
    @DisplayName("Una cuenta bloqueada recibe la respuesta neutra y no se le manda nada")
    void cuentaBloqueadaRespondeNeutroSinEnviar() {
        UsuarioCreado creado = contexto.registrar();
        Usuario bloqueada = contexto.usuario(creado.id());
        bloqueada.bloquear("fraude", contexto.reloj.ahora());
        contexto.usuarios.guardar(bloqueada);
        int codigosAntes = contexto.codigos.cuantos();
        int enviosAntes = contexto.enviador.porCorreo().size() + contexto.enviador.porSms().size();

        CodigoEnviado neutra = contexto.solicitarCodigo().ejecutar(
                new SolicitudCodigo(ContextoDePrueba.CORREO, TipoCodigo.VERIFICAR_CORREO));
        CodigoEnviado inexistente = contexto.solicitarCodigo().ejecutar(
                new SolicitudCodigo("nadie@correo.com", TipoCodigo.VERIFICAR_CORREO));

        assertAll(
                () -> assertEquals(inexistente, neutra),
                () -> assertTrue(neutra.enviado()),
                () -> assertEquals(CanalEnvio.CORREO, neutra.canal()),
                () -> assertEquals(codigosAntes, contexto.codigos.cuantos()),
                () -> assertEquals(enviosAntes,
                        contexto.enviador.porCorreo().size() + contexto.enviador.porSms().size()));
    }

    @Test
    @DisplayName("H-02: una cuenta bloqueada con 2 envíos previos responde idéntico a un inexistente")
    void cuentaBloqueadaConEnviosPreviosRespondeIgualQueUnInexistente() {
        UsuarioCreado creado = contexto.registrar();
        SolicitudCodigo solicitud =
                new SolicitudCodigo(ContextoDePrueba.CORREO, TipoCodigo.RECUPERAR);
        // Dos envios reales antes del bloqueo: si el error o el contador se filtraran, la cuenta
        // bloqueada responderia distinto que un correo que nunca existio (docs/54 §6.9.9).
        assertAll(
                () -> assertTrue(contexto.solicitarCodigo().ejecutar(solicitud).enviado()),
                () -> assertTrue(contexto.solicitarCodigo().ejecutar(solicitud).enviado()));
        Usuario bloqueada = contexto.usuario(creado.id());
        bloqueada.bloquear("fraude", contexto.reloj.ahora());
        contexto.usuarios.guardar(bloqueada);
        int codigosAntes = contexto.codigos.cuantos();
        int enviosAntes = contexto.enviador.porCorreo().size() + contexto.enviador.porSms().size();

        CodigoEnviado bloqueadaNeutra = contexto.solicitarCodigo().ejecutar(solicitud);
        CodigoEnviado inexistente = contexto.solicitarCodigo().ejecutar(
                new SolicitudCodigo("nadie@correo.com", TipoCodigo.RECUPERAR));

        assertAll(
                () -> assertEquals(inexistente, bloqueadaNeutra),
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
        int codigosAntes = contexto.codigos.cuantos();
        int enviosAntes = contexto.enviador.porCorreo().size() + contexto.enviador.porSms().size();

        CodigoEnviado neutra = contexto.solicitarCodigo().ejecutar(
                new SolicitudCodigo(ContextoDePrueba.CORREO, TipoCodigo.VERIFICAR_CORREO));

        assertAll(
                () -> assertTrue(neutra.enviado()),
                () -> assertEquals(CanalEnvio.CORREO, neutra.canal()),
                () -> assertEquals(codigosAntes, contexto.codigos.cuantos()),
                () -> assertEquals(enviosAntes,
                        contexto.enviador.porCorreo().size() + contexto.enviador.porSms().size()));
    }

    @Test
    @DisplayName("El cuarto código de la misma hora responde neutro y no se manda")
    void cuartoEnvioEnLaMismaHoraRespondeNeutroSinEnviar() {
        contexto.registrar();
        SolicitudCodigo solicitud =
                new SolicitudCodigo(ContextoDePrueba.CORREO, TipoCodigo.VERIFICAR_CORREO);

        // El registro ya mando uno a esta misma hora: quedan dos del limite de tres.
        assertAll(
                () -> assertTrue(contexto.solicitarCodigo().ejecutar(solicitud).enviado()),
                () -> assertTrue(contexto.solicitarCodigo().ejecutar(solicitud).enviado()));
        int enviosAntes = contexto.enviador.porCorreo().size();
        int codigosAntes = contexto.codigos.cuantos();

        CodigoEnviado neutra = contexto.solicitarCodigo().ejecutar(solicitud);
        CodigoEnviado inexistente = contexto.solicitarCodigo().ejecutar(
                new SolicitudCodigo("nadie@correo.com", TipoCodigo.VERIFICAR_CORREO));

        assertAll(
                () -> assertEquals(inexistente, neutra),
                () -> assertTrue(neutra.enviado()),
                () -> assertEquals(enviosAntes, contexto.enviador.porCorreo().size()),
                () -> assertEquals(codigosAntes, contexto.codigos.cuantos()));
    }

    @Test
    @DisplayName("El envío número once en 24 h responde neutro aunque la hora esté libre")
    void onceavoEnvioEnElDiaRespondeNeutroSinEnviar() {
        contexto.registrar();
        SolicitudCodigo solicitud =
                new SolicitudCodigo(ContextoDePrueba.CORREO, TipoCodigo.VERIFICAR_CORREO);
        for (int pedido = 2; pedido <= 10; pedido++) {
            contexto.reloj.avanzar(Duration.ofMinutes(61));
            contexto.solicitarCodigo().ejecutar(solicitud);
        }
        int enviosAntes = contexto.enviador.porCorreo().size();
        int codigosAntes = contexto.codigos.cuantos();

        CodigoEnviado neutra = contexto.solicitarCodigo().ejecutar(solicitud);
        CodigoEnviado inexistente = contexto.solicitarCodigo().ejecutar(
                new SolicitudCodigo("nadie@correo.com", TipoCodigo.VERIFICAR_CORREO));

        assertAll(
                () -> assertEquals(inexistente, neutra),
                () -> assertTrue(neutra.enviado()),
                () -> assertEquals(enviosAntes, contexto.enviador.porCorreo().size()),
                () -> assertEquals(codigosAntes, contexto.codigos.cuantos()));
    }

    @Test
    @DisplayName("141: una cuenta suspendida sí recibe su código (la respuesta sigue siendo neutra)")
    void cuentaSuspendidaRecibeElCodigo() {
        UsuarioCreado creado = contexto.registrar();
        contexto.activar(creado.id());
        Usuario suspendida = contexto.usuario(creado.id());
        suspendida.suspender("Revisión de documentos", contexto.reloj.ahora());
        contexto.usuarios.guardar(suspendida);
        int enviosAntes = contexto.enviador.porCorreo().size();

        CodigoEnviado respuesta = contexto.solicitarCodigo().ejecutar(
                new SolicitudCodigo(ContextoDePrueba.CORREO, TipoCodigo.VERIFICAR_CORREO));

        assertAll(
                () -> assertTrue(respuesta.enviado()),
                () -> assertEquals(CanalEnvio.CORREO, respuesta.canal()),
                () -> assertEquals(enviosAntes + 1, contexto.enviador.porCorreo().size()));
    }

    @Test
    @DisplayName("§14: la solicitud de código enmascara el correo o el teléfono")
    void toStringEnmascaraElIdentificador() {
        SolicitudCodigo porCorreo =
                new SolicitudCodigo(ContextoDePrueba.CORREO, TipoCodigo.RECUPERAR);
        SolicitudCodigo porTelefono =
                new SolicitudCodigo(ContextoDePrueba.TELEFONO, TipoCodigo.VERIFICAR_TELEFONO);

        assertAll(
                () -> assertTrue(porCorreo.toString().contains("ma***@correo.com")),
                () -> assertFalse(porCorreo.toString().contains(ContextoDePrueba.CORREO)),
                () -> assertTrue(porTelefono.toString().contains("78***67")),
                () -> assertFalse(porTelefono.toString().contains(ContextoDePrueba.TELEFONO)));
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
                        contexto.enviador.porSms().getFirst().destino()),
                () -> assertEquals(GeneradorCodigoFijo.CODIGO,
                        contexto.enviador.porSms().getFirst().codigo()),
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

    @Test
    @DisplayName("H-03 / S18: el código del segundo paso no se pide por el endpoint público: ni se envía ni se invalida el vigente")
    void elCodigoDelSegundoPasoNoSePidePorAqui() {
        UsuarioCreado creado = contexto.registrar();
        CodigoAcceso vigente = CodigoAcceso.generar(CodigoId.generar(), creado.id(),
                TipoCodigo.SEGUNDO_PASO, "hash-del-segundo-paso", contexto.reloj.ahora(), Duration.ofMinutes(10));
        contexto.codigos.guardar(vigente);
        int enviosAntes = contexto.enviador.porCorreo().size();

        assertThrows(CodigoInvalido.class, () -> contexto.solicitarCodigo()
                .ejecutar(new SolicitudCodigo(ContextoDePrueba.CORREO, TipoCodigo.SEGUNDO_PASO)));

        assertAll(
                () -> assertEquals(enviosAntes, contexto.enviador.porCorreo().size(), "no se manda nada"),
                () -> assertTrue(contexto.codigos.buscarVigente(creado.id(), TipoCodigo.SEGUNDO_PASO).isPresent(),
                        "el código vigente sigue vigente"));
    }

    @Test
    @DisplayName("167: el código se guarda dentro de una sola transacción y el envío queda fuera")
    void elCodigoSeGuardaEnUnaSolaTransaccionYElEnvioQuedaFuera() {
        contexto.registrar();
        List<String> orden = new ArrayList<>();
        Transaccion transaccionQueAnota = new Transaccion() {
            @Override
            public <T> T ejecutar(java.util.function.Supplier<T> trabajo) {
                orden.add("abre");
                try {
                    return trabajo.get();
                } finally {
                    orden.add("cierra");
                }
            }
        };
        EnviadorCodigo enviadorQueAnota = new EnviadorCodigo() {
            @Override
            public void enviarPorCorreo(Correo destino, String codigo) {
                orden.add("envia");
            }

            @Override
            public void enviarPorSms(Telefono destino, String codigo) {
                orden.add("envia-sms");
            }
        };

        new SolicitarCodigo(contexto.usuarios, contexto.codigos, contexto.servicioHash,
                enviadorQueAnota, contexto.reloj, contexto.generadorCodigo,
                transaccionQueAnota)
                .ejecutar(new SolicitudCodigo(ContextoDePrueba.CORREO, TipoCodigo.RECUPERAR));

        // Invalidar los anteriores y guardar el nuevo ocurren entre "abre" y "cierra"; el mensaje
        // sale después: un envío no se puede revertir (docs/56 §11).
        assertEquals(List.of("abre", "cierra", "envia"), orden);
    }

    /**
     * Nombre de los campos del DTO. Es la red que impide volver a meter un dato de la cuenta en la
     * respuesta: si alguien agrega uno, esta prueba y las dos de H-01 dejan de pasar.
     */
    private static List<String> camposDeLaRespuesta() {
        return Arrays.stream(CodigoEnviado.class.getRecordComponents())
                .map(RecordComponent::getName)
                .toList();
    }
}
