package mx.rutaluvianos.identidad.application.dto;

import mx.rutaluvianos.identidad.application.soporte.Enmascarador;

/**
 * Lo que teclea quien corre el comando del primer admin (docs/52 §2, paso 4): correo, nombre,
 * apellidos y telefono. Son textos sin validar a proposito: los objetos de valor del dominio (los
 * mismos del registro normal) deciden si sirven.
 *
 * <p>En un log no se imprime el nombre y el correo y el telefono van enmascarados (docs/50 §14).</p>
 */
public record SolicitudDePrimerAdmin(String nombre, String apellidos, String correo, String telefono) {

    @Override
    public String toString() {
        return "SolicitudDePrimerAdmin[correo=%s, telefono=%s]"
                .formatted(Enmascarador.correo(correo), Enmascarador.telefono(telefono));
    }
}
