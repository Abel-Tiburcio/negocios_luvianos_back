package mx.rutaluvianos.catalogo.application.dto;

/** Lo que hizo una pasada de la caducidad: cuántas reservas liberó y a cuántas no pudo procesar (se reintentan en la siguiente). */
public record ResumenDeCaducidad(int caducadas, int fallidas) {
}
