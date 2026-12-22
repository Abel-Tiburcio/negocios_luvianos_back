package mx.rutaluvianos.identidad.application.dobles;

import java.util.List;

import mx.rutaluvianos.identidad.application.port.salida.ControlDelPrimerAdmin;

/** Doble de {@link ControlDelPrimerAdmin}: anota en una bitacora compartida en que orden lo llamaron. */
public final class ControlDelPrimerAdminFalso implements ControlDelPrimerAdmin {

    private final List<String> bitacora;
    public boolean hayAdmin;

    public ControlDelPrimerAdminFalso(List<String> bitacora) {
        this.bitacora = bitacora;
    }

    @Override
    public void tomarCandado() {
        bitacora.add("candado");
    }

    @Override
    public boolean existeAdmin() {
        bitacora.add("existeAdmin");
        return hayAdmin;
    }
}
