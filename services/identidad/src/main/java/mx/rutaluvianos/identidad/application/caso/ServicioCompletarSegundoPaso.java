package mx.rutaluvianos.identidad.application.caso;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import mx.rutaluvianos.identidad.application.dto.SesionIniciada;
import mx.rutaluvianos.identidad.application.dto.SolicitudDeSegundoPaso;
import mx.rutaluvianos.identidad.application.dto.TokenDeAcceso;
import mx.rutaluvianos.identidad.application.dto.VigenciasDelRefresco;
import mx.rutaluvianos.identidad.application.port.entrada.CompletarSegundoPaso;
import mx.rutaluvianos.identidad.application.port.salida.AvisadorDeSeguridad;
import mx.rutaluvianos.identidad.application.port.salida.CifradorDeSecretos;
import mx.rutaluvianos.identidad.application.port.salida.EmisorDeTokens;
import mx.rutaluvianos.identidad.application.port.salida.GeneradorDeRefresco;
import mx.rutaluvianos.identidad.application.port.salida.RegistroDeAuditoria;
import mx.rutaluvianos.identidad.application.port.salida.Reloj;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioCodigos;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioCodigosDeRecuperacion;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioRoles;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioSegundoPaso;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioSesiones;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioUsuarios;
import mx.rutaluvianos.identidad.application.port.salida.SesionesRevocadas;
import mx.rutaluvianos.identidad.application.port.salida.ServicioHash;
import mx.rutaluvianos.identidad.application.soporte.AuditoriaDelSegundoPaso;
import mx.rutaluvianos.identidad.application.soporte.HuellaDeToken;
import mx.rutaluvianos.identidad.application.soporte.OperacionAuditada;
import mx.rutaluvianos.identidad.domain.error.CodigoAgotado;
import mx.rutaluvianos.identidad.domain.error.CodigoInvalido;
import mx.rutaluvianos.identidad.domain.error.CodigoVencido;
import mx.rutaluvianos.identidad.domain.error.CodigoYaUsado;
import mx.rutaluvianos.identidad.domain.error.ErrorDominio;
import mx.rutaluvianos.identidad.domain.error.SegundoPasoNoConfigurado;
import mx.rutaluvianos.identidad.domain.estado.MetodoDeSegundoPaso;
import mx.rutaluvianos.identidad.domain.estado.TipoCodigo;
import mx.rutaluvianos.identidad.domain.estado.ViaDelSegundoPaso;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.modelo.CodigoAcceso;
import mx.rutaluvianos.identidad.domain.modelo.CodigoDeRecuperacion;
import mx.rutaluvianos.identidad.domain.modelo.SegundoPaso;
import mx.rutaluvianos.identidad.domain.modelo.Sesion;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.politica.PermisosPorRol;
import mx.rutaluvianos.identidad.domain.politica.PoliticaDelSegundoPaso;
import mx.rutaluvianos.identidad.domain.politica.SegundoPasoObligatorio;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.identidad.domain.valor.SesionId;

/**
 * Escribir el código del segundo paso y, solo si es bueno, abrir la sesión completa
 * (docs/83 S7 a S15, S18, S21, S24; decisiones 231 y 256).
 *
 * <p><strong>Qué hace un código malo:</strong> suma un intento y se responde el mismo
 * {@link CodigoInvalido} genérico (S10); al llegar al límite configurado se bloquea el segundo paso un
 * rato y se avisa por correo (S11). Esos contadores <strong>no se pueden perder</strong> aunque el
 * intento falle, por eso un fallo no es una excepción dentro de la transacción: es un resultado
 * ({@code Rechazado}) que se guarda y audita, y la excepción se lanza ya fuera.</p>
 *
 * <p><strong>Qué acepta cada método:</strong></p>
 * <ul>
 *   <li>App: un código de 6 dígitos de la ventana corta que no se haya usado (S8, S9).</li>
 *   <li>Correo: el código vigente <em>de esa misma persona</em>, de un solo uso (S17, S18).</li>
 *   <li>Recuperación: uno de los códigos sin gastar de quien eligió la app; queda gastado (S12, S13).
 *       Sin códigos sin gastar no hay entrada por la web (S15).</li>
 * </ul>
 *
 * <p>Cada resultado se audita en la misma transacción (decisión 254). El acceso lleva la marca
 * {@code amr} (S21) y la sesión guarda con qué se pasó, para que el refresco la conserve.</p>
 */
