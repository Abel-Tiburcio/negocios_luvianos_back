package mx.rutaluvianos.identidad.application.caso;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import mx.rutaluvianos.identidad.application.dto.DesafioDeSegundoPaso;
import mx.rutaluvianos.identidad.application.dto.PasoPendiente;
import mx.rutaluvianos.identidad.application.dto.TokenDeAcceso;
import mx.rutaluvianos.identidad.application.port.entrada.PrepararDesafioDeSegundoPaso;
import mx.rutaluvianos.identidad.application.port.salida.EmisorDeTokens;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioSegundoPaso;
import mx.rutaluvianos.identidad.application.soporte.AuditoriaDelSegundoPaso;
import mx.rutaluvianos.identidad.application.soporte.CodigosDeSegundoPasoPorCorreo;
import mx.rutaluvianos.identidad.application.soporte.OperacionAuditada;
import mx.rutaluvianos.identidad.domain.estado.MetodoDeSegundoPaso;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.modelo.SegundoPaso;
import mx.rutaluvianos.identidad.domain.modelo.Usuario;
import mx.rutaluvianos.identidad.domain.politica.SegundoPasoObligatorio;

/**
 * Prepara el desafío del segundo paso cuando la contraseña ya fue correcta (docs/83 S1, S2, S4, S16).
 *
 * <ul>
 *   <li>Sin rol que lo exija (o con el segundo paso deshabilitado en el despliegue) no hay desafío: la
 *       persona entra como siempre (S2).</li>
 *   <li>Con el segundo paso bloqueado por intentos, ni se emite el acceso intermedio (decisión 256).</li>
 *   <li>Sin método activo, el desafío es «configurar» y nada más (S4).</li>
 *   <li>Con el correo como método activo, se manda el código en este momento (S16), salvo que ya se
 *       haya mandado uno hace menos del mínimo (S19): ese sigue sirviendo.</li>
 * </ul>
 */
public final class ServicioPrepararDesafioDeSegundoPaso implements PrepararDesafioDeSegundoPaso {

    private final boolean habilitado;
    private final RepositorioSegundoPaso segundoPasos;
    private final EmisorDeTokens emisorDeTokens;
    private final CodigosDeSegundoPasoPorCorreo codigosPorCorreo;
    private final OperacionAuditada auditada;

    public ServicioPrepararDesafioDeSegundoPaso(boolean habilitado,
            RepositorioSegundoPaso segundoPasos,
            EmisorDeTokens emisorDeTokens,
            CodigosDeSegundoPasoPorCorreo codigosPorCorreo,
            OperacionAuditada auditada) {
        this.habilitado = habilitado;
        this.segundoPasos = Objects.requireNonNull(segundoPasos, "El repositorio es obligatorio");
        this.emisorDeTokens = Objects.requireNonNull(emisorDeTokens, "El emisor de tokens es obligatorio");
        this.codigosPorCorreo = Objects.requireNonNull(codigosPorCorreo,
                "Los códigos por correo son obligatorios");
        this.auditada = Objects.requireNonNull(auditada, "La operación auditada es obligatoria");
    }

    @Override
    public Optional<DesafioDeSegundoPaso> preparar(Usuario usuario, List<AsignacionDeRol> rolesVigentes,
            boolean recordarme, String dispositivo, String ip, Instant ahora) {
        Objects.requireNonNull(usuario, "El usuario es obligatorio");
        Objects.requireNonNull(ahora, "La fecha es obligatoria");
        if (!habilitado || !SegundoPasoObligatorio.aplicaA(rolesVigentes, ahora)) {
            return Optional.empty();
        }
        Optional<SegundoPaso> guardado = segundoPasos.buscarDe(usuario.id());
        guardado.ifPresent(segundoPaso -> segundoPaso.exigirNoBloqueado(ahora));

        Optional<SegundoPaso> activo = guardado.filter(SegundoPaso::estaActivo);
        PasoPendiente pendiente = activo.isPresent() ? PasoPendiente.VERIFICAR : PasoPendiente.CONFIGURAR;
        Optional<MetodoDeSegundoPaso> metodo = activo.map(SegundoPaso::metodo);

        if (metodo.filter(MetodoDeSegundoPaso.CORREO::equals).isPresent()
                && codigosPorCorreo.puedeEnviar(usuario.id(), ahora)) {
            mandarCodigo(usuario, ip, ahora);
        }
        TokenDeAcceso intermedio = emisorDeTokens.emitirIntermedio(
                usuario.id(), recordarme, dispositivo, ahora);
        return Optional.of(new DesafioDeSegundoPaso(intermedio, pendiente, metodo));
    }

    private void mandarCodigo(Usuario usuario, String ip, Instant ahora) {
        String codigo = auditada.ejecutar(
                () -> codigosPorCorreo.crear(usuario.id(), ahora),
                creado -> AuditoriaDelSegundoPaso.ok(AuditoriaDelSegundoPaso.CODIGO_ENVIADO,
                        usuario.id(), ahora, ip, null, Map.of("metodo", MetodoDeSegundoPaso.CORREO.codigo())),
                rechazo -> AuditoriaDelSegundoPaso.negado(AuditoriaDelSegundoPaso.CODIGO_ENVIADO,
                        usuario.id(), ahora, ip, null, Map.of("metodo", MetodoDeSegundoPaso.CORREO.codigo())));
        // Fuera de la transacción: un correo no se deshace.
        codigosPorCorreo.enviar(usuario.correo(), codigo);
    }
}
