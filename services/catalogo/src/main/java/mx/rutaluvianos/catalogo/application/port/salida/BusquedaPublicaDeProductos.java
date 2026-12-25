package mx.rutaluvianos.catalogo.application.port.salida;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.PaginaDeProductos;
import mx.rutaluvianos.catalogo.domain.valor.ConsultaDeBusqueda;

/**
 * Puerto de lectura de la búsqueda pública. Exige la transacción pública ya abierta ({@link TransaccionPublica}): sin ella la base
 * no deja ver ningún producto. Solo lee; nunca escribe.
 */
public interface BusquedaPublicaDeProductos {

    /** De esos ids, los que son atributos marcados para filtrar ({@code visible_en_filtro}); los demás (o inexistentes) no vuelven. */
    Set<UUID> atributosFiltrables(Collection<UUID> atributoIds);

    /**
     * Una página de tarjetas y el total, de UNA sola lectura (una sola sentencia: lo que se cuenta es lo que se ordena).
     *
     * @throws mx.rutaluvianos.catalogo.application.soporte.BusquedaNoDisponible si la base falla; sin SQL ni valores en el error
     */
    PaginaDeProductos buscar(ConsultaDeBusqueda consulta);
}
