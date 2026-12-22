package mx.rutaluvianos.catalogo.adapter.out.persistencia.mapeo;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.AtributoCategoriaFila;
import mx.rutaluvianos.catalogo.domain.estado.NivelDeAtributo;
import mx.rutaluvianos.catalogo.domain.modelo.AtributoDeCategoria;
import mx.rutaluvianos.catalogo.domain.valor.NombreDeCatalogo;

/** De la fila al atributo del dominio y de vuelta. */
public class MapeadorAtributoDeCategoria {

    public AtributoDeCategoria aDominio(AtributoCategoriaFila fila) {
        return new AtributoDeCategoria(fila.getId(), fila.getCategoriaId(), NombreDeCatalogo.de(fila.getNombre()),
                NivelDeAtributo.valueOf(fila.getNivel()), fila.isObligatorio(), fila.isVisibleEnFiltro(),
                fila.getVersion(), fila.getCreadoEn(), fila.getActualizadoEn());
    }

    /** Una fila nueva; la versión queda en {@code null} (ver {@link MapeadorCategoria#aFilaNueva}). */
    public AtributoCategoriaFila aFilaNueva(AtributoDeCategoria atributo) {
        AtributoCategoriaFila fila = new AtributoCategoriaFila();
        fila.setId(atributo.id());
        fila.setCategoriaId(atributo.categoriaId());
        fila.setNivel(atributo.nivel().name());
        fila.setCreadoEn(micros(atributo.creadoEn()));
        copiarCambiable(atributo, fila);
        return fila;
    }

    public void copiarCambiable(AtributoDeCategoria atributo, AtributoCategoriaFila fila) {
        fila.setNombre(atributo.nombre().texto());
        fila.setNombreNormalizado(atributo.nombre().normalizado());
        fila.setObligatorio(atributo.obligatorio());
        fila.setVisibleEnFiltro(atributo.visibleEnFiltro());
        fila.setActualizadoEn(micros(atributo.actualizadoEn()));
    }

    private static Instant micros(Instant instante) {
        return instante.truncatedTo(ChronoUnit.MICROS);
    }
}
