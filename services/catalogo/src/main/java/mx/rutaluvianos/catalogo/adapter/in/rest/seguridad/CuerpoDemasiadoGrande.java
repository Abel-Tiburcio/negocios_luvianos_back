package mx.rutaluvianos.catalogo.adapter.in.rest.seguridad;

import java.io.IOException;

/** El cuerpo de la petición pasó el tope configurado mientras se leía (llegó sin {@code Content-Length}). */
public class CuerpoDemasiadoGrande extends IOException {

    private static final long serialVersionUID = 1L;

    public CuerpoDemasiadoGrande() {
        super("El cuerpo de la peticion pasa el maximo permitido");
    }
}
