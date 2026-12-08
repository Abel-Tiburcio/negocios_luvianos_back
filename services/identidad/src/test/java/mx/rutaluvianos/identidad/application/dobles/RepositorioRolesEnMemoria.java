package mx.rutaluvianos.identidad.application.dobles;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import mx.rutaluvianos.identidad.application.port.salida.RepositorioRoles;
import mx.rutaluvianos.identidad.domain.instantanea.EstadoDelRol;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.valor.AsignacionDeRolId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Doble en memoria de {@link RepositorioRoles} para las pruebas del núcleo: guarda <strong>copias</strong>
 * y filtra igual que la consulta real (estado {@code ACTIVO} y dentro de la vigencia).
 *
 * <p>La copia es lo que hace que la prueba valga: si el caso de uso cambia el agregado y olvida
 * llamar a {@code guardar}, lo guardado no cambia y la prueba lo nota, igual que con una base de
 * verdad. El índice parcial no se simula aquí: la regla 6 la comprueba el agregado y la carrera la
 * cubre PostgreSQL en las pruebas de la API.</p>
 */
public final class RepositorioRolesEnMemoria implements RepositorioRoles {

    private final Map<AsignacionDeRolId, AsignacionDeRol> porId = new LinkedHashMap<>();

    @Override
    public void guardar(AsignacionDeRol asignacion) {
        porId.put(asignacion.id(), copia(asignacion));
    }

    @Override
    public Optional<AsignacionDeRol> buscarPorId(AsignacionDeRolId id) {
        return Optional.ofNullable(porId.get(id)).map(RepositorioRolesEnMemoria::copia);
    }

    @Override
    public List<AsignacionDeRol> vigentesDe(UsuarioId usuarioId, Instant ahora) {
        return porId.values().stream()
                .filter(asignacion -> asignacion.usuarioId().equals(usuarioId))
                .filter(asignacion -> asignacion.estaVigente(ahora))
                .map(RepositorioRolesEnMemoria::copia)
                .toList();
    }

    @Override
    public List<AsignacionDeRol> deUnNegocio(UUID negocioId, Instant ahora) {
        return porId.values().stream()
                .filter(asignacion -> asignacion.negocioId()
                        .map(negocioId::equals).orElse(false))
                .filter(asignacion -> asignacion.estaVigente(ahora))
                .map(RepositorioRolesEnMemoria::copia)
                .toList();
    }

    @Override
    public int revocarTodasDe(UsuarioId usuarioId, Instant ahora) {
        List<AsignacionDeRol> vigentes = vigentesDe(usuarioId, ahora);
        for (AsignacionDeRol asignacion : vigentes) {
            asignacion.revocar(ahora);
            guardar(asignacion);
        }
        return vigentes.size();
    }

    /** No es del puerto: deja una asignación lista, como la sembraría una migración. */
    public void sembrar(AsignacionDeRol asignacion) {
        guardar(asignacion);
    }

    /** No es del puerto: mirar lo guardado desde la prueba. */
    public List<AsignacionDeRol> todas() {
        return porId.values().stream().map(RepositorioRolesEnMemoria::copia).toList();
    }

    public int cuantas() {
        return porId.size();
    }

    private static AsignacionDeRol copia(AsignacionDeRol asignacion) {
        return AsignacionDeRol.reconstruir(new EstadoDelRol(
                asignacion.id(),
                asignacion.usuarioId(),
                asignacion.negocioId().orElse(null),
                asignacion.rol(),
                asignacion.estado(),
                asignacion.desde(),
                asignacion.hasta().orElse(null),
                asignacion.asignadoPor().orElse(null),
                asignacion.creadoEn(),
                asignacion.actualizadoEn(),
                asignacion.version()));
    }
}
