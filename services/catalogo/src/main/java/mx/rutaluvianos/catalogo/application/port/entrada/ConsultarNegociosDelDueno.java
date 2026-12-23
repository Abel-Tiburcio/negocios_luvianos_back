package mx.rutaluvianos.catalogo.application.port.entrada;

import java.util.List;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.ResumenDeNegocio;
import mx.rutaluvianos.catalogo.domain.modelo.Negocio;

/** Lo que la persona dueña ve de lo suyo: la solicitud de un negocio y la lista de sus negocios (docs/87 N6, N22). */
public interface ConsultarNegociosDelDueno {

    /** @throws mx.rutaluvianos.catalogo.domain.error.SinPermiso no es la persona dueña (403, igual exista o no) */
    Negocio solicitud(ContextoDeLlamada contexto, UUID negocioId);

    /** Solo los negocios de quien llama. */
    List<ResumenDeNegocio> listar(ContextoDeLlamada contexto);
}
