package mx.rutaluvianos.identidad.application.caso;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mx.rutaluvianos.identidad.application.dobles.PublicadorEventosFalso;
import mx.rutaluvianos.identidad.application.dobles.RelojFijo;
import mx.rutaluvianos.identidad.application.dobles.RepositorioRolesEnMemoria;
import mx.rutaluvianos.identidad.application.dobles.RepositorioUsuariosEnMemoria;
import mx.rutaluvianos.identidad.application.dobles.SesionesRevocadasFalsas;
import mx.rutaluvianos.identidad.application.dobles.TransaccionDirecta;
import mx.rutaluvianos.identidad.application.port.salida.SesionesVivas;
import mx.rutaluvianos.identidad.application.port.salida.Transaccion;
import mx.rutaluvianos.identidad.domain.estado.EstadoRol;
import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.evento.UsuarioDadoDeBaja;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.valor.AsignacionDeRolId;
import mx.rutaluvianos.identidad.domain.valor.Contrasena;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.NombrePersona;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.Telefono;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Regla 8 de docs/69 §6: al dar de baja a una persona, sus roles pasan a {@code REVOCADO}
 * <strong>en la misma transacción</strong>. Y decisión 204: las sesiones vivas de esa persona se
 * meten en la lista negra en esa misma transacción, para que su access token deje de valer en el
 * acto y no a los 15 minutos (12 h en {@code qa}).
 *
 * <p>Es la doceava prueba obligatoria del §8 y vive aquí, no en la API, porque dar de baja no tiene
 * endpoint en esta entrega: lo que se comprueba es el caso de uso. Para que «misma transacción» no
 * quede en una promesa, la {@link Transaccion} de la prueba mira el estado <strong>justo antes de
 * confirmar</strong>: si el rol ya está revocado, la cuenta ya está {@code BAJA} y los {@code sid}
 * vivos ya están en la lista negra dentro de esa única ejecución, las escrituras fueron del mismo
 * bloque; si alguna hubiera quedado fuera, el estado dentro no sería ese.</p>
 */
class DarDeBajaUsuarioTest {

    private static final Instant AHORA = Instant.parse("2026-12-05T10:00:00Z");
    private static final Duration VIGENCIA = Duration.ofMinutes(15);
    private static final UUID NEGOCIO = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final String CORREO = "ana.baja@negocio.com";
    private static final String MOTIVO = "Ya no quiero la cuenta";

    private final RepositorioUsuariosEnMemoria usuarios = new RepositorioUsuariosEnMemoria();
    private final RepositorioRolesEnMemoria roles = new RepositorioRolesEnMemoria();
    private final RelojFijo reloj = new RelojFijo(AHORA);
    private final PublicadorEventosFalso publicador = new PublicadorEventosFalso();
    private final SesionesRevocadasFalsas revocadas = new SesionesRevocadasFalsas(reloj);
    private final SesionesVivasFijas sesionesVivas = new SesionesVivasFijas();

    @Test
    @DisplayName("dar de baja revoca los roles en la misma transacción")
    void darDeBajaRevocaLosRoles() {
        Usuario usuario = sembrarActivoConRol();
        TransaccionQueMira transaccion = new TransaccionQueMira(usuarios, roles, usuario.id());

        caso(transaccion).ejecutar(usuario.id(), usuario.id(), MOTIVO);

        assertEquals(EstadoUsuario.BAJA, usuarios.buscarPorId(usuario.id()).orElseThrow().estado(),
                "la cuenta queda de baja");

        List<AsignacionDeRol> guardadas = roles.todas();
        assertEquals(1, guardadas.size(), "la fila del rol no se borra: se revoca (regla 7)");
        AsignacionDeRol rol = guardadas.getFirst();
        assertAll(
                () -> assertEquals(EstadoRol.REVOCADO, rol.estado()),
                () -> assertEquals(AHORA, rol.hasta().orElse(null),
                        "la revocación cierra la vigencia en el instante de la baja"),
                () -> assertEquals(1, transaccion.veces(),
                        "una sola transacción para las dos escrituras"),
                () -> assertEquals(Boolean.TRUE, transaccion.usuarioYaDeBajaDentro(),
                        "la baja ocurrió dentro del bloque"),
                () -> assertEquals(Boolean.FALSE, transaccion.rolSeguiaVigenteDentro(),
                        "el rol ya estaba revocado dentro del bloque, no después"),
                () -> assertTrue(rol.usuarioId().equals(usuario.id())),
                () -> assertEquals(1, publicador.publicados().size(),
                        "el evento se publica después del commit"),
                () -> assertInstanceOf(UsuarioDadoDeBaja.class,
                        publicador.publicados().getFirst()));
    }

