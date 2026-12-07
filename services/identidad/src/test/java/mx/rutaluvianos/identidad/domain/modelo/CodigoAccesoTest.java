package mx.rutaluvianos.identidad.domain.modelo;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import mx.rutaluvianos.identidad.domain.estado.TipoCodigo;
import mx.rutaluvianos.identidad.domain.valor.CodigoId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;
import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.domain.error.CodigoAgotado;
import mx.rutaluvianos.identidad.domain.error.CodigoInvalido;
import mx.rutaluvianos.identidad.domain.error.CodigoVencido;
import mx.rutaluvianos.identidad.domain.error.CodigoYaUsado;

class CodigoAccesoTest {

    private static final Instant AHORA = Instant.parse("2026-12-05T10:00:00Z");
    private static final String HASH = "hash:123456";
    private static final String HASH_MALO = "hash:000000";

    @Test
    @DisplayName("Cada tipo trae su vigencia de docs/54 §6.3")
    void cadaTipoTraeVigencia() {
        assertAll(
                () -> assertEquals(AHORA.plus(Duration.ofMinutes(10)),
                        codigo(TipoCodigo.LOGIN).expiraEn()),
                () -> assertEquals(AHORA.plus(Duration.ofHours(24)),
                        codigo(TipoCodigo.VERIFICAR_CORREO).expiraEn()),
                () -> assertEquals(AHORA.plus(Duration.ofMinutes(10)),
                        codigo(TipoCodigo.VERIFICAR_TELEFONO).expiraEn()),
                () -> assertEquals(AHORA.plus(Duration.ofMinutes(30)),
                        codigo(TipoCodigo.RECUPERAR).expiraEn()),
                () -> assertEquals(AHORA.plus(Duration.ofMinutes(15)),
                        codigo(TipoCodigo.AUTORIZAR_ACCESO).expiraEn()));
    }

    @Test
    @DisplayName("Un código nace vigente, sin usar, con cero intentos y con su fecha de creación")
    void naceVigenteYSinUsar() {
        CodigoAcceso codigo = codigo();

        assertAll(
                () -> assertTrue(codigo.estaVigente(AHORA)),
                () -> assertTrue(codigo.usadoEn().isEmpty()),
                () -> assertEquals(0, codigo.intentos()),
                () -> assertEquals(5, codigo.intentosRestantes()),
                () -> assertEquals(AHORA, codigo.creadoEn()),
                () -> assertEquals(TipoCodigo.VERIFICAR_CORREO, codigo.tipo()));
    }

    @Test
    @DisplayName("No se puede crear con hash vacío o nulo")
    void rechazaHashVacio() {
        assertAll(
                () -> assertThrows(CodigoInvalido.class,
                        () -> CodigoAcceso.generar(CodigoId.generar(), UsuarioId.generar(),
                                TipoCodigo.LOGIN, "", AHORA)),
                () -> assertThrows(CodigoInvalido.class,
                        () -> CodigoAcceso.generar(CodigoId.generar(), UsuarioId.generar(),
                                TipoCodigo.LOGIN, null, AHORA)),
                () -> assertThrows(CodigoInvalido.class,
                        () -> CodigoAcceso.generar(CodigoId.generar(), UsuarioId.generar(),
                                TipoCodigo.LOGIN, "   ", AHORA)));
    }

    @Test
    @DisplayName("No se puede crear sin tipo: no habría vigencia que calcular")
    void rechazaTipoNulo() {
        assertThrows(CodigoInvalido.class,
                () -> CodigoAcceso.generar(CodigoId.generar(), UsuarioId.generar(), null, HASH, AHORA));
    }

    @Test
    @DisplayName("El hash correcto lo marca usado con la fecha del intento")
    void elHashCorrectoLoMarcaUsado() {
        CodigoAcceso codigo = codigo();

        codigo.validar(HASH, AHORA.plusSeconds(30));

        assertAll(
                () -> assertEquals(AHORA.plusSeconds(30), codigo.usadoEn().orElseThrow()),
                () -> assertFalse(codigo.estaVigente(AHORA.plusSeconds(30))),
                () -> assertEquals(0, codigo.intentos()));
    }

