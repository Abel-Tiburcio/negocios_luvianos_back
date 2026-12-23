package mx.rutaluvianos.catalogo.domain.modelo;

import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.valor.CambiosDeNegocio;
import mx.rutaluvianos.catalogo.domain.valor.DireccionDelLocal;
import mx.rutaluvianos.catalogo.domain.valor.Horario;
import mx.rutaluvianos.catalogo.domain.valor.Pin;

/**
 * El local del negocio (docs/84 §3): domicilio con pin, zona (suelta hasta que exista `envios`) y horario. Se guarda
 * a medias: sin domicilio, {@code direccion} y {@code pin} son nulos los dos. Una por negocio en este paso. Inmutable.
 */
public record Sucursal(UUID id, DireccionDelLocal direccion, Pin pin, UUID zonaId, Horario horario) {

    public Sucursal {
        Objects.requireNonNull(id, "La sucursal necesita identificador");
        if ((direccion == null) != (pin == null)) {
            throw new IllegalArgumentException("La direccion y el pin van juntos");
        }
    }

    /** Una sucursal vacía (sin domicilio ni horario). */
    public static Sucursal vacia(UUID id) {
        return new Sucursal(id, null, null, null, null);
    }

    public boolean tieneDomicilio() {
        return direccion != null;
    }

    /** Esta sucursal con lo que trae {@code cambios}; lo que no trae se queda. */
    public Sucursal conCambios(CambiosDeNegocio cambios) {
        return new Sucursal(id,
                cambios.direccion() == null ? direccion : cambios.direccion(),
                cambios.pin() == null ? pin : cambios.pin(),
                cambios.zonaId() == null ? zonaId : cambios.zonaId(),
                cambios.horario() == null ? horario : cambios.horario());
    }
}
