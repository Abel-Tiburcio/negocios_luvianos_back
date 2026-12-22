package mx.rutaluvianos.identidad.application.dobles;

import mx.rutaluvianos.identidad.application.port.salida.GeneradorDeContrasenaTemporal;

/** Doble de {@link GeneradorDeContrasenaTemporal}: siempre la misma contraseña, para poder buscarla. */
public final class GeneradorDeContrasenaTemporalFijo implements GeneradorDeContrasenaTemporal {

    public static final String CONTRASENA = "Zx7Kq-9mWvT-hP4dR-sB2nC-Lf8yE";

    @Override
    public String generar() {
        return CONTRASENA;
    }
}
