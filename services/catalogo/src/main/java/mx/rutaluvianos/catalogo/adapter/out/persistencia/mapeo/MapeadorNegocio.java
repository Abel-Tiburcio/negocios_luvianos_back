package mx.rutaluvianos.catalogo.adapter.out.persistencia.mapeo;

import java.time.Instant;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.NegocioFila;
import mx.rutaluvianos.catalogo.adapter.out.persistencia.entidad.SucursalFila;
import mx.rutaluvianos.catalogo.application.dto.ResumenDeNegocio;
import mx.rutaluvianos.catalogo.domain.estado.DiaDeLaSemana;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeNegocio;
import mx.rutaluvianos.catalogo.domain.modelo.Negocio;
import mx.rutaluvianos.catalogo.domain.modelo.Sucursal;
import mx.rutaluvianos.catalogo.domain.valor.DireccionDelLocal;
import mx.rutaluvianos.catalogo.domain.valor.Horario;
import mx.rutaluvianos.catalogo.domain.valor.NombreDeNegocio;
import mx.rutaluvianos.catalogo.domain.valor.Pin;
import mx.rutaluvianos.catalogo.domain.valor.Telefono;
import mx.rutaluvianos.catalogo.domain.valor.TramoDeHorario;

/** De las filas al negocio del dominio y de vuelta. Lo que sale de la base ya pasó por sus CHECK: se reconstruye sin revalidar. */
public class MapeadorNegocio {

    public Negocio aDominio(NegocioFila fila, SucursalFila sucursal) {
        return new Negocio(fila.getId(), fila.getUsuarioDuenoId(), new NombreDeNegocio(fila.getNombreComercial()),
                fila.getDescripcion(), fila.getLogoUrl(), fila.getTelefono() == null ? null : new Telefono(fila.getTelefono()),
                fila.getCategoriaPrincipalId(), fila.getMunicipioId(), EstadoDeNegocio.valueOf(fila.getEstado()),
                fila.getMotivoRechazo(), fila.getMotivoSuspension(), sucursal == null ? null : aDominio(sucursal),
                fila.getVersion(), fila.getCreadoEn(), fila.getActualizadoEn());
    }

    public ResumenDeNegocio aResumen(NegocioFila fila) {
        return new ResumenDeNegocio(fila.getId(), fila.getNombreComercial(), EstadoDeNegocio.valueOf(fila.getEstado()),
                fila.getMotivoRechazo(), fila.getMotivoSuspension(), fila.getVersion(), fila.getCreadoEn());
    }

    private Sucursal aDominio(SucursalFila fila) {
        return new Sucursal(fila.getId(),
                fila.getDireccion() == null ? null : new DireccionDelLocal(fila.getDireccion()),
                fila.getLat() == null ? null : new Pin(fila.getLat(), fila.getLng()),
                fila.getZonaId(),
                fila.getHorario() == null ? null : new Horario(fila.getHorario().stream().map(MapeadorNegocio::tramo).toList()));
    }

    private static TramoDeHorario tramo(Map<String, String> mapa) {
        return new TramoDeHorario(DiaDeLaSemana.valueOf(mapa.get("dia")), LocalTime.parse(mapa.get("abre")),
                LocalTime.parse(mapa.get("cierra")));
    }

    /** Una fila nueva. La versión se deja en {@code null}: con id asignado y versión puesta, Hibernate cree que ya existe. */
    public NegocioFila aFilaNueva(Negocio negocio) {
        NegocioFila fila = new NegocioFila();
        fila.setId(negocio.id());
        fila.setUsuarioDuenoId(negocio.usuarioDuenoId());
        fila.setCreadoEn(micros(negocio.creadoEn()));
        copiarCambiable(negocio, fila);
        return fila;
    }

    /** Pasa a una fila ya cargada lo que se puede cambiar. */
    public void copiarCambiable(Negocio negocio, NegocioFila fila) {
        fila.setNombreComercial(negocio.nombre().texto());
        fila.setDescripcion(negocio.descripcion());
        fila.setLogoUrl(negocio.logoUrl());
        fila.setTelefono(negocio.telefono() == null ? null : negocio.telefono().numero());
        fila.setCategoriaPrincipalId(negocio.categoriaPrincipalId());
        fila.setMunicipioId(negocio.municipioId());
        fila.setEstado(negocio.estado().name());
        fila.setMotivoRechazo(negocio.motivoRechazo());
        fila.setMotivoSuspension(negocio.motivoSuspension());
        fila.setActualizadoEn(micros(negocio.actualizadoEn()));
    }

    public SucursalFila aFilaNueva(Sucursal sucursal, java.util.UUID negocioId, Instant ahora) {
        SucursalFila fila = new SucursalFila();
        fila.setId(sucursal.id());
        fila.setNegocioId(negocioId);
        fila.setActiva(true);
        fila.setCreadoEn(micros(ahora));
        copiarCambiable(sucursal, fila, ahora);
        return fila;
    }

    public void copiarCambiable(Sucursal sucursal, SucursalFila fila, Instant ahora) {
        fila.setDireccion(sucursal.direccion() == null ? null : sucursal.direccion().texto());
        fila.setLat(sucursal.pin() == null ? null : sucursal.pin().lat());
        fila.setLng(sucursal.pin() == null ? null : sucursal.pin().lng());
        fila.setZonaId(sucursal.zonaId());
        fila.setHorario(sucursal.horario() == null ? null : horario(sucursal.horario()));
        fila.setActualizadoEn(micros(ahora));
    }

    private static List<Map<String, String>> horario(Horario horario) {
        return horario.tramos().stream().map(t -> {
            Map<String, String> mapa = new LinkedHashMap<>();
            mapa.put("dia", t.dia().name());
            mapa.put("abre", t.abre().toString());
            mapa.put("cierra", t.cierra().toString());
            return mapa;
        }).toList();
    }

    private static Instant micros(Instant instante) {
        return instante.truncatedTo(ChronoUnit.MICROS);
    }
}
