package mx.rutaluvianos.catalogo.adapter.in.rest.seguridad;

import java.io.IOException;

import org.springframework.web.filter.OncePerRequestFilter;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Tope explícito del cuerpo de la petición ({@code rutaluvianos.peticion.cuerpo-maximo-bytes}).
 *
 * <p>Si el {@code Content-Length} ya dice que se pasa, responde 413 en el formato de la plataforma sin leer nada.
 * Si el cuerpo llega por partes (sin {@code Content-Length}), se cuenta lo que se lee y, al pasarse, la lectura
 * falla con {@link CuerpoDemasiadoGrande}, que el manejador de errores convierte en el mismo 413.</p>
 */
public class FiltroDeTamanoDeCuerpo extends OncePerRequestFilter {

    private final long maximo;
    private final ObjectMapper json;

    public FiltroDeTamanoDeCuerpo(long maximoEnBytes, ObjectMapper json) {
        if (maximoEnBytes <= 0) {
            throw new IllegalArgumentException("El tope del cuerpo tiene que ser mayor que cero: %d".formatted(maximoEnBytes));
        }
        this.maximo = maximoEnBytes;
        this.json = json;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta,
            FilterChain cadena) throws ServletException, IOException {
        if (peticion.getContentLengthLong() > maximo) {
            ProblemasDeSeguridad.escribir(respuesta, json, 413, "CUERPO_DEMASIADO_GRANDE",
                    "El contenido es demasiado grande", "El contenido enviado es demasiado grande");
            return;
        }
        cadena.doFilter(new ConTope(peticion, maximo), respuesta);
    }

    private static final class ConTope extends HttpServletRequestWrapper {

        private final long maximo;

        ConTope(HttpServletRequest peticion, long maximo) {
            super(peticion);
            this.maximo = maximo;
        }

        @Override
        public ServletInputStream getInputStream() throws IOException {
            ServletInputStream origen = super.getInputStream();
            return new ServletInputStream() {
                private long leidos;

                private void contar(long n) throws IOException {
                    leidos += n;
                    if (leidos > maximo) {
                        throw new CuerpoDemasiadoGrande();
                    }
                }

                @Override
                public int read() throws IOException {
                    int b = origen.read();
                    if (b >= 0) {
                        contar(1);
                    }
                    return b;
                }

                @Override
                public int read(byte[] destino, int desde, int largo) throws IOException {
                    int n = origen.read(destino, desde, largo);
                    if (n > 0) {
                        contar(n);
                    }
                    return n;
                }

                @Override
                public boolean isFinished() {
                    return origen.isFinished();
                }

                @Override
                public boolean isReady() {
                    return origen.isReady();
                }

                @Override
                public void setReadListener(ReadListener oyente) {
                    origen.setReadListener(oyente);
                }
            };
        }
    }
}