    @Test
    @DisplayName("validarCon recibe la comparación del puerto: mismo efecto que validar")
    void validarConUsaLaComparacionDelPuerto() {
        CodigoAcceso correcto = codigo();
        CodigoAcceso equivocado = codigo();

        correcto.validarCon(true, AHORA.plusSeconds(30));
        assertThrows(CodigoInvalido.class, () -> equivocado.validarCon(false, AHORA));

        assertAll(
                () -> assertEquals(AHORA.plusSeconds(30), correcto.usadoEn().orElseThrow()),
                () -> assertEquals(0, correcto.intentos()),
                () -> assertEquals(1, equivocado.intentos()),
                () -> assertTrue(equivocado.usadoEn().isEmpty()));
    }

    @Test
    @DisplayName("Un código ya usado no se vuelve a canjear")
    void unCodigoUsadoNoSirveOtraVez() {
        CodigoAcceso codigo = codigo();
        codigo.validar(HASH, AHORA);

        assertThrows(CodigoYaUsado.class, () -> codigo.validar(HASH, AHORA.plusSeconds(1)));
    }

    @Test
    @DisplayName("Un hash que no coincide suma un intento antes de fallar")
    void unHashMaloSumaIntento() {
        CodigoAcceso codigo = codigo();

        assertThrows(CodigoInvalido.class, () -> codigo.validar(HASH_MALO, AHORA));

        assertAll(
                () -> assertEquals(1, codigo.intentos()),
                () -> assertEquals(4, codigo.intentosRestantes()),
                () -> assertTrue(codigo.usadoEn().isEmpty()),
                () -> assertTrue(codigo.estaVigente(AHORA)));
    }

    @Test
    @DisplayName("Cinco fallos dejan el código agotado y ya no acepta ni el correcto")
    void cincoFallosLoAgotan() {
        CodigoAcceso codigo = codigo();

        for (int intento = 1; intento <= 5; intento++) {
            assertThrows(CodigoInvalido.class, () -> codigo.validar(HASH_MALO, AHORA));
        }

        assertAll(
                () -> assertEquals(5, codigo.intentos()),
                () -> assertEquals(0, codigo.intentosRestantes()),
                () -> assertFalse(codigo.estaVigente(AHORA)),
                () -> assertThrows(CodigoAgotado.class, () -> codigo.validar(HASH, AHORA)));
    }

    @Test
    @DisplayName("Vence justo al llegar su fecha: no es válido el instante exacto")
    void venceAlLlegarSuFecha() {
        CodigoAcceso codigo = codigo();
        Instant vencimiento = AHORA.plus(Duration.ofHours(24));

        assertAll(
                () -> assertTrue(codigo.estaVigente(vencimiento.minusSeconds(1))),
                () -> assertFalse(codigo.estaVigente(vencimiento)),
                () -> assertThrows(CodigoVencido.class, () -> codigo.validar(HASH, vencimiento)));
    }

    @Test
    @DisplayName("El código vencido se avisa antes de contar el intento")
    void elVencidoNoCuentaIntento() {
        CodigoAcceso codigo = codigo();

        assertThrows(CodigoVencido.class,
                () -> codigo.validar(HASH_MALO, AHORA.plus(Duration.ofHours(24))));

        assertAll(
                () -> assertEquals(0, codigo.intentos()),
                () -> assertEquals(5, codigo.intentosRestantes()));
    }

    @Test
    @DisplayName("toString no muestra el hash del código")
    void toStringNoLlevaElHash() {
        CodigoAcceso codigo = codigo();

        String texto = codigo.toString();

        assertAll(
                () -> assertFalse(texto.contains(HASH)),
                () -> assertTrue(texto.contains("VERIFICAR_CORREO")));
    }

    @Test
    @DisplayName("toString no llama \"vigente\" a un código agotado ni a uno usado")
    void toStringDistingueUsadoAgotadoYVigente() {
        CodigoAcceso agotado = codigo();
        for (int intento = 1; intento <= 5; intento++) {
            assertThrows(CodigoInvalido.class, () -> agotado.validar(HASH_MALO, AHORA));
        }
        CodigoAcceso usado = codigo();
        usado.validar(HASH, AHORA);

        assertAll(
                () -> assertTrue(agotado.toString().contains("agotado")),
                () -> assertFalse(agotado.toString().contains("vigente")),
                () -> assertTrue(usado.toString().contains("usado")),
                () -> assertFalse(usado.toString().contains("vigente")),
                () -> assertTrue(codigo().toString().contains("vigente")));
    }

