package mx.rutaluvianos.identidad.application.caso;

import mx.rutaluvianos.identidad.application.soporte.AuditoriaDeContrasena;
import mx.rutaluvianos.identidad.application.soporte.HuellaDeToken;
import mx.rutaluvianos.identidad.application.soporte.OperacionAuditada;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import mx.rutaluvianos.identidad.application.dto.DesafioDeSegundoPaso;
import mx.rutaluvianos.identidad.application.dto.ResultadoDeInicio;
import mx.rutaluvianos.identidad.application.dto.SesionIniciada;
import mx.rutaluvianos.identidad.application.dto.SolicitudInicio;
import mx.rutaluvianos.identidad.application.dto.TokenDeAcceso;
import mx.rutaluvianos.identidad.application.dto.VigenciasDelRefresco;
import mx.rutaluvianos.identidad.application.port.entrada.PrepararDesafioDeSegundoPaso;
import mx.rutaluvianos.identidad.application.port.salida.EmisorDeTokens;
import mx.rutaluvianos.identidad.application.port.salida.GeneradorDeRefresco;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioIntentosLogin;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioRoles;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioSesiones;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.salida.ServicioHash;
import mx.rutaluvianos.identidad.application.port.salida.Transaccion;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.politica.LimiteDeIntentos;
import mx.rutaluvianos.identidad.domain.politica.PermisosPorRol;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.modelo.Sesion;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.error.CambioDeContrasenaRequerido;
import mx.rutaluvianos.identidad.domain.error.CorreoInvalido;
import mx.rutaluvianos.identidad.domain.error.CredencialesInvalidas;
import mx.rutaluvianos.identidad.domain.error.SegundoPasoRequerido;

/**
 * CU-04: entrar con correo y contrasena y abrir una sesion (docs/55 seccion 5).
 *
 * <p>Los ocho pasos del documento van en orden: normalizar el correo, frenar la fuerza bruta,
 * buscar a la persona, comparar la contrasena, mirar el estado, registrar el intento exitoso,
 * generar los tokens y <strong>guardar la sesion antes de devolverlos</strong>. Si se devolvieran
 * antes de guardar, la app recibiria una sesion que el servidor no conoce.</p>
 *
 * <p><strong>Dos tokens desde la decision 192 (docs/70 secciones 1 y 3):</strong></p>
 * <ol>
 *   <li>El <strong>acceso</strong> es un JWT firmado que emite {@link EmisorDeTokens}. No se guarda
 *       en ninguna tabla: viaja al cliente y se valida por firma y vencimiento.</li>
 *   <li>El <strong>refresco</strong> es opaco: lo genera {@link GeneradorDeRefresco} con
 *       {@code SecureRandom} y de el se guarda <strong>solo el SHA-256</strong> en
 *       {@code sesion.token_hash}. Ese hash es el que permite revocarlo en el acto.</li>
 * </ol>
 *
 * <p><strong>Regla de seguridad:</strong> un correo inexistente, una contrasena equivocada y una
 * cuenta dada de baja dan el mismo {@link CredencialesInvalidas}, con el mismo mensaje. Si no, la
 * pantalla de entrada sirve para descubrir quien esta registrado (docs/55 seccion 2.4). La cuenta
 * {@code BLOQUEADA} si se anuncia: aqui la persona ya demostro la contrasena, que es justo la
 * consecuencia que asume la decision 136 para el endpoint sin sesion (docs/54 seccion 6.9.9).</p>
 *
 * <p>Solo lanza lo que el documento fija: {@link CredencialesInvalidas}, {@link CuentaBloqueada} y
 * los errores de la politica {@link LimiteDeIntentos}. No manda codigos, no crea perfiles y nunca
 * guarda el token en claro.</p>
 *
 * <p><strong>Atomicidad (decision 170, docs/56 seccion 11).</strong> Una entrada correcta escribe
 * dos veces: anota el intento exitoso y guarda la sesion. Las dos van dentro de una sola
 * transaccion, mediante el puerto {@link Transaccion}: si el guardado de la sesion falla, no queda
 * ni sesion ni intento a medias, y el cliente recibe el error en vez de un token de una sesion que
 * el servidor no conoce.</p>
 *
 * <p><strong>Segundo paso del admin (decision 231, docs/83 seccion 3).</strong> Si la persona tiene un
 * rol que lo exige (admin, operador, soporte, cobranza), la contrasena correcta <strong>no abre
 * sesion</strong>: {@link #iniciar} devuelve un {@link ResultadoDeInicio.RequiereSegundoPaso} con un
 * acceso intermedio. Los demas roles entran igual que siempre. {@link #ejecutar} sigue devolviendo
 * solo una sesion completa y, ante una cuenta que exige el segundo paso, lanza
 * {@link SegundoPasoRequerido}: no existe camino por este caso de uso que abra sesion sin el.</p>
 *
 * <p>El token se genera <strong>fuera</strong> de la transaccion: un generador no es un dato que se
 * pueda revertir y no debe alargar el bloque de base de datos. Los intentos fallidos tambien se
 * anotan fuera de la transaccion de exito, porque su razon de ser es persistir aunque la entrada
 * falle.</p>
 */
