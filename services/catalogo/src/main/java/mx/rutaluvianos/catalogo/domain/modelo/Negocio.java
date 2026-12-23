package mx.rutaluvianos.catalogo.domain.modelo;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.domain.error.DatosDeNegocioIncompletos;
import mx.rutaluvianos.catalogo.domain.error.NegocioNoEditable;
import mx.rutaluvianos.catalogo.domain.error.NombreDeCatalogoInvalido;
import mx.rutaluvianos.catalogo.domain.error.TransicionDeNegocioInvalida;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeNegocio;
import mx.rutaluvianos.catalogo.domain.valor.CambiosDeNegocio;
import mx.rutaluvianos.catalogo.domain.valor.MotivoDeDecision;
import mx.rutaluvianos.catalogo.domain.valor.NombreDeNegocio;
import mx.rutaluvianos.catalogo.domain.valor.Telefono;

/**
 * Un negocio (docs/84 §3 y §4.1; docs/87). Aquí vive la máquina de estados:
 * {@code BORRADOR → EN_REVISION → ACTIVO ⇄ SUSPENDIDO}, con el rechazo (de vuelta a {@code BORRADOR}, con motivo) y la
 * devolución a revisión cuando un {@code ACTIVO} cambia de domicilio o de categoría (decisión 262). No hay forma de
 * fijar el estado desde afuera: solo se llega por los métodos de abajo, y cada uno comprueba el paso. Es inmutable:
 * cada método devuelve otro negocio.
 *
 * <p>Quién puede llamar a cada método (dueño o admin) lo decide {@code PoliticaDeNegocios}; aquí solo se decide si el
 * paso es posible. La {@code version} es la que se leyó; la sube el almacenamiento al guardar (dos admins a la vez).</p>
 *
 * @param sucursal el local; {@code null} si todavía no se guardó nada de él
 * @param logoUrl  lo fija el paso de fotos, nunca una petición del dueño
 */
