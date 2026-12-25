package mx.rutaluvianos.catalogo.application.port.salida;

import mx.rutaluvianos.catalogo.application.dto.ImagenRecompuesta;

/**
 * Puerto de salida que recompone una foto: la decodifica, la reduce a los tres tamaños y la vuelve a codificar en WebP, sin ningún
 * metadato (EXIF, GPS). No confía en nada de lo que traiga el archivo (docs/90 F3, F7, F8, F9, F10).
 */
public interface ProcesadorDeImagenes {

    /**
     * @throws mx.rutaluvianos.catalogo.domain.error.FormatoDeImagenNoSoportado si los bytes no son JPG, PNG ni WebP (415)
     * @throws mx.rutaluvianos.catalogo.domain.error.ImagenDemasiadoGrande       si pesa o mide más de lo permitido (413), antes de decodificar
     * @throws mx.rutaluvianos.catalogo.domain.error.ImagenInvalida              si está vacía, truncada o corrupta (400)
     * @throws mx.rutaluvianos.catalogo.application.soporte.ProcesadorSaturado    si no hay capacidad para decodificar en este momento
     */
    ImagenRecompuesta recomponer(byte[] entrada);
}
