package mx.rutaluvianos.identidad.application.dobles;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import mx.rutaluvianos.identidad.application.port.salida.RepositorioCodigos;
import mx.rutaluvianos.identidad.domain.modelo.CodigoAcceso;
import mx.rutaluvianos.identidad.domain.estado.TipoCodigo;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Doble en memoria de {@link RepositorioCodigos}.
 *
 * <p>Guarda y entrega <strong>copias</strong> (con {@code CodigoAcceso.reconstruir}), igual que una
 * base de datos: si el caso de uso no llama a {@code guardar}, el intento fallido se pierde y la
 * prueba lo nota. Asi se comprueba de verdad la regla de los 5 intentos.</p>
 *
 * <p>Igual que la tabla {@code codigo_acceso}, <strong>no borra filas</strong>: invalidar un codigo
 * solo le pone fecha de uso. Por eso {@code contarEnviados} sigue viendo todos los envios de la
 * ventana, que es lo que necesita el limite anti-spam.</p>
 */
public final class RepositorioCodigosEnMemoria implements RepositorioCodigos {

    private final List<CodigoAcceso> guardados = new ArrayList<>();
    private int invalidaciones;

    @Override
    public Optional<CodigoAcceso> buscarVigente(UsuarioId usuarioId, TipoCodigo tipo) {
        return guardados.stream()
                .filter(codigo -> codigo.usuarioId().equals(usuarioId) && codigo.tipo() == tipo)
                .filter(codigo -> codigo.usadoEn().isEmpty())
                .max(Comparator.comparing(CodigoAcceso::creadoEn))
                .map(RepositorioCodigosEnMemoria::copia);
    }

    @Override
    public void guardar(CodigoAcceso codigo) {
        for (int posicion = 0; posicion < guardados.size(); posicion++) {
            if (guardados.get(posicion).id().equals(codigo.id())) {
                guardados.set(posicion, copia(codigo));
                return;
            }
        }
        guardados.add(copia(codigo));
    }

    @Override
    public void invalidarAnteriores(UsuarioId usuarioId, TipoCodigo tipo, Instant ahora) {
        // El adaptador real lo resuelve con un UPDATE de usado_en; aqui se imita igual.
        for (int posicion = 0; posicion < guardados.size(); posicion++) {
            CodigoAcceso codigo = guardados.get(posicion);
            if (codigo.usuarioId().equals(usuarioId) && codigo.tipo() == tipo
                    && codigo.usadoEn().isEmpty()) {
                guardados.set(posicion, CodigoAcceso.reconstruir(
                        codigo.id(),
                        codigo.usuarioId(),
                        codigo.tipo(),
                        codigo.hash(),
                        codigo.expiraEn(),
                        ahora,
                        codigo.intentos(),
                        codigo.creadoEn()));
            }
        }
        invalidaciones++;
    }

    @Override
    public int contarEnviados(UsuarioId usuarioId, TipoCodigo tipo, Instant desde) {
        return (int) guardados.stream()
                .filter(codigo -> codigo.usuarioId().equals(usuarioId) && codigo.tipo() == tipo)
                .filter(codigo -> !codigo.creadoEn().isBefore(desde))
                .count();
    }

    /** No es parte del puerto: cuenta cuantas veces se pidio invalidar (paso 7 de CU-01). */
    public int invalidaciones() {
        return invalidaciones;
    }

    /** No es parte del puerto: cuantas filas quedaron guardadas en total. */
    public int cuantos() {
        return guardados.size();
    }

    private static CodigoAcceso copia(CodigoAcceso codigo) {
        return CodigoAcceso.reconstruir(
                codigo.id(),
                codigo.usuarioId(),
                codigo.tipo(),
                codigo.hash(),
                codigo.expiraEn(),
                codigo.usadoEn().orElse(null),
                codigo.intentos(),
                codigo.creadoEn());
    }
}
