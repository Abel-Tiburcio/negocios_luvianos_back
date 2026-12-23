package mx.rutaluvianos.catalogo.application.port.salida;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Puerto de salida para agrupar escrituras en <strong>una sola</strong> operación (todo o nada) y,
 * cuando se necesita, <strong>fijar el negocio activo</strong> para el aislamiento (RLS).
 *
 * <p>{@link #ejecutarEnNegocio} abre la transacción y, antes de correr el trabajo, le dice a la base
 * cuál es el negocio activo <em>solo para esa transacción</em>. Al terminar (bien o mal) el valor
 * desaparece: no puede quedarse pegado a la conexión y filtrarse a la petición siguiente. Dentro del
 * trabajo, la base ya solo deja ver y escribir filas de ese negocio, aunque una consulta olvide
 * filtrar.</p>
 *
 * <p>El dominio no conoce este puerto; lo implementa {@code adapter/out/transaccion} con Spring. En las
 * pruebas del núcleo lo implementa un doble que solo ejecuta el bloque.</p>
 */
public interface Transaccion {

    /**
     * Ejecuta {@code trabajo} de forma atómica, sin negocio activo (nada de las tablas de negocio se ve).
     *
     * @throws RuntimeException si {@code trabajo} falla: se revierte y la excepción se propaga tal cual
     */
    <T> T ejecutar(Supplier<T> trabajo);

    /**
     * Ejecuta {@code trabajo} de forma atómica con {@code negocioId} como negocio activo de la base.
     *
     * @throws RuntimeException si {@code trabajo} falla: se revierte y la excepción se propaga tal cual
     */
    <T> T ejecutarEnNegocio(UUID negocioId, Supplier<T> trabajo);
}