public final class ServicioCompletarSegundoPaso implements CompletarSegundoPaso {

    private final boolean habilitado;
    private final RepositorioUsuarios usuarios;
    private final RepositorioRoles roles;
    private final RepositorioSegundoPaso segundoPasos;
    private final RepositorioCodigosDeRecuperacion recuperacion;
    private final RepositorioCodigos codigos;
    private final RepositorioSesiones sesiones;
    private final ServicioHash servicioHash;
    private final CifradorDeSecretos cifrador;
    private final GeneradorDeRefresco generadorDeRefresco;
    private final EmisorDeTokens emisorDeTokens;
    private final VigenciasDelRefresco vigencias;
    private final SesionesRevocadas desafiosGastados;
    private final RegistroDeAuditoria auditoria;
    private final OperacionAuditada auditada;
    private final AvisadorDeSeguridad avisador;
    private final Reloj reloj;
    private final PoliticaDelSegundoPaso politica;

    public ServicioCompletarSegundoPaso(boolean habilitado,
            RepositorioUsuarios usuarios,
            RepositorioRoles roles,
            RepositorioSegundoPaso segundoPasos,
            RepositorioCodigosDeRecuperacion recuperacion,
            RepositorioCodigos codigos,
            RepositorioSesiones sesiones,
            ServicioHash servicioHash,
            CifradorDeSecretos cifrador,
            GeneradorDeRefresco generadorDeRefresco,
            EmisorDeTokens emisorDeTokens,
            VigenciasDelRefresco vigencias,
            SesionesRevocadas desafiosGastados,
            RegistroDeAuditoria auditoria,
            OperacionAuditada auditada,
            AvisadorDeSeguridad avisador,
            Reloj reloj,
            PoliticaDelSegundoPaso politica) {
        this.habilitado = habilitado;
        this.usuarios = Objects.requireNonNull(usuarios, "El repositorio de usuarios es obligatorio");
        this.roles = Objects.requireNonNull(roles, "El repositorio de roles es obligatorio");
        this.segundoPasos = Objects.requireNonNull(segundoPasos, "El repositorio es obligatorio");
        this.recuperacion = Objects.requireNonNull(recuperacion,
                "El repositorio de códigos de recuperación es obligatorio");
        this.codigos = Objects.requireNonNull(codigos, "El repositorio de códigos es obligatorio");
        this.sesiones = Objects.requireNonNull(sesiones, "El repositorio de sesiones es obligatorio");
        this.servicioHash = Objects.requireNonNull(servicioHash, "El servicio de hash es obligatorio");
        this.cifrador = Objects.requireNonNull(cifrador, "El cifrador es obligatorio");
        this.generadorDeRefresco = Objects.requireNonNull(generadorDeRefresco,
                "El generador de refrescos es obligatorio");
        this.emisorDeTokens = Objects.requireNonNull(emisorDeTokens, "El emisor de tokens es obligatorio");
        this.vigencias = Objects.requireNonNull(vigencias, "Las vigencias del refresco son obligatorias");
        this.desafiosGastados = Objects.requireNonNull(desafiosGastados,
                "La lista de desafíos gastados es obligatoria");
        this.auditoria = Objects.requireNonNull(auditoria, "El registro de auditoría es obligatorio");
        this.auditada = Objects.requireNonNull(auditada, "La operación auditada es obligatoria");
        this.avisador = Objects.requireNonNull(avisador, "El avisador de seguridad es obligatorio");
        this.reloj = Objects.requireNonNull(reloj, "El reloj es obligatorio");
        this.politica = Objects.requireNonNull(politica, "La política es obligatoria");
    }

