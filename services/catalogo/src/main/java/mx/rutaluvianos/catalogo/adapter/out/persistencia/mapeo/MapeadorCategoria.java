package mx.rutaluvianos.catalogo.adapter.out.persistencia.mapeo;

import java.time.temporal.ChronoUnit;

import mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.CategoriaFila;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeApertura;
import mx.rutaluvianos.catalogo.domain.modelo.Categoria;
import mx.rutaluvianos.catalogo.domain.valor.NombreDeCatalogo;

/** De la fila a la categoría del dominio y de vuelta. */
public class MapeadorCategoria {

    public Categoria aDominio(CategoriaFila fila) {
        return new Categoria(fila.getId(), fila.getPadreId(), NombreDeCatalogo.de(fila.getNombre()),
                EstadoDeApertura.valueOf(fila.getEstadoApertura()), fila.getVersion(), fila.getCreadoEn(),
                fila.getActualizadoEn());
    }

    /**
     * Una fila nueva. La versión se deja en {@code null} a propósito: con un identificador asignado y una versión ya
     * puesta, Hibernate cree que la fila existe y se niega a insertarla; la primera versión (0) la pone él.
     */
    public CategoriaFila aFilaNueva(Categoria categoria) {
        CategoriaFila fila = new CategoriaFila();
        fila.setId(categoria.id());
        fila.setPadreId(categoria.padreId());
        fila.setCreadoEn(micros(categoria.creadoEn()));
        copiarCambiable(categoria, fila);
        return fila;
    }

    /** Pasa a una fila ya cargada lo que se puede cambiar. */
    public void copiarCambiable(Categoria categoria, CategoriaFila fila) {
        fila.setNombre(categoria.nombre().texto());
        fila.setNombreNormalizado(categoria.nombre().normalizado());
        fila.setEstadoApertura(categoria.estado().name());
        fila.setActualizadoEn(micros(categoria.actualizadoEn()));
    }

    private static java.time.Instant micros(java.time.Instant instante) {
        return instante.truncatedTo(ChronoUnit.MICROS);
    }
}
