package mx.rutaluvianos.identidad.application.caso;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

import mx.rutaluvianos.identidad.application.dto.SesionRefrescada;
import mx.rutaluvianos.identidad.application.dto.TokenDeAcceso;
import mx.rutaluvianos.identidad.application.port.entrada.RefrescarSesion;
import mx.rutaluvianos.identidad.application.port.salida.EmisorDeTokens;
import mx.rutaluvianos.identidad.application.port.salida.GeneradorDeRefresco;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioRoles;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioSesiones;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.salida.Transaccion;
import mx.rutaluvianos.identidad.application.soporte.HuellaDeToken;
import mx.rutaluvianos.identidad.domain.error.CuentaBloqueada;
import mx.rutaluvianos.identidad.domain.error.SesionInvalida;
import mx.rutaluvianos.identidad.domain.error.SesionRevocada;
import mx.rutaluvianos.identidad.domain.error.SesionVencida;
import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.modelo.Sesion;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.valor.SesionId;

/**
 * Implementacion de {@link RefrescarSesion}: rotacion del refresco con deteccion de reuso
 * (docs/71 §2.2–§2.6, entrega 7b-2).
 *
 * <p>El refresco llega en claro y <strong>solo se usa para calcular su SHA-256</strong>: con ese
 * hash se busca la fila, igual que se guardo en el login. El token en claro no se registra en
 * ningun sitio.</p>
 *
 * <p>Orden de las comprobaciones, que importa:</p>
 * <ol>
 *   <li><strong>No existe</strong> → 401 {@link SesionInvalida}.</li>
 *   <li><strong>Ya rotado</strong> ({@code reemplazadaPor} no nulo) → es reuso: se revoca la
 *       familia completa y se responde 401. Este caso se mira <em>antes</em> que «revocada», porque
 *       una fila rotada esta revocada y no queremos confundir un cierre normal con un robo.</li>
 *   <li><strong>Revocado o vencido</strong> → 401 {@link SesionInvalida}.</li>
 *   <li><strong>Cuenta bloqueada</strong> → 403 {@link CuentaBloqueada}; <strong>de baja</strong> →
 *       401 {@link SesionInvalida} (docs/71 §2.2).</li>
 * </ol>
 *
 * <p>La rotacion crea una fila nueva con <strong>el mismo dispositivo, la misma IP, la misma
 * familia y el mismo vencimiento</strong>, y marca la vieja con {@code reemplazadaPor}. Las dos
 * escrituras van dentro de una sola transaccion ({@link Transaccion}): no puede quedar un refresco
 * nuevo vivo si falla el quemado del viejo. La revocacion por reuso tambien es una sola escritura.</p>
 *
 * <p>El JWT nuevo se emite <strong>fuera</strong> de la transaccion, como en el login: firmar no se
 * puede revertir y no debe alargar el bloque de base de datos.</p>
 */
public final class ServicioRefrescarSesion implements RefrescarSesion {

    private final RepositorioSesiones sesiones;
    private final RepositorioUsuarios usuarios;
    private final RepositorioRoles roles;
    private final GeneradorDeRefresco generadorDeRefresco;
    private final EmisorDeTokens emisorDeTokens;
    private final Reloj reloj;
    private final Transaccion transaccion;

    public ServicioRefrescarSesion(RepositorioSesiones sesiones,
                                   RepositorioUsuarios usuarios,
                                   RepositorioRoles roles,
                                   GeneradorDeRefresco generadorDeRefresco,
                                   EmisorDeTokens emisorDeTokens,
                                   Reloj reloj,
                                   Transaccion transaccion) {
        this.sesiones = Objects.requireNonNull(sesiones, "El repositorio de sesiones es obligatorio");
        this.usuarios = Objects.requireNonNull(usuarios, "El repositorio de usuarios es obligatorio");
        this.roles = Objects.requireNonNull(roles, "El repositorio de roles es obligatorio");
        this.generadorDeRefresco = Objects.requireNonNull(generadorDeRefresco,
                "El generador de refrescos es obligatorio");
        this.emisorDeTokens = Objects.requireNonNull(emisorDeTokens,
                "El emisor de tokens es obligatorio");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
        this.transaccion = Objects.requireNonNull(transaccion, "La transacción es obligatoria");
    }

    @Override
    public SesionRefrescada ejecutar(String tokenDeRefresco) {
        if (tokenDeRefresco == null || tokenDeRefresco.isBlank()) {
            throw new SesionInvalida();
        }
        Instant ahora = reloj.ahora();
        Sesion actual = sesiones.buscarPorTokenHash(HuellaDeToken.de(tokenDeRefresco))
                .orElseThrow(SesionInvalida::new);

        // Reuso: el refresco ya se uso una vez. No basta con rechazarlo; la familia entera muere.
        if (actual.fueReemplazada()) {
            sesiones.revocarFamilia(actual.familia(), ahora);
            throw new SesionInvalida();
        }

        try {
            actual.exigirVigente(ahora);
        } catch (SesionRevocada | SesionVencida noSirve) {
            throw new SesionInvalida();
        }

        Usuario usuario = usuarios.buscarPorId(actual.usuarioId())
                .orElseThrow(SesionInvalida::new);
        exigirCuentaQuePuedeRenovar(usuario);

        SesionId nuevoId = SesionId.generar();
        String refresco = generadorDeRefresco.generar();
        Sesion nueva = Sesion.heredar(nuevoId, actual, HuellaDeToken.de(refresco), ahora);
        actual.reemplazarPor(nuevoId, ahora);
        // El token renovado lleva los roles de hoy, no los del login: si cambiaron en estos minutos,
        // el acceso nuevo nace con la verdad vigente (docs/69 §8).
        List<AsignacionDeRol> rolesVigentes = roles.vigentesDe(usuario.id(), ahora);
        // La marca del segundo paso se hereda con la sesión (docs/83 S21): si no, el admin perdería el
        // acceso a sus rutas a los 15 minutos. Y nunca se concede de más: solo la tiene quien la tenía.
        TokenDeAcceso acceso = actual.segundoPaso()
                .map(via -> emisorDeTokens.emitirConSegundoPaso(
                        nuevoId, usuario.id(), usuario.estado(), rolesVigentes, ahora, via))
                .orElseGet(() -> emisorDeTokens.emitir(
                        nuevoId, usuario.id(), usuario.estado(), rolesVigentes, ahora));

        transaccion.ejecutar(() -> {
            sesiones.guardar(actual);
            sesiones.guardar(nueva);
            return null;
        });

        return new SesionRefrescada(acceso.valor(), acceso.expiraEn(), refresco, nueva.expiraEn());
    }

    /**
     * Una cuenta bloqueada no renueva (403) y una dada de baja recibe el 401 de sesion invalida:
     * asi la pantalla no revela que la cuenta existio (docs/71 §2.2). PENDIENTE, ACTIVO y
     * SUSPENDIDO pueden renovar: entraron al abrir la sesion (decision 137).
     */
    private static void exigirCuentaQuePuedeRenovar(Usuario usuario) {
        EstadoUsuario estado = usuario.estado();
        if (estado == EstadoUsuario.BLOQUEADO) {
            throw new CuentaBloqueada();
        }
        if (estado == EstadoUsuario.BAJA) {
            throw new SesionInvalida();
        }
    }
}
