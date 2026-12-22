package mx.rutaluvianos.identidad.adapter.out.persistencia.mapeo;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import mx.rutaluvianos.identidad.adapter.out.persistencia.entidad.CodigoDeRecuperacionFila;
import mx.rutaluvianos.identidad.adapter.out.persistencia.entidad.SegundoPasoFila;
import mx.rutaluvianos.identidad.domain.modelo.CodigoDeRecuperacion;
import mx.rutaluvianos.identidad.domain.modelo.SegundoPaso;
import mx.rutaluvianos.identidad.domain.valor.CodigoDeRecuperacionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/** Traduce el segundo paso y sus códigos de recuperación entre el dominio y sus filas. */
public class MapeadorSegundoPaso {

    public SegundoPaso aDominio(SegundoPasoFila fila) {
        return SegundoPaso.reconstruir(
                new UsuarioId(fila.getUsuarioId()),
                fila.getMetodo(),
                fila.getEstado(),
                fila.getSecretoCifrado(),
                fila.getUltimoPaso(),
                fila.getIntentosFallidos(),
                fila.getBloqueadoHasta(),
                fila.getCreadoEn(),
                fila.getActivadoEn(),
                fila.getActualizadoEn(),
                fila.getVersion());
    }

    public SegundoPasoFila aFila(SegundoPaso segundoPaso) {
        SegundoPasoFila fila = new SegundoPasoFila();
        fila.setUsuarioId(segundoPaso.usuarioId().valor());
        fila.setMetodo(segundoPaso.metodo());
        fila.setEstado(segundoPaso.estado());
        fila.setSecretoCifrado(segundoPaso.secretoCifrado().orElse(null));
        fila.setUltimoPaso(segundoPaso.ultimoPaso());
        fila.setIntentosFallidos((short) segundoPaso.intentosFallidos());
        fila.setBloqueadoHasta(micros(segundoPaso.bloqueadoHasta().orElse(null)));
        fila.setCreadoEn(micros(segundoPaso.creadoEn()));
        fila.setActivadoEn(micros(segundoPaso.activadoEn().orElse(null)));
        fila.setActualizadoEn(micros(segundoPaso.actualizadoEn()));
        fila.setVersion(segundoPaso.version());
        return fila;
    }

    public CodigoDeRecuperacion aDominio(CodigoDeRecuperacionFila fila) {
        return CodigoDeRecuperacion.reconstruir(
                new CodigoDeRecuperacionId(fila.getId()),
                new UsuarioId(fila.getUsuarioId()),
                fila.getHash(),
                fila.getCreadoEn(),
                fila.getUsadoEn());
    }

    public CodigoDeRecuperacionFila aFila(CodigoDeRecuperacion codigo) {
        CodigoDeRecuperacionFila fila = new CodigoDeRecuperacionFila();
        fila.setId(codigo.id().valor());
        fila.setUsuarioId(codigo.usuarioId().valor());
        fila.setHash(codigo.hash());
        fila.setCreadoEn(micros(codigo.creadoEn()));
        fila.setUsadoEn(micros(codigo.usadoEn().orElse(null)));
        return fila;
    }

    private static Instant micros(Instant instante) {
        return instante == null ? null : instante.truncatedTo(ChronoUnit.MICROS);
    }
}
