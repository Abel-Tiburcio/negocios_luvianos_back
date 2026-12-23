package mx.rutaluvianos.catalogo.application.caso;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.ResumenDeNegocio;
import mx.rutaluvianos.catalogo.application.port.entrada.ConsultarNegociosDelDueno;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioNegocios;
import mx.rutaluvianos.catalogo.application.port.salida.Transaccion;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDelDueno;
import mx.rutaluvianos.catalogo.domain.modelo.Negocio;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeNegocios;

/**
 * Lo que ve la persona dueña. La solicitud de UN negocio se lee con ese negocio activo y se comprueba quién es la persona
 * dueña antes de devolver nada (el mismo 403 exista o no). «Mis negocios» se lee con la persona dueña fijada en la base
 * ({@code lectura_del_dueno}) y además filtrando por ella: dos candados.
 */
public final class ServicioConsultarNegociosDelDueno implements ConsultarNegociosDelDueno {

    private final Transaccion transaccion;
    private final TransaccionDelDueno transaccionDelDueno;
    private final RepositorioNegocios negocios;
    private final int maximo;

    public ServicioConsultarNegociosDelDueno(Transaccion transaccion, TransaccionDelDueno transaccionDelDueno,
            RepositorioNegocios negocios, int maximo) {
        this.transaccion = Objects.requireNonNull(transaccion);
        this.transaccionDelDueno = Objects.requireNonNull(transaccionDelDueno);
        this.negocios = Objects.requireNonNull(negocios);
        if (maximo < 1) {
            throw new IllegalArgumentException("El maximo del listado debe ser al menos 1");
        }
        this.maximo = maximo;
    }

    @Override
    public Negocio solicitud(ContextoDeLlamada contexto, UUID negocioId) {
        return transaccion.ejecutarEnNegocio(negocioId, () -> {
            Negocio actual = negocios.buscar(negocioId)
                    .orElseThrow(() -> PoliticaDeNegocios.ausente(contexto.actor(), negocioId));
            PoliticaDeNegocios.exigirDueno(contexto.actor(), actual);
            return actual;
        });
    }

    @Override
    public List<ResumenDeNegocio> listar(ContextoDeLlamada contexto) {
        UUID usuario = contexto.actor().usuarioId();
        return transaccionDelDueno.ejecutarComoDueno(usuario, () -> negocios.listarDelDueno(usuario, maximo));
    }
}