public final class IniciarSesion {

    private final RepositorioUsuarios usuarios;
    private final RepositorioSesiones sesiones;
    private final RepositorioIntentosLogin intentos;
    private final RepositorioRoles roles;
    private final ServicioHash servicioHash;
    private final GeneradorDeRefresco generadorDeRefresco;
    private final EmisorDeTokens emisorDeTokens;
    private final VigenciasDelRefresco vigencias;
    private final Reloj reloj;
    private final Transaccion transaccion;
    private final PrepararDesafioDeSegundoPaso desafios;
    private final OperacionAuditada auditada;

    public IniciarSesion(RepositorioUsuarios usuarios,
                         RepositorioSesiones sesiones,
                         RepositorioIntentosLogin intentos,
                         RepositorioRoles roles,
                         ServicioHash servicioHash,
                         GeneradorDeRefresco generadorDeRefresco,
                         EmisorDeTokens emisorDeTokens,
                         VigenciasDelRefresco vigencias,
                         Reloj reloj,
                         Transaccion transaccion,
                         PrepararDesafioDeSegundoPaso desafios,
                         OperacionAuditada auditada) {
        this.usuarios = Objects.requireNonNull(usuarios, "El repositorio de usuarios es obligatorio");
        this.sesiones = Objects.requireNonNull(sesiones, "El repositorio de sesiones es obligatorio");
        this.intentos = Objects.requireNonNull(intentos, "El repositorio de intentos es obligatorio");
        this.roles = Objects.requireNonNull(roles, "El repositorio de roles es obligatorio");
        this.servicioHash = Objects.requireNonNull(servicioHash, "El servicio de hash es obligatorio");
        this.generadorDeRefresco = Objects.requireNonNull(generadorDeRefresco,
                "El generador de refrescos es obligatorio");
        this.emisorDeTokens = Objects.requireNonNull(emisorDeTokens,
                "El emisor de tokens es obligatorio");
        this.vigencias = Objects.requireNonNull(vigencias,
                "Las vigencias del refresco son obligatorias");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
        this.transaccion = Objects.requireNonNull(transaccion, "La transacción es obligatoria");
        this.desafios = Objects.requireNonNull(desafios, "El preparador del segundo paso es obligatorio");
        this.auditada = Objects.requireNonNull(auditada, "La operación auditada es obligatoria");
    }

    /**
     * Entrada que solo admite una sesion completa: para quien exige segundo paso lanza
     * {@link SegundoPasoRequerido}. La API usa {@link #iniciar}.
     */
    public SesionIniciada ejecutar(SolicitudInicio solicitud) {
        return switch (iniciar(solicitud)) {
            case ResultadoDeInicio.Completo completo -> completo.sesion();
            case ResultadoDeInicio.RequiereSegundoPaso pendiente -> throw new SegundoPasoRequerido();
            case ResultadoDeInicio.RequiereCambioDeContrasena cambio -> throw new CambioDeContrasenaRequerido();
        };
    }

