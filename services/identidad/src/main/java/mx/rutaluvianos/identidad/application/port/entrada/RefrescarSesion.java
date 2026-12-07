package mx.rutaluvianos.identidad.application.port.entrada;

import mx.rutaluvianos.identidad.application.dto.SesionRefrescada;

/**
 * Caso de uso de entrada CU-07: renovar el acceso con el refresco (docs/71 §2.2, entrega 7b-2).
 *
 * <p><strong>Nace como interfaz</strong> (decision 173): la implementacion es
 * {@code ServicioRefrescarSesion}. El controlador solo entrega el token de refresco en claro; el
 * resto —buscar la fila por su hash, detectar reuso, rotar, emitir el JWT— lo decide el caso de
 * uso.</p>
 *
 * <p>Reglas del contrato (docs/71 §2.2):</p>
 * <ul>
 *   <li>refresco inexistente, vencido o revocado → {@code SesionInvalida} (401 SESION_INVALIDA);</li>
 *   <li>refresco ya rotado (reuso) → {@code SesionInvalida} <strong>y se revoca la familia</strong>;</li>
 *   <li>cuenta bloqueada → {@code CuentaBloqueada} (403); cuenta de baja → 401 SESION_INVALIDA.</li>
 * </ul>
 */
public interface RefrescarSesion {

    /**
     * Rota el refresco y entrega un acceso nuevo.
     *
     * @param tokenDeRefresco el valor en claro que guardo el cliente; nunca se registra
     * @throws mx.rutaluvianos.identidad.domain.error.SesionInvalida si no sirve o si hay reuso
     * @throws mx.rutaluvianos.identidad.domain.error.CuentaBloqueada si la cuenta esta bloqueada
     */
    SesionRefrescada ejecutar(String tokenDeRefresco);
}