public record Negocio(
        UUID id,
        UUID usuarioDuenoId,
        NombreDeNegocio nombre,
        String descripcion,
        String logoUrl,
        Telefono telefono,
        UUID categoriaPrincipalId,
        UUID municipioId,
        EstadoDeNegocio estado,
        String motivoRechazo,
        String motivoSuspension,
        Sucursal sucursal,
        long version,
        Instant creadoEn,
        Instant actualizadoEn) {

    public Negocio {
        Objects.requireNonNull(id, "El negocio necesita identificador");
        Objects.requireNonNull(usuarioDuenoId, "El negocio necesita dueño");
        Objects.requireNonNull(nombre, "El negocio necesita nombre");
        Objects.requireNonNull(estado, "El negocio necesita estado");
        Objects.requireNonNull(creadoEn, "El negocio necesita fecha de creacion");
        Objects.requireNonNull(actualizadoEn, "El negocio necesita fecha de cambio");
    }

    /**
     * Un negocio nuevo: siempre {@code BORRADOR}, de quien lo crea (C1). El nombre es obligatorio; lo demás se puede
     * guardar a medias.
     */
    public static Negocio nuevo(UUID id, UUID duenoId, CambiosDeNegocio cambios, UUID sucursalId, Instant ahora) {
        if (cambios.nombre() == null) {
            throw new NombreDeCatalogoInvalido("El nombre es obligatorio");
        }
        Sucursal local = cambios.direccion() == null && cambios.zonaId() == null && cambios.horario() == null
                ? null : Sucursal.vacia(sucursalId).conCambios(cambios);
        return new Negocio(id, duenoId, cambios.nombre(), cambios.descripcion() == null || cambios.descripcion().isBlank()
                ? null : cambios.descripcion(), null, cambios.telefono(), cambios.categoriaPrincipalId(),
                cambios.municipioId(), EstadoDeNegocio.BORRADOR, null, null, local, 0L, ahora, ahora);
    }

    /**
     * El dueño cambia datos. Solo en {@code BORRADOR} o {@code ACTIVO}: en revisión o suspendido no se edita. Un
     * {@code ACTIVO} que cambia el domicilio o la categoría principal vuelve a {@code EN_REVISION} (K3); el teléfono, el
     * horario, la zona, la descripción y el nombre no lo devuelven.
     *
     * @param sucursalIdNueva el identificador que se usa si el negocio todavía no tiene sucursal
     * @throws NegocioNoEditable si el negocio está en revisión o suspendido
     */
    public Negocio editar(CambiosDeNegocio cambios, UUID sucursalIdNueva, Instant ahora) {
        if (estado != EstadoDeNegocio.BORRADOR && estado != EstadoDeNegocio.ACTIVO) {
            throw new NegocioNoEditable(estado);
        }
        boolean cambiaDomicilio = cambios.direccion() != null
                && (sucursal == null || !cambios.direccion().equals(sucursal.direccion()) || !cambios.pin().equals(sucursal.pin()));
        boolean cambiaCategoria = cambios.categoriaPrincipalId() != null
                && !cambios.categoriaPrincipalId().equals(categoriaPrincipalId);
        EstadoDeNegocio nuevoEstado = estado == EstadoDeNegocio.ACTIVO && (cambiaDomicilio || cambiaCategoria)
                ? EstadoDeNegocio.EN_REVISION : estado;
        boolean tocaElLocal = cambios.direccion() != null || cambios.zonaId() != null || cambios.horario() != null;
        Sucursal nuevoLocal = !tocaElLocal ? sucursal
                : (sucursal == null ? Sucursal.vacia(sucursalIdNueva) : sucursal).conCambios(cambios);
        return new Negocio(id, usuarioDuenoId,
                cambios.nombre() == null ? nombre : cambios.nombre(),
                cambios.descripcion() == null ? descripcion : (cambios.descripcion().isBlank() ? null : cambios.descripcion()),
                logoUrl,
                cambios.telefono() == null ? telefono : cambios.telefono(),
                cambios.categoriaPrincipalId() == null ? categoriaPrincipalId : cambios.categoriaPrincipalId(),
                cambios.municipioId() == null ? municipioId : cambios.municipioId(),
                nuevoEstado, motivoRechazo, motivoSuspension, nuevoLocal, version, creadoEn, ahora);
    }

    /** Lo que le falta para pedir revisión (docs/87 N7); vacío si está completo. */
    public List<String> faltantes() {
        List<String> faltan = new ArrayList<>();
        if (categoriaPrincipalId == null) {
            faltan.add("categoría");
        }
        if (sucursal == null || !sucursal.tieneDomicilio()) {
            faltan.add("domicilio con pin");
        }
        if (telefono == null) {
            faltan.add("teléfono");
        }
        if (sucursal == null || sucursal.horario() == null) {
            faltan.add("horario");
        }
        return faltan;
    }

    /**
     * {@code BORRADOR → EN_REVISION}. Primero se comprueba el paso (409) y luego que no falte nada (400).
     *
     * @throws TransicionDeNegocioInvalida si no está en {@code BORRADOR}
     * @throws DatosDeNegocioIncompletos   si falta categoría, domicilio con pin, teléfono u horario
     */
    public Negocio solicitarRevision(Instant ahora) {
        exigirEstado(EstadoDeNegocio.BORRADOR, EstadoDeNegocio.EN_REVISION);
        List<String> faltan = faltantes();
        if (!faltan.isEmpty()) {
            throw new DatosDeNegocioIncompletos(faltan);
        }
        return conEstado(EstadoDeNegocio.EN_REVISION, null, null, ahora);
    }

    /** {@code EN_REVISION → ACTIVO}: el admin aprueba; desde ese momento sale en la ficha pública. */
    public Negocio aprobar(Instant ahora) {
        exigirEstado(EstadoDeNegocio.EN_REVISION, EstadoDeNegocio.ACTIVO);
        return conEstado(EstadoDeNegocio.ACTIVO, null, null, ahora);
    }

    /** {@code EN_REVISION → BORRADOR}: el admin rechaza con motivo; el dueño lo lee y corrige. */
    public Negocio rechazar(MotivoDeDecision motivo, Instant ahora) {
        exigirEstado(EstadoDeNegocio.EN_REVISION, EstadoDeNegocio.BORRADOR);
        return conEstado(EstadoDeNegocio.BORRADOR, motivo.texto(), null, ahora);
    }

    /** {@code ACTIVO → SUSPENDIDO}, con motivo: deja de salir en la ficha pública. */
    public Negocio suspender(MotivoDeDecision motivo, Instant ahora) {
        exigirEstado(EstadoDeNegocio.ACTIVO, EstadoDeNegocio.SUSPENDIDO);
        return conEstado(EstadoDeNegocio.SUSPENDIDO, null, motivo.texto(), ahora);
    }

    /** {@code SUSPENDIDO → ACTIVO}. */
    public Negocio reactivar(Instant ahora) {
        exigirEstado(EstadoDeNegocio.SUSPENDIDO, EstadoDeNegocio.ACTIVO);
        return conEstado(EstadoDeNegocio.ACTIVO, null, null, ahora);
    }

    private void exigirEstado(EstadoDeNegocio requerido, EstadoDeNegocio destino) {
        if (estado != requerido || !estado.puedePasarA(destino)) {
            throw new TransicionDeNegocioInvalida(estado, destino);
        }
    }

    private Negocio conEstado(EstadoDeNegocio nuevo, String rechazo, String suspension, Instant ahora) {
        return new Negocio(id, usuarioDuenoId, nombre, descripcion, logoUrl, telefono, categoriaPrincipalId,
                municipioId, nuevo, rechazo, suspension, sucursal, version, creadoEn, ahora);
    }
}
