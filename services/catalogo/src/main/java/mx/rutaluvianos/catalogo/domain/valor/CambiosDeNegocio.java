package mx.rutaluvianos.catalogo.domain.valor;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;

/**
 * Lo que la persona dueña manda al crear o editar su negocio, ya validado. Todo es opcional: un campo en {@code null}
 * es «no lo cambies» (por eso no se puede dejar un dato obligatorio vacío). El estado, el dueño, el motivo de rechazo y
 * el identificador <strong>no están aquí a propósito</strong>: ninguna petición los puede fijar (docs/87 N28).
 *
 * <p>El domicilio viaja entero o no viaja: dirección y pin juntos. {@code descripcion} en blanco significa «bórrala».</p>
 */
public record CambiosDeNegocio(
        NombreDeNegocio nombre,
        String descripcion,
        Telefono telefono,
        UUID categoriaPrincipalId,
        UUID municipioId,
        DireccionDelLocal direccion,
        Pin pin,
        UUID zonaId,
        Horario horario) {

    /** Largo máximo de la descripción, igual al CHECK de la base. */
    public static final int LARGO_MAXIMO_DESCRIPCION = 2000;

    public CambiosDeNegocio {
        if ((direccion == null) != (pin == null)) {
            throw new SolicitudDeCatalogoInvalida("El domicilio necesita la dirección y el pin juntos");
        }
    }

    /** Valida cada dato crudo; cualquier error es un 400 que no repite lo recibido. */
    public static CambiosDeNegocio de(String nombre, String descripcion, String telefono, UUID categoriaPrincipalId,
            UUID municipioId, String direccion, BigDecimal lat, BigDecimal lng, UUID zonaId, List<TramoDeHorario> tramos) {
        boolean hayPin = lat != null || lng != null;
        if ((direccion != null) != hayPin) {
            throw new SolicitudDeCatalogoInvalida("El domicilio necesita la dirección y el pin juntos");
        }
        return new CambiosDeNegocio(
                nombre == null ? null : NombreDeNegocio.de(nombre),
                descripcionValida(descripcion),
                telefono == null ? null : Telefono.de(telefono),
                categoriaPrincipalId,
                municipioId,
                direccion == null ? null : DireccionDelLocal.de(direccion),
                hayPin ? Pin.de(lat, lng) : null,
                zonaId,
                tramos == null ? null : new Horario(tramos));
    }

    private static String descripcionValida(String descripcion) {
        if (descripcion == null) {
            return null;
        }
        if (TextoSeguro.tieneCaracteresRaros(descripcion, true)) {
            throw new SolicitudDeCatalogoInvalida("La descripción trae caracteres que no se aceptan");
        }
        String limpia = descripcion.strip();
        if (limpia.codePointCount(0, limpia.length()) > LARGO_MAXIMO_DESCRIPCION) {
            throw new SolicitudDeCatalogoInvalida(
                    "La descripción no puede pasar de %d caracteres".formatted(LARGO_MAXIMO_DESCRIPCION));
        }
        return limpia;
    }

    /** {@code true} si no trae ningún cambio. */
    public boolean estaVacio() {
        return nombre == null && descripcion == null && telefono == null && categoriaPrincipalId == null
                && municipioId == null && direccion == null && zonaId == null && horario == null;
    }
}
