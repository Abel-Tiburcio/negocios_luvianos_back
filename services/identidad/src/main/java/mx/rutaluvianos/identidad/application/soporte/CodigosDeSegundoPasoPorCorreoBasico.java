package mx.rutaluvianos.identidad.application.soporte;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

import mx.rutaluvianos.identidad.application.port.salida.EnviadorCodigo;
import mx.rutaluvianos.identidad.application.port.salida.GeneradorCodigo;
import mx.rutaluvianos.identidad.application.port.salida.RepositorioCodigos;
import mx.rutaluvianos.identidad.application.port.salida.ServicioHash;
import mx.rutaluvianos.identidad.domain.error.DemasiadosEnvios;
import mx.rutaluvianos.identidad.domain.estado.TipoCodigo;
import mx.rutaluvianos.identidad.domain.modelo.CodigoAcceso;
import mx.rutaluvianos.identidad.domain.politica.PoliticaDelSegundoPaso;
import mx.rutaluvianos.identidad.domain.valor.CodigoId;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/** Implementación de {@link CodigosDeSegundoPasoPorCorreo} sobre {@code codigo_acceso}. */
public final class CodigosDeSegundoPasoPorCorreoBasico implements CodigosDeSegundoPasoPorCorreo {

    private final RepositorioCodigos codigos;
    private final ServicioHash servicioHash;
    private final GeneradorCodigo generador;
    private final EnviadorCodigo enviador;
    private final PoliticaDelSegundoPaso politica;

    public CodigosDeSegundoPasoPorCorreoBasico(RepositorioCodigos codigos, ServicioHash servicioHash,
            GeneradorCodigo generador, EnviadorCodigo enviador, PoliticaDelSegundoPaso politica) {
        this.codigos = Objects.requireNonNull(codigos, "El repositorio de códigos es obligatorio");
        this.servicioHash = Objects.requireNonNull(servicioHash, "El servicio de hash es obligatorio");
        this.generador = Objects.requireNonNull(generador, "El generador de códigos es obligatorio");
        this.enviador = Objects.requireNonNull(enviador, "El enviador de códigos es obligatorio");
        this.politica = Objects.requireNonNull(politica, "La política es obligatoria");
    }

    @Override
    public boolean seMandoHaceMuchoPoco(UsuarioId usuarioId, Instant ahora) {
        return codigos.contarEnviados(usuarioId, TipoCodigo.SEGUNDO_PASO,
                ahora.minus(politica.esperaEntreReenvios())) > 0;
    }

    @Override
    public void exigirQuePuedaEnviar(UsuarioId usuarioId, Instant ahora) {
        if (seMandoHaceMuchoPoco(usuarioId, ahora)) {
            throw new DemasiadosEnvios(politica.esperaEntreReenvios());
        }
        if (enviadosDesde(usuarioId, ahora, Duration.ofHours(1)) >= politica.enviosPorHora()) {
            throw new DemasiadosEnvios(Duration.ofHours(1));
        }
        if (enviadosDesde(usuarioId, ahora, Duration.ofHours(24)) >= politica.enviosPorDia()) {
            throw new DemasiadosEnvios(Duration.ofHours(24));
        }
    }

    @Override
    public boolean puedeEnviar(UsuarioId usuarioId, Instant ahora) {
        try {
            exigirQuePuedaEnviar(usuarioId, ahora);
            return true;
        } catch (DemasiadosEnvios tope) {
            return false;
        }
    }

    private int enviadosDesde(UsuarioId usuarioId, Instant ahora, Duration ventana) {
        return codigos.contarEnviados(usuarioId, TipoCodigo.SEGUNDO_PASO, ahora.minus(ventana));
    }

    @Override
    public String crear(UsuarioId usuarioId, Instant ahora) {
        codigos.invalidarAnteriores(usuarioId, TipoCodigo.SEGUNDO_PASO, ahora);
        String claro = generador.generar();
        codigos.guardar(CodigoAcceso.generar(CodigoId.generar(), usuarioId, TipoCodigo.SEGUNDO_PASO,
                servicioHash.hash(claro), ahora, politica.vigenciaCodigoCorreo()));
        return claro;
    }

    @Override
    public void enviar(Correo destino, String codigoEnClaro) {
        enviador.enviarPorCorreo(destino, codigoEnClaro);
    }
}
