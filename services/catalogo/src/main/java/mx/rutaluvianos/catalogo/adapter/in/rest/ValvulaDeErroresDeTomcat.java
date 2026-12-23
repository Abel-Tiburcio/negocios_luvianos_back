package mx.rutaluvianos.catalogo.adapter.in.rest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.apache.catalina.connector.Request;
import org.apache.catalina.connector.Response;
import org.apache.catalina.valves.ErrorReportValve;

/**
 * Los errores que Tomcat corta <strong>antes</strong> de que la petición llegue a Spring (cabecera o token de cientos
 * de KB, línea de petición rota) salían como una página HTML. Aquí salen como el resto de la plataforma: RFC 7807 con
 * {@code application/problem+json}, un código estable y la traza en {@code X-Traza}. Sin pila, sin versión del
 * servidor y sin eco de lo que mandó quien llamó.
 */
public class ValvulaDeErroresDeTomcat extends ErrorReportValve {

    private static final String BASE_TIPO = "https://rutaluvianos.com/errores/";

    @Override
    protected void report(Request peticion, Response respuesta, Throwable error) {
        int estado = respuesta.getStatus();
        if (estado < 400 || respuesta.getContentWritten() > 0 || !respuesta.isError()) {
            return;
        }
        String codigo;
        String titulo;
        String detalle;
        switch (estado) {
            case 404 -> {
                codigo = "RUTA_NO_ENCONTRADA";
                titulo = "La dirección no existe";
                detalle = "Esa dirección no existe";
            }
            case 405 -> {
                codigo = "METODO_NO_PERMITIDO";
                titulo = "Ese método no se permite";
                detalle = "Ese método no se permite en esta dirección";
            }
            case 413 -> {
                codigo = "CUERPO_DEMASIADO_GRANDE";
                titulo = "El contenido es demasiado grande";
                detalle = "El contenido enviado es demasiado grande";
            }
            default -> {
                if (estado >= 500) {
                    codigo = "ERROR_INTERNO";
                    titulo = "Algo salió mal";
                    detalle = "Algo salió mal. Intenta de nuevo";
                } else {
                    codigo = "PETICION_INVALIDA";
                    titulo = "La petición no es válida";
                    detalle = "Revisa los datos enviados: falta algo o está mal escrito";
                }
            }
        }
        String traza = FiltroDeTraza.nuevaTraza();
        String cuerpo = """
                {"type":"%s%s","title":"%s","status":%d,"detail":"%s","codigo":"%s","traza":"%s"}"""
                .formatted(BASE_TIPO, codigo.toLowerCase(java.util.Locale.ROOT).replace('_', '-'),
                        titulo, estado, detalle, codigo, traza);
        try {
            respuesta.setHeader(FiltroDeTraza.CABECERA, traza);
            respuesta.setHeader("X-Content-Type-Options", "nosniff");
            respuesta.setContentType("application/problem+json");
            respuesta.setCharacterEncoding(StandardCharsets.UTF_8.name());
            byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
            respuesta.setContentLength(bytes.length);
            respuesta.getOutputStream().write(bytes);
        } catch (IOException | IllegalStateException noSePudoEscribir) {
            // La conexión ya no sirve: no hay nada más que hacer.
        }
    }
}
