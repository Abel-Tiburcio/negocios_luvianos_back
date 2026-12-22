package mx.rutaluvianos.identidad.application.caso;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

import mx.rutaluvianos.identidad.application.dto.RolAsignado;
import mx.rutaluvianos.identidad.application.dto.SolicitudDeAsignacionDeRol;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioRoles;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.salida.SesionesRevocadas;
import mx.rutaluvianos.identidad.application.port.salida.SesionesVivas;
import mx.rutaluvianos.identidad.application.port.salida.Transaccion;
import mx.rutaluvianos.identidad.domain.error.SegundoPasoRequerido;
import mx.rutaluvianos.identidad.domain.politica.SegundoPasoObligatorio;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.estado.Rol;
import mx.rutaluvianos.identidad.domain.error.UsuarioNoActivo;
import mx.rutaluvianos.identidad.domain.error.UsuarioNoEncontrado;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.politica.ReglasDeAsignacionDeRoles;
import mx.rutaluvianos.identidad.domain.valor.AsignacionDeRolId;
import mx.rutaluvianos.identidad.domain.valor.Correo;

/**
 * Dar un rol a una persona (docs/69 §7 {@code POST /v1/roles}, §9 paso 5).
 *
 * <p>Coordina el orden exacto de las <strong>seis primeras reglas del §6</strong>; el «qué» de cada una
 * vive donde se puede probar sin base: el ámbito en {@link AsignacionDeRol}, los permisos en
 * {@link ReglasDeAsignacionDeRoles} y el duplicado en {@link AsignacionDeRol#exigirQueNoChoqueCon}.</p>
 *
 * <ol>
 *   <li><strong>Existe la cuenta</strong> — se busca por correo; si no está, {@link UsuarioNoEncontrado}
 *       (404).</li>
 *   <li><strong>Catálogo y ámbito</strong> — {@link Rol#deCodigo} rechaza un rol inventado y la fábrica
 *       del agregado rechaza un rol de negocio sin negocio o uno de plataforma con negocio
 *       ({@code AmbitoInvalido}, 400). Se hace <em>antes</em> de mirar permisos: el ámbito inválido es
 *       un error de la petición, no de quién la hace.</li>
 *   <li><strong>Regla 1</strong> — nadie se asigna a sí mismo ({@code NoPuedesAsignarteEseRol}, 409).</li>
 *   <li><strong>Reglas 2 y 3</strong> — solo el dueño de ese negocio o un admin
 *       ({@code SinPermisoParaAsignar}, 403); el dueño no reparte roles de plataforma.</li>
 *   <li><strong>Regla 4</strong> — el destinatario tiene que estar {@code ACTIVO}
 *       ({@code UsuarioNoActivo}, 403).</li>
 *   <li><strong>Regla 6</strong> — no puede tener ya ese rol activo en el mismo ámbito
 *       ({@code RolYaAsignado}, 409). La base lo repite con {@code uq_usuario_rol_vigente} por si dos
 *       peticiones entran a la vez.</li>
 * </ol>
 *
 * <p><strong>Una escritura:</strong> guardar la asignación es un solo {@code INSERT}, así que no
 * necesita el puerto {@code Transaccion}. La carrera entre dos peticiones idénticas la resuelve el
 * índice parcial, que el repositorio traduce a {@code RolYaAsignado}.</p>
 */
public final class AsignarRol {

    private final RepositorioUsuarios usuarios;
    private final RepositorioRoles roles;
    private final Reloj reloj;
    private final SesionesVivas sesionesVivas;
    private final SesionesRevocadas revocadas;
    private final Transaccion transaccion;
    private final Duration vigenciaDelAcceso;

    /**
     * @param vigenciaDelAcceso cuánto se recuerda cada {@code sid} en la lista negra (la vida de su acceso)
     */
    public AsignarRol(RepositorioUsuarios usuarios, RepositorioRoles roles, Reloj reloj,
            SesionesVivas sesionesVivas, SesionesRevocadas revocadas, Transaccion transaccion,
            Duration vigenciaDelAcceso) {
        this.usuarios = Objects.requireNonNull(usuarios, "El repositorio de usuarios es obligatorio");
        this.roles = Objects.requireNonNull(roles, "El repositorio de roles es obligatorio");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
        this.sesionesVivas = Objects.requireNonNull(sesionesVivas,
                "El listado de sesiones vivas es obligatorio");
        this.revocadas = Objects.requireNonNull(revocadas, "La lista de sesiones revocadas es obligatoria");
        this.transaccion = Objects.requireNonNull(transaccion, "La transacción es obligatoria");
        Objects.requireNonNull(vigenciaDelAcceso, "La vigencia del acceso es obligatoria");
        if (vigenciaDelAcceso.isZero() || vigenciaDelAcceso.isNegative()) {
            throw new IllegalArgumentException(
                    "La vigencia del acceso tiene que ser mayor que cero: %s".formatted(vigenciaDelAcceso));
        }
        this.vigenciaDelAcceso = vigenciaDelAcceso;
    }

