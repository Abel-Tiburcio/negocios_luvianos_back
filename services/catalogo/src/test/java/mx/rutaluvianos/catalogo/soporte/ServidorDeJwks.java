package mx.rutaluvianos.catalogo.soporte;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.sun.net.httpserver.HttpServer;

/**
 * Un `identidad` de mentira: sirve {@code /.well-known/jwks.json} desde 127.0.0.1 con el conjunto de claves
 * que la prueba le ponga, y se puede «caer» (503) o «romper» (basura). Cuenta las peticiones recibidas.
 */
public final class ServidorDeJwks implements AutoCloseable {

    private final HttpServer servidor;
    private volatile String cuerpo = "{\"keys\":[]}";
    private volatile int estado = 200;
    private final AtomicInteger peticiones = new AtomicInteger();

    public ServidorDeJwks() {
        try {
            servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        servidor.createContext("/.well-known/jwks.json", intercambio -> {
            peticiones.incrementAndGet();
            byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(estado, estado == 200 ? bytes.length : -1);
            if (estado == 200) {
                try (OutputStream salida = intercambio.getResponseBody()) {
                    salida.write(bytes);
                }
            }
            intercambio.close();
        });
        servidor.start();
    }

    public String url() {
        return "http://127.0.0.1:%d/.well-known/jwks.json".formatted(servidor.getAddress().getPort());
    }

    /** Publica solo las claves públicas de estos pares (lo que hace `identidad`). */
    public void publicar(TokensDePrueba.Par... pares) {
        List<JWK> claves = java.util.Arrays.stream(pares).map(p -> (JWK) p.publica()).toList();
        cuerpo = new JWKSet(claves).toString();
        estado = 200;
    }

    /** Publica un cuerpo cualquiera (JWK raros, basura...). */
    public void publicarCrudo(String json) {
        cuerpo = json;
        estado = 200;
    }

    public void caer() {
        estado = 503;
    }

    public void levantar() {
        estado = 200;
    }

    public int peticiones() {
        return peticiones.get();
    }

    @Override
    public void close() {
        servidor.stop(0);
    }
}