    @Override
    public SesionIniciada ejecutar(SolicitudDeSegundoPaso solicitud) {
        Objects.requireNonNull(solicitud, "La solicitud es obligatoria");
        Instant ahora = reloj.ahora();
        // S20: una cuenta que no existe, no puede entrar o ya no tiene rol que exija el segundo paso
        // responde EXACTAMENTE igual que un código incorrecto (400 genérico): quien escribe un código
        // no puede saber si la cuenta existe. No cuenta intentos porque no hay a quién contárselos.
        Usuario usuario = cuentaElegible(solicitud, ahora).orElseThrow(CodigoInvalido::new);

        Resultado resultado = auditada.ejecutar(
                () -> verificar(usuario, solicitud, ahora),
                salio -> eventoDe(salio, usuario, solicitud, ahora),
                rechazo -> AuditoriaDelSegundoPaso.negado(AuditoriaDelSegundoPaso.RECHAZADO,
                        usuario.id(), ahora, solicitud.ip(), solicitud.userAgent(),
                        Map.of("motivo", rechazo.getClass().getSimpleName())));

        return switch (resultado) {
            case Resultado.Aceptado aceptado -> {
                gastarElDesafio(solicitud);
                yield aceptado.sesion();
            }
            case Resultado.Rechazado rechazado -> {
                if (rechazado.bloqueoNuevo()) {
                    // Fuera de la transacción: un correo no se deshace (decisión 256: se avisa).
                    avisador.avisarBloqueoDelSegundoPaso(usuario.correo(), politica.bloqueo());
                }
                throw new CodigoInvalido();
            }
        };
    }

    /**
     * El acceso intermedio es de UN solo uso: al completar el paso su {@code jti} entra en la lista negra
     * (la de las sesiones cerradas, que ya sabe de vencimientos) hasta que el propio intermedio habría
     * vencido. Así un intermedio no sirve para abrir una segunda sesión con otro código.
     */
    private void gastarElDesafio(SolicitudDeSegundoPaso solicitud) {
        if (solicitud.desafioId() == null || solicitud.desafioExpira() == null) {
            return;
        }
        desafiosGastados.revocar(SesionId.de(solicitud.desafioId()), solicitud.desafioExpira());
    }

    // ------------------------------------------------------------------
    // Dentro de la transacción
    // ------------------------------------------------------------------

    private Resultado verificar(Usuario usuario, SolicitudDeSegundoPaso solicitud, Instant ahora) {
        SegundoPaso segundoPaso = segundoPasos.buscarDe(usuario.id())
                .orElseThrow(SegundoPasoNoConfigurado::new);
        // Mientras dure el bloqueo ni el código correcto sirve.
        segundoPaso.exigirNoBloqueado(ahora);

        boolean conRecuperacion = hayTexto(solicitud.codigoDeRecuperacion());
        boolean conCodigo = hayTexto(solicitud.codigo());
        if (conRecuperacion == conCodigo) {
            // O los dos o ninguno: es un error de quien llama, no un intento de adivinar.
            throw new CodigoInvalido();
        }

        boolean estabaPendiente = !segundoPaso.estaActivo();
        Coincidencia coincidencia = conRecuperacion
                ? comprobarRecuperacion(usuario, segundoPaso, solicitud.codigoDeRecuperacion(), ahora)
                : comprobarCodigo(usuario, segundoPaso, solicitud.codigo(), ahora);

        if (coincidencia.via().isEmpty()) {
            return rechazar(usuario, segundoPaso, ahora);
        }
        ViaDelSegundoPaso via = coincidencia.via().orElseThrow();
        segundoPaso.registrarExito(ahora);
        segundoPasos.guardar(segundoPaso);

        SesionIniciada sesion = abrirSesion(usuario, solicitud, via, ahora);
        String accion = switch (via) {
            case RECUPERACION -> AuditoriaDelSegundoPaso.RECUPERACION_USADA;
            case APP, CORREO -> estabaPendiente
                    ? AuditoriaDelSegundoPaso.ACTIVADO : AuditoriaDelSegundoPaso.VERIFICADO;
        };
        return new Resultado.Aceptado(sesion, accion, coincidencia.datos());
    }

