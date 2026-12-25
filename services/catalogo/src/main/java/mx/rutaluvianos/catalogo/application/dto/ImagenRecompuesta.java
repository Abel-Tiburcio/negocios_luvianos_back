package mx.rutaluvianos.catalogo.application.dto;

import java.util.Map;
import java.util.Objects;

import mx.rutaluvianos.catalogo.domain.estado.TamanoDeImagen;

/** Los tres WebP de una foto ya recompuesta: uno por tamaño, sin metadatos. */
public record ImagenRecompuesta(Map<TamanoDeImagen, byte[]> archivos) {

    public ImagenRecompuesta {
        Objects.requireNonNull(archivos, "Faltan los archivos de la foto");
        archivos = Map.copyOf(archivos);
        for (TamanoDeImagen tamano : TamanoDeImagen.values()) {
            if (archivos.get(tamano) == null || archivos.get(tamano).length == 0) {
                throw new IllegalArgumentException("Falta un tamaño de la foto");
            }
        }
    }

    public byte[] de(TamanoDeImagen tamano) {
        return archivos.get(tamano);
    }
}
