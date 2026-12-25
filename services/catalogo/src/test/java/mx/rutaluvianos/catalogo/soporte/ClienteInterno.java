package mx.rutaluvianos.catalogo.soporte;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Llama a las rutas {@code /interno/**} como lo haría `pedidos`: con su token de servicio y cuerpos JSON en snake_case. */
public final class ClienteInterno {

    private final MockMvc mvc;
    private final ObjectMapper json;
    private final TokensDePrueba.Par par;

    public ClienteInterno(MockMvc mvc, ObjectMapper json, TokensDePrueba.Par par) {
        this.mvc = mvc;
        this.json = json;
        this.par = par;
    }

    /** El encabezado de un token de servicio válido de `pedidos`. */
    public String pedidos() {
        return "Bearer %s".formatted(TokensDePrueba.servicio(par, "pedidos"));
    }

    /** Cuerpo de reserva: pares (artículo, cantidad). */
    public static String cuerpo(UUID pedido, Object... articuloYCantidad) {
        return cuerpo(pedido, null, articuloYCantidad);
    }

    public static String cuerpo(UUID pedido, Integer minutos, Object... articuloYCantidad) {
        StringBuilder renglones = new StringBuilder();
        for (int i = 0; i < articuloYCantidad.length; i += 2) {
            if (i > 0) {
                renglones.append(',');
            }
            renglones.append("{\"articulo_id\":\"%s\",\"cantidad\":%s}".formatted(articuloYCantidad[i], articuloYCantidad[i + 1]));
        }
        return "{\"pedido_id\":\"%s\",\"renglones\":[%s]%s}".formatted(pedido, renglones,
                minutos == null ? "" : ",\"minutos\":%d".formatted(minutos));
    }

    public MvcResult reservar(String autorizacion, String cuerpo) {
        return ejecutar(post("/interno/reservas").contentType(MediaType.APPLICATION_JSON).content(cuerpo), autorizacion);
    }

    public MvcResult reservar(UUID pedido, Object... articuloYCantidad) {
        return reservar(pedidos(), cuerpo(pedido, articuloYCantidad));
    }

    public MvcResult consumir(String autorizacion, String id) {
        return ejecutar(post("/interno/reservas/%s/consumir".formatted(id)), autorizacion);
    }

    public MvcResult liberar(String autorizacion, String id) {
        return ejecutar(post("/interno/reservas/%s/liberar".formatted(id)), autorizacion);
    }

    public MvcResult articulo(String autorizacion, String id) {
        return ejecutar(get("/interno/articulos/%s".formatted(id)), autorizacion);
    }

    private MvcResult ejecutar(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder peticion, String autorizacion) {
        try {
            if (autorizacion != null) {
                peticion.header("Authorization", autorizacion);
            }
            return mvc.perform(peticion).andReturn();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public JsonNode cuerpoDe(MvcResult resultado) {
        try {
            return json.readTree(resultado.getResponse().getContentAsString());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** El {@code id} de la reserva que devolvió una respuesta 200/201. */
    public String idDe(MvcResult resultado) {
        return cuerpoDe(resultado).get("id").asText();
    }

    /** El código estable de un error. */
    public String codigoDe(MvcResult resultado) {
        return cuerpoDe(resultado).get("codigo").asText();
    }
}