    /**
     * @return la asignación ya guardada, con su identificador y su estado {@code ACTIVO}
     * @throws UsuarioNoEncontrado si no hay cuenta con ese correo
     * @throws mx.rutaluvianos.identidad.domain.error.RolInvalido si el rol no está en el catálogo
     * @throws mx.rutaluvianos.identidad.domain.error.AmbitoInvalido si el negocio no cuadra con el rol
     * @throws mx.rutaluvianos.identidad.domain.error.NoPuedesAsignarteEseRol si el destinatario es quien pide
     * @throws mx.rutaluvianos.identidad.domain.error.SinPermisoParaAsignar si no es dueño ni admin
     * @throws UsuarioNoActivo si el destinatario no está {@code ACTIVO}
     * @throws mx.rutaluvianos.identidad.domain.error.RolYaAsignado si ya tenía ese rol activo ahí
     */
    public RolAsignado ejecutar(SolicitudDeAsignacionDeRol solicitud, boolean conSegundoPaso) {
        Objects.requireNonNull(solicitud, "La solicitud de asignación es obligatoria");
        Objects.requireNonNull(solicitud.solicitante(), "Quien pide el rol es obligatorio");
        Instant ahora = reloj.ahora();

        // 0. Deny-by-default (docs/83 S22): si la BASE dice que quien pide tiene un rol de plataforma,
        // su acceso tiene que traer la marca del segundo paso. El token puede ser de antes de que
        // recibiera el rol (sin amr): lo que manda es la base, no lo que el token dice de sí mismo.
        if (!conSegundoPaso && SegundoPasoObligatorio.aplicaA(
                roles.vigentesDe(solicitud.solicitante(), ahora), ahora)) {
            throw new SegundoPasoRequerido();
        }

        // 1 y 2. La cuenta existe y la petición es coherente antes de hablar de permisos.
        Correo correo = new Correo(solicitud.correo());
        Usuario destinatario = usuarios.buscarPorCorreo(correo)
                .orElseThrow(UsuarioNoEncontrado::new);
        Rol rol = Rol.deCodigo(solicitud.rol());
        AsignacionDeRol asignacion = AsignacionDeRol.asignar(
                AsignacionDeRolId.generar(),
                destinatario.id(),
                solicitud.negocioId(),
                rol,
                solicitud.solicitante().valor(),
                ahora,
                null);

        // 3. Regla 1: primero la identidad, después el permiso.
        ReglasDeAsignacionDeRoles.exigirQueNadieSeAsigneASiMismo(
                solicitud.solicitante(), destinatario.id());

        // 4. Reglas 2 y 3: dueño de ESE negocio o admin; el dueño no da roles de plataforma.
        ReglasDeAsignacionDeRoles.exigirPuedeGestionar(
                solicitud.solicitante(),
                solicitud.negocioId(),
                roles.vigentesDe(solicitud.solicitante(), ahora),
                ahora);

        // 5. Regla 4: un rol solo se da a quien puede operar.
        if (!destinatario.estado().permiteOperar()) {
            throw new UsuarioNoActivo(
                    "Esa cuenta no está activa: actívala antes de darle un rol");
        }

        // 6. Regla 6: no dos ACTIVO iguales en el mismo ámbito.
        asignacion.exigirQueNoChoqueCon(roles.vigentesDe(destinatario.id(), ahora));

        if (!SegundoPasoObligatorio.exige(rol)) {
            roles.guardar(asignacion);
            return RolAsignado.de(asignacion);
        }
        // Un rol de plataforma cierra las sesiones vivas de quien lo recibe (como al revocar, decisión
        // 204): sus accesos abiertos no traen la marca del segundo paso y, sin esto, seguirían valiendo
        // con el rol nuevo hasta vencer.
        List<SesionId> vivas = sesionesVivas.vivasDe(destinatario.id(), ahora);
        transaccion.ejecutar(() -> {
            roles.guardar(asignacion);
            for (SesionId sesion : vivas) {
                revocadas.revocar(sesion, ahora.plus(vigenciaDelAcceso));
            }
            return null;
        });
        return RolAsignado.de(asignacion);
    }
}
