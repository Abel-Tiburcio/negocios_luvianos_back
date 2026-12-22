package mx.rutaluvianos.identidad.application.dobles;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import mx.rutaluvianos.identidad.application.port.salida.RepositorioSesiones;
import mx.rutaluvianos.identidad.domain.modelo.Sesion;
import mx.rutaluvianos.identidad.domain.valor.FamiliaDeSesiones;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/** Doble en memoria de {@link RepositorioSesiones}: guarda por id y busca por hash como la base. */
public final class RepositorioSesionesEnMemoria implements RepositorioSesiones {

    private final Map<SesionId, Sesion> porId = new LinkedHashMap<>();

    /**
     * Guarda una <strong>copia</strong>, como haria la base: si el caso de uso cambia el objeto y
     * no vuelve a llamar a {@code guardar}, lo guardado no cambia. Sin esta copia, olvidar el
     * guardado no se notaria en las pruebas.
     */
    @Override
    public void guardar(Sesion sesion) {
        porId.put(sesion.id(), copia(sesion));
    }

    @Override
    public Optional<Sesion> buscarPorTokenHash(String tokenHash) {
        return porId.values().stream()
                .filter(sesion -> sesion.tokenHash().equals(tokenHash))
                .findFirst()
                .map(RepositorioSesionesEnMemoria::copia);
    }

    @Override
    public void revocarTodasDe(UsuarioId usuarioId, Instant ahora) {
        List.copyOf(porId.values()).stream()
                .filter(sesion -> sesion.usuarioId().equals(usuarioId))
                .filter(sesion -> sesion.estaVigente(ahora))
                .forEach(sesion -> {
                    Sesion copia = copia(sesion);
                    copia.revocar(ahora);
                    guardar(copia);
                });
    }

    @Override
    public void revocarTodasMenos(UsuarioId usuarioId, SesionId conservar, Instant ahora) {
        List.copyOf(porId.values()).stream()
                .filter(sesion -> sesion.usuarioId().equals(usuarioId))
                .filter(sesion -> !sesion.id().equals(conservar))
                .filter(sesion -> sesion.estaVigente(ahora))
                .forEach(sesion -> {
                    Sesion copia = copia(sesion);
                    copia.revocar(ahora);
                    guardar(copia);
                });
    }

    @Override
    public Optional<Sesion> buscarPorId(SesionId id) {
        return Optional.ofNullable(porId.get(id)).map(RepositorioSesionesEnMemoria::copia);
    }

    @Override
    public void revocarFamilia(FamiliaDeSesiones familia, Instant ahora) {
        List.copyOf(porId.values()).stream()
                .filter(sesion -> sesion.familia().equals(familia))
                .filter(sesion -> sesion.estaVigente(ahora))
                .forEach(sesion -> {
                    Sesion copia = copia(sesion);
                    copia.revocar(ahora);
                    guardar(copia);
                });
    }

    /** No es parte del puerto: lo usan las pruebas para mirar lo que quedo guardado. */
    public List<Sesion> todas() {
        return porId.values().stream().map(RepositorioSesionesEnMemoria::copia).toList();
    }

    public int cuantas() {
        return porId.size();
    }

    private static Sesion copia(Sesion sesion) {
        return Sesion.reconstruir(sesion.id(), sesion.usuarioId(), sesion.tokenHash(),
                sesion.dispositivo(), sesion.ip(), sesion.familia(), sesion.creadoEn(),
                sesion.expiraEn(), sesion.revocadaEn().orElse(null),
                sesion.reemplazadaPor().orElse(null));
    }
}
