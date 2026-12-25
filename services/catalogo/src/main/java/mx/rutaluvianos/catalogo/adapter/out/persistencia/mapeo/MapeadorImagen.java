package mx.rutaluvianos.catalogo.adapter.out.persistencia.mapeo;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.ImagenFila;
import mx.rutaluvianos.catalogo.domain.modelo.ImagenProducto;

/** Traduce entre una foto del dominio y su fila. Una fila nueva lleva la versión en {@code null} (Hibernate decide si es nueva). */
public class MapeadorImagen {

    public ImagenFila aFilaNueva(ImagenProducto imagen) {
        ImagenFila fila = new ImagenFila();
        fila.setId(imagen.id());
        fila.setNegocioId(imagen.negocioId());
        fila.setProductoId(imagen.productoId());
        fila.setRuta200(imagen.ruta200());
        fila.setRuta600(imagen.ruta600());
        fila.setRuta1200(imagen.ruta1200());
        fila.setBytes200(imagen.bytes200());
        fila.setBytes600(imagen.bytes600());
        fila.setBytes1200(imagen.bytes1200());
        fila.setCreadoEn(micros(imagen.creadoEn()));
        fila.setOrden(imagen.orden());
        fila.setPrincipal(imagen.principal());
        fila.setActualizadoEn(micros(imagen.actualizadoEn()));
        return fila;
    }

    public ImagenProducto aDominio(ImagenFila fila) {
        return new ImagenProducto(fila.getId(), fila.getNegocioId(), fila.getProductoId(), fila.getOrden(), fila.isPrincipal(),
                fila.getRuta200(), fila.getRuta600(), fila.getRuta1200(), fila.getBytes200(), fila.getBytes600(),
                fila.getBytes1200(), fila.getVersion(), fila.getCreadoEn(), fila.getActualizadoEn());
    }

    private static Instant micros(Instant instante) {
        return instante.truncatedTo(ChronoUnit.MICROS);
    }
}