    private Resultado rechazar(Usuario usuario, SegundoPaso segundoPaso, Instant ahora) {
        boolean bloqueoNuevo = segundoPaso.registrarFallo(ahora, politica);
        segundoPasos.guardar(segundoPaso);
        if (bloqueoNuevo) {
            // Segunda fila en la misma transacción: el fallo y el bloqueo quedan los dos (S24).
            auditoria.registrar(AuditoriaDelSegundoPaso.negado(AuditoriaDelSegundoPaso.BLOQUEADO,
                    usuario.id(), ahora, null, null,
                    Map.of("metodo", segundoPaso.metodo().codigo(),
                            "bloqueoSegundos", politica.bloqueo().toSeconds())));
        }
        return new Resultado.Rechazado(bloqueoNuevo, segundoPaso.metodo());
    }

    /** El código de 6 dígitos: de la app o el que se mandó por correo, según el método elegido. */
    private Coincidencia comprobarCodigo(Usuario usuario, SegundoPaso segundoPaso, String escrito,
            Instant ahora) {
        return switch (segundoPaso.metodo()) {
            case APP -> {
                byte[] secreto = cifrador.descifrar(
                        segundoPaso.secretoCifrado().orElseThrow(SegundoPasoNoConfigurado::new),
                        usuario.id().toString());
                boolean coincide = segundoPaso.aceptarCodigoDeApp(escrito.trim(), secreto, ahora, politica);
                yield coincide
                        ? Coincidencia.de(ViaDelSegundoPaso.APP, Map.of("via", ViaDelSegundoPaso.APP.codigo()))
                        : Coincidencia.ninguna();
            }
            case CORREO -> comprobarCodigoPorCorreo(usuario, escrito.trim(), ahora)
                    ? Coincidencia.de(ViaDelSegundoPaso.CORREO,
                            Map.of("via", ViaDelSegundoPaso.CORREO.codigo()))
                    : Coincidencia.ninguna();
        };
    }

    /**
     * El código vigente <strong>de esta misma persona</strong> (S18): se busca por su {@code usuarioId}, así
     * que un código pedido por otro usuario nunca se compara aquí. De un solo uso y con vigencia (S17).
     */
    private boolean comprobarCodigoPorCorreo(Usuario usuario, String escrito, Instant ahora) {
        Optional<CodigoAcceso> vigente = codigos.buscarVigente(usuario.id(), TipoCodigo.SEGUNDO_PASO);
        if (vigente.isEmpty()) {
            return false;
        }
        CodigoAcceso codigo = vigente.orElseThrow();
        boolean coincide = servicioHash.coincide(escrito, codigo.hash());
        try {
            codigo.validarCon(coincide, ahora);
            codigos.guardar(codigo);
            return true;
        } catch (CodigoInvalido | CodigoVencido | CodigoAgotado | CodigoYaUsado noSirve) {
            // El conteo de intentos del código también se conserva.
            codigos.guardar(codigo);
            return false;
        }
    }

    /** Un código de recuperación: solo si la persona eligió la app, ya la activó y le quedan sin gastar. */
    private Coincidencia comprobarRecuperacion(Usuario usuario, SegundoPaso segundoPaso, String escrito,
            Instant ahora) {
        String normalizado = CodigoDeRecuperacion.normalizar(escrito);
        if (normalizado.isEmpty() || !segundoPaso.estaActivo()
                || segundoPaso.metodo() != MetodoDeSegundoPaso.APP) {
            return Coincidencia.ninguna();
        }
        List<CodigoDeRecuperacion> sinGastar = recuperacion.sinGastar(usuario.id());
        for (CodigoDeRecuperacion candidato : sinGastar) {
            if (servicioHash.coincide(normalizado, candidato.hash())) {
                // Atómico: si otra petición lo gastó primero, este intento no entra (S13).
                if (!recuperacion.gastar(candidato.id(), ahora)) {
                    return Coincidencia.ninguna();
                }
                return Coincidencia.de(ViaDelSegundoPaso.RECUPERACION, Map.of(
                        "via", ViaDelSegundoPaso.RECUPERACION.codigo(),
                        "restantes", sinGastar.size() - 1));
            }
        }
        return Coincidencia.ninguna();
    }