    @Test
    @DisplayName("dar de baja mata las sesiones vivas: cada sid queda en la lista negra con vencimiento ahora + vigencia (decisión 204)")
    void darDeBajaMataLasSesionesVivas() {
        Usuario usuario = sembrarActivoConRol();
        SesionId telefono = SesionId.generar();
        SesionId portatil = SesionId.generar();
        sesionesVivas.sembrar(usuario.id(), telefono, portatil);

        TransaccionQueMiraSesiones transaccion =
                new TransaccionQueMiraSesiones(revocadas, List.of(telefono, portatil));

        caso(transaccion).ejecutar(usuario.id(), usuario.id(), MOTIVO);

        assertAll(
                () -> assertEquals(usuario.id(), sesionesVivas.consultado(),
                        "se preguntan las sesiones vivas de la persona dada de baja"),
                () -> assertEquals(AHORA, sesionesVivas.consultadoEn(),
                        "se consultan en el instante de la baja"),
                () -> assertEquals(2, revocadas.cuantas(),
                        "cada sid vivo queda en la lista negra"),
                () -> assertTrue(revocadas.estaRevocada(telefono)),
                () -> assertTrue(revocadas.estaRevocada(portatil)),
                () -> assertEquals(Boolean.TRUE, transaccion.revocadasDentro(),
                        "las sesiones se mataron dentro de la misma transacción que la baja"),
                () -> assertEquals(EstadoUsuario.BAJA,
                        usuarios.buscarPorId(usuario.id()).orElseThrow().estado()));

        // El recuerdo dura exactamente ahora + vigencia: un milisegundo antes sigue muerta y, al
        // llegar al vencimiento, el sid ya no hace falta recordarlo.
        reloj.avanzar(VIGENCIA.minusMillis(1));
        assertTrue(revocadas.estaRevocada(telefono), "sigue revocada justo antes de vencer");
        reloj.avanzar(Duration.ofMillis(1));
        assertAll(
                () -> assertFalse(revocadas.estaRevocada(telefono),
                        "el recuerdo vence en ahora + vigencia"),
                () -> assertFalse(revocadas.estaRevocada(portatil),
                        "el recuerdo vence en ahora + vigencia"));
    }

    @Test
    @DisplayName("dar de baja sin sesiones vivas no falla y no revoca ninguna sesión")
    void darDeBajaSinSesionesVivasNoFalla() {
        Usuario usuario = sembrarActivoConRol();

        caso(new TransaccionDirecta()).ejecutar(usuario.id(), usuario.id(), MOTIVO);

        assertAll(
                () -> assertEquals(EstadoUsuario.BAJA,
                        usuarios.buscarPorId(usuario.id()).orElseThrow().estado()),
                () -> assertEquals(EstadoRol.REVOCADO, roles.todas().getFirst().estado()),
                () -> assertEquals(0, revocadas.cuantas(),
                        "sin sesiones vivas no hay sid que meter en la lista negra"),
                () -> assertEquals(usuario.id(), sesionesVivas.consultado(),
                        "se preguntó igual por las sesiones, y vinieron vacías"));
    }

