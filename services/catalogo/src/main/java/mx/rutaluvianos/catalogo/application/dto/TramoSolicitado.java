package mx.rutaluvianos.catalogo.application.dto;

/** Un tramo del horario tal como llegó (texto): {@code LUNES}, {@code 08:00}, {@code 20:00}. El dominio lo valida. */
public record TramoSolicitado(String dia, String abre, String cierra) {
}