    @Test
    @DisplayName("estado distingue el vencido del vigente, y respeta usado y agotado")
    void estadoDistingueLosCuatroEstados() {
        Instant vencimiento = AHORA.plus(Duration.ofHours(24));
        CodigoAcceso usado = codigo();
        usado.validar(HASH, AHORA);
        CodigoAcceso agotado = codigo();
        for (int intento = 1; intento <= 5; intento++) {
            assertThrows(CodigoInvalido.class, () -> agotado.validar(HASH_MALO, AHORA));
        }

        assertAll(
                () -> assertEquals("vigente", codigo().estado(vencimiento.minusSeconds(1))),
                () -> assertEquals("vencido", codigo().estado(vencimiento)),
                () -> assertEquals("usado", usado.estado(vencimiento)),
                () -> assertEquals("agotado", agotado.estado(vencimiento)));
    }

    @Test
    @DisplayName("reconstruir rechaza una fila con el hash nulo o en blanco")
    void reconstruirRechazaHashVacio() {
        Instant expiraEn = AHORA.plus(Duration.ofHours(1));

        assertAll(
                () -> assertThrows(CodigoInvalido.class,
                        () -> reconstruir(null, expiraEn, null, 0)),
                () -> assertThrows(CodigoInvalido.class,
                        () -> reconstruir("", expiraEn, null, 0)),
                () -> assertThrows(CodigoInvalido.class,
                        () -> reconstruir("   ", expiraEn, null, 0)));
    }

    @Test
    @DisplayName("reconstruir rechaza un vencimiento nulo, anterior o igual a la creación")
    void reconstruirRechazaVencimientoImposible() {
        assertAll(
                () -> assertThrows(CodigoInvalido.class,
                        () -> reconstruir(HASH, null, null, 0)),
                () -> assertThrows(CodigoInvalido.class,
                        () -> reconstruir(HASH, AHORA.minusSeconds(1), null, 0)),
                () -> assertThrows(CodigoInvalido.class,
                        () -> reconstruir(HASH, AHORA, null, 0)));
    }

    @Test
    @DisplayName("reconstruir rechaza intentos negativos")
    void reconstruirRechazaIntentosNegativos() {
        assertThrows(CodigoInvalido.class,
                () -> reconstruir(HASH, AHORA.plus(Duration.ofHours(1)), null, -1));
    }

    @Test
    @DisplayName("reconstruir rechaza un uso anterior a la creación del código")
    void reconstruirRechazaUsoAnteriorALaCreacion() {
        assertAll(
                () -> assertThrows(CodigoInvalido.class, () -> reconstruir(
                        HASH, AHORA.plus(Duration.ofHours(1)), AHORA.minusSeconds(1), 0)),
                () -> assertEquals(AHORA, reconstruir(
                        HASH, AHORA.plus(Duration.ofHours(1)), AHORA, 0)
                        .usadoEn()
                        .orElseThrow()));
    }

    @Test
    @DisplayName("reconstruir acepta una fila válida tal como está en la base")
    void reconstruirAceptaUnaFilaValida() {
        Instant expiraEn = AHORA.plus(Duration.ofHours(1));

        CodigoAcceso codigo = reconstruir(HASH, expiraEn, null, 3);

        assertAll(
                () -> assertEquals(HASH, codigo.hash()),
                () -> assertEquals(expiraEn, codigo.expiraEn()),
                () -> assertEquals(3, codigo.intentos()),
                () -> assertEquals(2, codigo.intentosRestantes()),
                () -> assertEquals(AHORA, codigo.creadoEn()));
    }

    private static CodigoAcceso reconstruir(String hash, Instant expiraEn, Instant usadoEn, int intentos) {
        return CodigoAcceso.reconstruir(CodigoId.generar(), UsuarioId.generar(),
                TipoCodigo.VERIFICAR_CORREO, hash, expiraEn, usadoEn, intentos, AHORA);
    }

    private static CodigoAcceso codigo(TipoCodigo tipo) {
        return CodigoAcceso.generar(CodigoId.generar(), UsuarioId.generar(), tipo, HASH, AHORA);
    }

    private static CodigoAcceso codigo() {
        return codigo(TipoCodigo.VERIFICAR_CORREO);
    }
}
