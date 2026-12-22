package mx.rutaluvianos.identidad.application.port.entrada;

import mx.rutaluvianos.identidad.application.dto.CodigoEnviado;
import mx.rutaluvianos.identidad.application.dto.ConfiguracionDeApp;
import mx.rutaluvianos.identidad.application.dto.ContextoDeSegundoPaso;

/**
 * Configurar el segundo paso con el acceso intermedio (docs/83 S4, S5, S16, S19, S20; docs/52 §2).
 *
 * <p>Solo lo puede hacer quien <strong>todavía no lo tiene activo</strong>: con el segundo paso ya
 * activo, volver a configurarlo con solo la contraseña sería el atajo para saltárselo.</p>
 */
public interface ConfigurarSegundoPaso {

    /**
     * Elige la app autenticadora: crea el secreto y los códigos de recuperación y los entrega UNA vez.
     * Queda PENDIENTE hasta que la persona escriba un código bueno (S7).
     *
     * @throws mx.rutaluvianos.identidad.domain.error.SegundoPasoYaConfigurado si ya está activo
     */
    ConfiguracionDeApp configurarApp(ContextoDeSegundoPaso contexto);

    /**
     * Elige el correo como método y manda el primer código (S16).
     *
     * @throws mx.rutaluvianos.identidad.domain.error.DemasiadosEnvios si ya se mandó uno hace menos del
     *         mínimo configurado (S19)
     */
    CodigoEnviado elegirCorreo(ContextoDeSegundoPaso contexto);

    /**
     * Manda otro código por correo. La respuesta es la misma exista o no la cuenta (S20) y, si la
     * cuenta existe, se rechaza si se pidió antes del mínimo configurado (S19).
     */
    CodigoEnviado reenviarCodigoPorCorreo(ContextoDeSegundoPaso contexto);
}