    private SesionIniciada abrirSesion(Usuario usuario, SolicitudDeSegundoPaso solicitud,
            ViaDelSegundoPaso via, Instant ahora) {
        List<AsignacionDeRol> rolesVigentes = roles.vigentesDe(usuario.id(), ahora);
        boolean puedeVender = usuario.puedeVender(
                PermisosPorRol.hayRolDeNegocioVigente(rolesVigentes, ahora));
        SesionId sesionId = SesionId.generar();
        String refresco = generadorDeRefresco.generar();
        Sesion sesion = Sesion.abrir(sesionId, usuario.id(), HuellaDeToken.de(refresco),
                solicitud.dispositivo(), textoLimpio(solicitud.ip()),
                vigencias.para(solicitud.recordarme()), ahora, via);
        sesiones.guardar(sesion);
        TokenDeAcceso acceso = emisorDeTokens.emitirConSegundoPaso(
                sesionId, usuario.id(), usuario.estado(), rolesVigentes, ahora, via);
        return new SesionIniciada(acceso.valor(), acceso.expiraEn(), refresco, sesion.expiraEn(),
                sesion.id(), usuario.estado(), usuario.puedeComprar(), puedeVender,
                usuario.suspensionMotivo());
    }

    // ------------------------------------------------------------------
    // Ayudas
    // ------------------------------------------------------------------

    private Optional<Usuario> cuentaElegible(SolicitudDeSegundoPaso solicitud, Instant ahora) {
        if (!habilitado) {
            return Optional.empty();
        }
        Optional<Usuario> encontrado = usuarios.buscarPorId(solicitud.usuarioId());
        if (encontrado.isEmpty()) {
            return Optional.empty();
        }
        Usuario usuario = encontrado.orElseThrow();
        if (!usuario.puedeEntrar()
                || !SegundoPasoObligatorio.aplicaA(roles.vigentesDe(usuario.id(), ahora), ahora)) {
            return Optional.empty();
        }
        return encontrado;
    }

    private static EventoDeAuditoria eventoDe(Resultado resultado, Usuario usuario,
            SolicitudDeSegundoPaso solicitud, Instant ahora) {
        return switch (resultado) {
            case Resultado.Aceptado aceptado -> AuditoriaDelSegundoPaso.ok(aceptado.accion(),
                    usuario.id(), ahora, solicitud.ip(), solicitud.userAgent(), aceptado.datos());
            case Resultado.Rechazado rechazado -> AuditoriaDelSegundoPaso.negado(
                    AuditoriaDelSegundoPaso.FALLIDO, usuario.id(), ahora, solicitud.ip(),
                    solicitud.userAgent(), Map.of(
                            "metodo", rechazado.metodo().codigo(),
                            "bloqueado", rechazado.bloqueoNuevo()));
        };
    }

    private static boolean hayTexto(String texto) {
        return texto != null && !texto.isBlank();
    }

    private static String textoLimpio(String texto) {
        return texto == null ? "" : texto.trim();
    }

    /** Qué pasó con el código: si coincidió, con qué vía y qué datos dejar en auditoría. */
    private record Coincidencia(Optional<ViaDelSegundoPaso> via, Map<String, Object> datos) {

        static Coincidencia de(ViaDelSegundoPaso via, Map<String, Object> datos) {
            return new Coincidencia(Optional.of(via), datos);
        }

        static Coincidencia ninguna() {
            return new Coincidencia(Optional.empty(), Map.of());
        }
    }

    /** Cómo termina la transacción: entra con una sesión, o se rechaza dejando la cuenta de intentos. */
    private sealed interface Resultado {

        record Aceptado(SesionIniciada sesion, String accion, Map<String, Object> datos)
                implements Resultado {
        }

        record Rechazado(boolean bloqueoNuevo, MetodoDeSegundoPaso metodo) implements Resultado {
        }
    }
}
