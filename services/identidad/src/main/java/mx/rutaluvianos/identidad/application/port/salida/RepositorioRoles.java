package mx.rutaluvianos.identidad.application.port.salida;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.valor.AsignacionDeRolId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Puerto de salida de los roles (docs/69 §4 y §6): guardar, buscar y revocar asignaciones.
 *
 * <p>Cinco métodos, ni uno más: cada uno existe porque un caso de uso lo necesita, y cada uno tiene
 * <strong>una</strong> pregunta clara detrás (decisión 180, la misma regla que se aplicó a
 * {@link RepositorioUsuarios}). Si aparece la necesidad de «traer todo y filtrar en memoria», lo que
 * falta es un método con su consulta, no un {@code findAll}.</p>
 *
 * <p>El dominio no sabe que este puerto existe y el puerto no expone nada de JPA ni de SQL: solo
 * recibe y devuelve objetos del núcleo.</p>
 */
public interface RepositorioRoles {

    /** Inserta la asignación o actualiza la que ya existe con ese id (revocar es un {@code UPDATE}). */
    void guardar(AsignacionDeRol asignacion);

    Optional<AsignacionDeRol> buscarPorId(AsignacionDeRolId id);

    /**
     * Las asignaciones que <strong>conceden permisos</strong> en el instante dado: {@code ACTIVO}, ya
     * empezadas y no vencidas. Es la consulta de cada petición (docs/69 §1) y la que alimenta
     * {@code puedeVender}.
     */
    List<AsignacionDeRol> vigentesDe(UsuarioId usuarioId, Instant ahora);

    /** Quién manda en un negocio y desde cuándo (docs/69 §7: {@code GET /v1/negocios/{id}/roles}). */
    List<AsignacionDeRol> deUnNegocio(UUID negocioId, Instant ahora);

    /**
     * Revoca <strong>todas</strong> las asignaciones vigentes de la persona y devuelve cuántas cerró.
     *
     * <p>Es la regla 8 del §6 de docs/69: al dar de baja a alguien sus roles se revocan
     * <strong>en la misma transacción</strong>, no en una tarea que corre después. Devuelve la cuenta
     * para que el caso de uso pueda comprobar que hizo algo antes de publicar el evento.</p>
     */
    int revocarTodasDe(UsuarioId usuarioId, Instant ahora);
}
