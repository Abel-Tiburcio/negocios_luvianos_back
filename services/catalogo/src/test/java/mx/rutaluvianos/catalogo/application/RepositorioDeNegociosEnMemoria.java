package mx.rutaluvianos.catalogo.application;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import mx.rutaluvianos.catalogo.application.dto.FichaPublicaDeNegocio;
import mx.rutaluvianos.catalogo.application.dto.ResumenDeNegocio;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioNegocios;
import mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada;
import mx.rutaluvianos.catalogo.domain.estado.EstadoDeNegocio;
import mx.rutaluvianos.catalogo.domain.modelo.Negocio;

/**
 * Un {@link RepositorioNegocios} en memoria para las pruebas de los casos de uso. Sube la versión en cada guardado
 * como lo hace la base, y puede simular que la base ve o no ve los negocios ({@code existe}).
 */
public final class RepositorioDeNegociosEnMemoria implements RepositorioNegocios {

    public final Map<UUID, Negocio> guardados = new LinkedHashMap<>();
    public final List<Negocio> historial = new ArrayList<>();
    private final BooleanSupplier existe;

    public RepositorioDeNegociosEnMemoria() {
        this(() -> true);
    }

    public RepositorioDeNegociosEnMemoria(BooleanSupplier existe) {
        this.existe = existe;
    }

    @Override
    public boolean existe(UUID negocioId) {
        return existe.getAsBoolean();
    }

    @Override
    public Optional<Negocio> buscar(UUID negocioId) {
        return Optional.ofNullable(guardados.get(negocioId));
    }

    @Override
    public Optional<Negocio> buscarBloqueando(UUID negocioId) {
        return buscar(negocioId);
    }

    @Override
    public void guardarNuevo(Negocio negocio) {
        guardados.put(negocio.id(), negocio);
        historial.add(negocio);
    }

    @Override
    public Negocio guardarCambios(Negocio negocio) {
        Negocio actual = guardados.get(negocio.id());
        if (actual != null && actual.version() != negocio.version()) {
            throw new VersionDesactualizada();
        }
        Negocio guardado = new Negocio(negocio.id(), negocio.usuarioDuenoId(), negocio.nombre(), negocio.descripcion(),
                negocio.logoUrl(), negocio.telefono(), negocio.categoriaPrincipalId(), negocio.municipioId(),
                negocio.estado(), negocio.motivoRechazo(), negocio.motivoSuspension(), negocio.sucursal(),
                negocio.version() + 1, negocio.creadoEn(), negocio.actualizadoEn());
        guardados.put(guardado.id(), guardado);
        historial.add(guardado);
        return guardado;
    }

    @Override
    public List<ResumenDeNegocio> listarDelDueno(UUID usuarioId, int maximo) {
        return guardados.values().stream().filter(n -> n.usuarioDuenoId().equals(usuarioId)).limit(maximo)
                .map(n -> new ResumenDeNegocio(n.id(), n.nombre().texto(), n.estado(), n.motivoRechazo(),
                        n.motivoSuspension(), n.version(), n.creadoEn()))
                .toList();
    }

    @Override
    public List<Negocio> listarParaAdmin(EstadoDeNegocio estado, int maximo) {
        return guardados.values().stream().filter(n -> estado == null || n.estado() == estado).limit(maximo).toList();
    }

    @Override
    public Optional<FichaPublicaDeNegocio> buscarFichaPublica(UUID negocioId) {
        return Optional.ofNullable(guardados.get(negocioId)).filter(n -> n.estado() == EstadoDeNegocio.ACTIVO)
                .map(n -> new FichaPublicaDeNegocio(n.id(), n.nombre().texto(), n.descripcion(), n.logoUrl(),
                        n.categoriaPrincipalId(), null, n.municipioId()));
    }
}
