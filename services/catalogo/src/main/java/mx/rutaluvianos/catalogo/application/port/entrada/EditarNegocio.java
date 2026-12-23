package mx.rutaluvianos.catalogo.application.port.entrada;

import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.DatosDeNegocio;
import mx.rutaluvianos.catalogo.domain.modelo.Negocio;

/** Editar los datos del negocio (docs/84 §5.2; docs/87 N5, N6, N18, 🟡 2). */
public interface EditarNegocio {

    /**
     * @param versionEsperada la versión que la persona vio; {@code null} si no la manda
     * @throws mx.rutaluvianos.catalogo.domain.error.SinPermiso            no es la persona dueña (403, igual exista o no)
     * @throws mx.rutaluvianos.catalogo.domain.error.NegocioNoEditable     está en revisión o suspendido (409)
     * @throws mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada otra persona lo cambió antes (409)
     */
    Negocio ejecutar(ContextoDeLlamada contexto, UUID negocioId, DatosDeNegocio cambios, Long versionEsperada);
}
