package mx.rutaluvianos.catalogo.application.port.salida;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.FichaPublicaDeNegocio;
import mx.rutaluvianos.catalogo.application.dto.ResumenDeNegocio;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeNegocio;
import mx.rutaluvianos.catalogo.domain.modelo.Negocio;

/**
 * Puerto de salida de los negocios. Cada método exige la transacción que le toca (la base decide qué filas se ven):
 * la del negocio activo ({@code buscar}, {@code guardar*}, {@code existe}), la de la persona dueña ({@code listarDelDueno}),
 * la del admin ({@code listarParaAdmin}) o cualquiera sin contexto ({@code buscarFichaPublica}, que solo ve los ACTIVO).
 */
public interface RepositorioNegocios {

    /** {@code true} si el negocio existe y es el negocio activo de la transacción. */
    boolean existe(UUID negocioId);

    /** El negocio con su sucursal (dos consultas); vacío si la base no lo deja ver. */
    Optional<Negocio> buscar(UUID negocioId);

    /**
     * Como {@link #buscar} pero toma el candado de la fila del negocio hasta el fin de la transacción: serializa lo que cuenta
     * productos o unidades contra el límite del plan (dos altas a la vez no pasan las dos por el último lugar).
     */
    Optional<Negocio> buscarBloqueando(UUID negocioId);

    /** Guarda un negocio nuevo con su sucursal si la trae (siempre {@code BORRADOR}; el negocio activo es este). */
    void guardarNuevo(Negocio negocio);

    /**
     * Guarda los cambios (negocio y sucursal) y devuelve el negocio como quedó, con su versión nueva.
     *
     * @throws mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada si otra persona lo cambió a la vez
     */
    Negocio guardarCambios(Negocio negocio);

    /** Los negocios de esa persona, del más nuevo al más viejo, hasta {@code maximo}. */
    List<ResumenDeNegocio> listarDelDueno(UUID usuarioId, int maximo);

    /** Los negocios (con su sucursal, en 2 consultas) del más nuevo al más viejo; {@code estado} {@code null} = todos. */
    List<Negocio> listarParaAdmin(EstadoDeNegocio estado, int maximo);

    /** Solo los datos públicos de un negocio {@code ACTIVO}; el teléfono y el dueño nunca se leen. */
    Optional<FichaPublicaDeNegocio> buscarFichaPublica(UUID negocioId);
}