    /** La entrada de la API: o una sesion, o el desafio del segundo paso (docs/83 S1 y S2). */
    public ResultadoDeInicio iniciar(SolicitudInicio solicitud) {
        Objects.requireNonNull(solicitud, "La solicitud de inicio de sesión es obligatoria");
        Instant ahora = reloj.ahora();
        String ip = textoLimpio(solicitud.ip());

        // 1. Un correo mal escrito no se anuncia como tal: en esta pantalla es credencial invalida.
        Correo correo = correoDe(solicitud.correo());

        // 2. La politica se pregunta antes de mirar si la cuenta existe.
        frenarSiHaceFalta(correo, ip, ahora);

        // 3. No existe: se anota el fallo y se responde igual que una contrasena mala.
        Optional<Usuario> encontrado = usuarios.buscarPorCorreo(correo);
        if (encontrado.isEmpty()) {
            intentos.registrar(correo.valor(), ip, false, ahora);
            throw new CredencialesInvalidas();
        }
        Usuario usuario = encontrado.orElseThrow();

        // 4. La comparacion la hace la infraestructura; aqui no se ve la contrasena ni el hash.
        if (!coincide(solicitud.contrasena(), usuario)) {
            intentos.registrar(correo.valor(), ip, false, ahora);
            throw new CredencialesInvalidas();
        }

        // 4 bis. Una contraseña temporal CADUCADA no sirve para nada (decisión 270, T7): responde igual que
        //    una contraseña mala, sin delatar que era la temporal. Se mira antes que el estado de la
        //    cuenta para que una contraseña que no vale no dé ni siquiera el aviso de «bloqueada».
        if (usuario.contrasenaTemporalVencida(ahora)) {
            intentos.registrar(correo.valor(), ip, false, ahora);
            throw new CredencialesInvalidas();
        }

        // 5. Quien entra y con que error lo decide el agregado (decision 137): PENDIENTE y
        //    SUSPENDIDO entran; BLOQUEADO se anuncia porque ya demostro la contrasena; BAJA
        //    responde igual que una credencial mala. El caso de uso no conoce los estados.
        usuario.exigirEntradaPermitida();

        // 5 bis. Contraseña temporal VIGENTE (T1): no hay sesión ni desafío del segundo paso, solo un acceso
        //    intermedio que sirve para cambiarla. El segundo paso llega después, en el siguiente inicio.
        if (usuario.contrasenaTemporalVigente(ahora)) {
            // T10: quedó el rastro de que se entró con la temporal, junto con el intento exitoso (decisión 254).
            TokenDeAcceso intermedio = auditada.ejecutar(
                    () -> {
                        intentos.registrar(correo.valor(), ip, true, ahora);
                        return emisorDeTokens.emitirIntermedioDeCambioDeContrasena(usuario.id(), ahora);
                    },
                    emitido -> AuditoriaDeContrasena.ok(AuditoriaDeContrasena.ENTRADA_CON_TEMPORAL,
                            usuario.id(), ahora, ip, null, Map.of("temporal", true)),
                    rechazo -> AuditoriaDeContrasena.negado(AuditoriaDeContrasena.ENTRADA_CON_TEMPORAL,
                            usuario.id(), ahora, ip, null, rechazo.getClass().getSimpleName()));
            return new ResultadoDeInicio.RequiereCambioDeContrasena(intermedio);
        }

        // 6. El exito se anota dentro de la transaccion del paso 8, junto con la sesion: las dos
        //    filas quedan o no queda ninguna.

        // 7 y 8. Dos tokens: el acceso (JWT firmado, no se guarda en la base) y el refresco (opaco,
        //    del que solo queda su hash). Ambos se generan fuera de la transaccion; la sesion se
        //    guarda junto con el intento exitoso en una sola transaccion: o quedan las dos filas, o
        //    no queda ninguna. El claim `sid` del JWT es el id de esta misma sesion.
        List<AsignacionDeRol> rolesVigentes = roles.vigentesDe(usuario.id(), ahora);
        boolean puedeVender = usuario.puedeVender(
                PermisosPorRol.hayRolDeNegocioVigente(rolesVigentes, ahora));

        // Segundo paso (decision 231): la contrasena ya fue correcta, pero quien tiene un rol de
        // plataforma NO recibe sesion todavia, solo un acceso intermedio de un solo proposito.
        Optional<DesafioDeSegundoPaso> desafio = desafios.preparar(
                usuario, rolesVigentes, solicitud.recordarme(), solicitud.dispositivo(), ip, ahora);
        if (desafio.isPresent()) {
            intentos.registrar(correo.valor(), ip, true, ahora);
            return new ResultadoDeInicio.RequiereSegundoPaso(desafio.orElseThrow());
        }

        SesionId sesionId = SesionId.generar();
        String refresco = generadorDeRefresco.generar();
        Sesion sesion = Sesion.abrir(sesionId, usuario.id(), HuellaDeToken.de(refresco),
                solicitud.dispositivo(), ip, vigencias.para(solicitud.recordarme()), ahora);
        TokenDeAcceso acceso = emisorDeTokens.emitir(
                sesionId, usuario.id(), usuario.estado(), rolesVigentes, ahora);

        transaccion.ejecutar(() -> {
            intentos.registrar(correo.valor(), ip, true, ahora);
            sesiones.guardar(sesion);
            return null;
        });

        return new ResultadoDeInicio.Completo(new SesionIniciada(acceso.valor(),
                acceso.expiraEn(),
                refresco,
                sesion.expiraEn(),
                sesion.id(),
                usuario.estado(),
                usuario.puedeComprar(),
                puedeVender,
                usuario.suspensionMotivo()));
    }

    /** Paso 1: un correo ilegible es una credencial invalida, nunca {@code CorreoInvalido}. */
    private static Correo correoDe(String texto) {
        try {
            return new Correo(texto);
        } catch (CorreoInvalido ilegible) {
            throw new CredencialesInvalidas();
        }
    }

    /** Paso 2: las dos ventanas de la politica, por correo + IP (docs/55 seccion 3). */
    private void frenarSiHaceFalta(Correo correo, String ip, Instant ahora) {
        int en15Minutos = intentos.contarFallidos(
                correo.valor(), ip, ahora.minus(LimiteDeIntentos.PAUSA));
        int enUnaHora = intentos.contarFallidos(
                correo.valor(), ip, ahora.minus(LimiteDeIntentos.PAUSA_LARGA));
        LimiteDeIntentos.puedeIntentar(en15Minutos, enUnaHora);
    }

    /** Una cuenta sin contrasena (solo entra por codigo) no puede coincidir con nada. */
    private boolean coincide(String contrasena, Usuario usuario) {
        String hash = usuario.contrasenaHash();
        if (contrasena == null || contrasena.isEmpty() || hash == null) {
            return false;
        }
        return servicioHash.coincide(contrasena, hash);
    }

    private static String textoLimpio(String texto) {
        return texto == null ? "" : texto.trim();
    }
}
