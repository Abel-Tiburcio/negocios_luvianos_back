package mx.rutaluvianos.identidad.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Todo el estado de un {@link Usuario} tal como está guardado en la base (decision 142,
 * docs/50 seccion 15).
 *
 * <p>Existe para que {@link Usuario#reconstruir(DatosPersistidosUsuario)} no reciba 25
 * parametros posicionales: un intercambio de orden entre dos campos del mismo tipo compila
 * igual y corrompe datos en silencio. Con este record, cada dato viaja con su nombre.</p>
 *
 * <p><strong>Quien lo construye es solo el adaptador de persistencia</strong>
 * ({@code MapeadorUsuario}): el dominio valida las mismas invariantes dentro de
 * {@code reconstruir}, pero no sabe de columnas ni de SQL.</p>
 *
 * <p>El orden de los componentes sigue docs/50 seccion 15 al pie de la letra; no se reordena
 * aunque el constructor antiguo tuviera otro, porque este es el contrato publicado.</p>
 *
 * @param contrasenaHash                 hash Argon2id; {@code null} si la cuenta solo entra con codigo
 * @param calificacionInterna            {@code null} hasta tener calificaciones
 * @param fechaNacimiento                {@code null} hasta que la app la pida al comprar
 * @param correoPendiente                {@code null} si no hay cambio de correo en curso
 * @param correoPendienteVerificacionEn  {@code null} junto con {@code correoPendiente}
 * @param bloqueadoEn / bloqueoMotivo    solo para una cuenta BLOQUEADA
 * @param suspensionEn / suspensionMotivo solo para una cuenta SUSPENDIDA (decision 138)
 * @param bajaEn / bajaMotivo            obligatorios para una cuenta BAJA
 */
public record DatosPersistidosUsuario(
        UsuarioId id,
        NombrePersona nombre,
        Correo correo,
        Telefono telefono,
        String contrasenaHash,
        Instant correoVerificadoEn,
        Instant telefonoVerificadoEn,
        EstadoUsuario estado,
        NivelConfianza nivelConfianza,
        int pedidosEntregados,
        Dinero montoCompradoTotal,
        BigDecimal calificacionInterna,
        LocalDate fechaNacimiento,
        boolean aceptaMarketing,
        Instant creadoEn,
        Instant actualizadoEn,
        Instant contrasenaActualizadaEn,
        Correo correoPendiente,
        Instant correoPendienteVerificacionEn,
        Instant bloqueadoEn,
        String bloqueoMotivo,
        Instant suspensionEn,
        String suspensionMotivo,
        Instant bajaEn,
        String bajaMotivo) {
}