    @Test
    @DisplayName("la vigencia del acceso tiene que ser mayor que cero")
    void vigenciaDelAccesoDebeSerPositiva() {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> construir(Duration.ZERO)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> construir(Duration.ofMinutes(-5))));
    }

    private DarDeBajaUsuario caso(Transaccion transaccion) {
        return new DarDeBajaUsuario(usuarios, roles, sesionesVivas, revocadas, reloj, publicador,
                transaccion, VIGENCIA);
    }

    private DarDeBajaUsuario construir(Duration vigencia) {
        return new DarDeBajaUsuario(usuarios, roles, sesionesVivas, revocadas, reloj, publicador,
                new TransaccionDirecta(), vigencia);
    }

    /** Una cuenta ACTIVA con un rol de negocio vigente, que es el caso de la regla 8. */
    private Usuario sembrarActivoConRol() {
        Usuario usuario = Usuario.registrar(
                UsuarioId.generar(),
                new NombrePersona("Ana", "López"),
                new Correo(CORREO),
                new Telefono("7000000009"),
                new Contrasena("contrasena-larga-2026"),
                "$argon2id$v=19$m=65536,t=3,p=4$c2FsdA$hashDePrueba",
                null,
                false,
                AHORA);
        usuario.verificarCorreo(AHORA);
        usuario.confirmarTelefono(AHORA);
        usuario.activar(AHORA);
        usuario.tomarEventos();
        usuarios.guardar(usuario);

        roles.sembrar(AsignacionDeRol.asignar(
                AsignacionDeRolId.generar(),
                usuario.id(),
                NEGOCIO,
                Rol.ENCARGADO,
                usuario.id().valor(),
                AHORA.minus(Duration.ofHours(1)),
                null));
        return usuario;
    }

    /**
     * Doble de {@link Transaccion} que, al terminar el bloque, mira si las dos escrituras ya pasaron
     * <strong>sin haber salido de él</strong>. No abre transacción de verdad: sin base no hay nada que
     * revertir; lo que aporta es la prueba de que las dos escrituras comparten bloque.
     */
    private static final class TransaccionQueMira implements Transaccion {

        private final RepositorioUsuariosEnMemoria usuarios;
        private final RepositorioRolesEnMemoria roles;
        private final UsuarioId usuarioId;
        private int veces;
        private Boolean usuarioYaDeBajaDentro;
        private Boolean rolSeguiaVigenteDentro;

        TransaccionQueMira(RepositorioUsuariosEnMemoria usuarios,
                           RepositorioRolesEnMemoria roles,
                           UsuarioId usuarioId) {
            this.usuarios = usuarios;
            this.roles = roles;
            this.usuarioId = usuarioId;
        }

        @Override
        public <T> T ejecutar(Supplier<T> trabajo) {
            veces++;
            T resultado = trabajo.get();
            usuarioYaDeBajaDentro = usuarios.buscarPorId(usuarioId).orElseThrow().estado()
                    == EstadoUsuario.BAJA;
            rolSeguiaVigenteDentro = !roles.vigentesDe(usuarioId, AHORA).isEmpty();
            return resultado;
        }

        int veces() {
            return veces;
        }

        Boolean usuarioYaDeBajaDentro() {
            return usuarioYaDeBajaDentro;
        }

        Boolean rolSeguiaVigenteDentro() {
            return rolSeguiaVigenteDentro;
        }
    }

    /**
     * Doble de {@link Transaccion} que mira los {@code sid} <strong>al entrar y al salir</strong>
     * del bloque: al entrar no deben estar revocados y al salir sí, de modo que las revocaciones
     * ocurrieron <em>dentro</em> de esta ejecución. Si la baja los matara después del commit,
     * al salir seguirían vivos; si los matara antes de abrir la transacción, al entrar ya
     * estarían revocados. En ambos casos {@link #revocadasDentro()} da {@code false}.
     */
    private static final class TransaccionQueMiraSesiones implements Transaccion {

        private final SesionesRevocadasFalsas revocadas;
        private final List<SesionId> sesiones;
        private Boolean revocadasDentro;

        TransaccionQueMiraSesiones(SesionesRevocadasFalsas revocadas, List<SesionId> sesiones) {
            this.revocadas = revocadas;
            this.sesiones = sesiones;
        }

        @Override
        public <T> T ejecutar(Supplier<T> trabajo) {
            boolean yaEstabanRevocadasAlEntrar = sesiones.stream().anyMatch(revocadas::estaRevocada);
            T resultado = trabajo.get();
            boolean estanRevocadasAlSalir = sesiones.stream().allMatch(revocadas::estaRevocada);
            revocadasDentro = !yaEstabanRevocadasAlEntrar && estanRevocadasAlSalir;
            return resultado;
        }

        Boolean revocadasDentro() {
            return revocadasDentro;
        }
    }

    /** Doble de {@link SesionesVivas} con los {@code sid} que la prueba quiere ver vivos. */
    private static final class SesionesVivasFijas implements SesionesVivas {

        private final Map<UsuarioId, List<SesionId>> vivas = new LinkedHashMap<>();
        private UsuarioId consultado;
        private Instant consultadoEn;

        void sembrar(UsuarioId usuarioId, SesionId... sesiones) {
            vivas.put(usuarioId, List.of(sesiones));
        }

        @Override
        public List<SesionId> vivasDe(UsuarioId usuarioId, Instant ahora) {
            consultado = usuarioId;
            consultadoEn = ahora;
            return vivas.getOrDefault(usuarioId, List.of());
        }

        UsuarioId consultado() {
            return consultado;
        }

        Instant consultadoEn() {
            return consultadoEn;
        }
    }
}
