package mx.rutaluvianos.catalogo.adapter.in.rest;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import mx.rutaluvianos.catalogo.application.dto.SolicitudDeReserva;
import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;
import mx.rutaluvianos.catalogo.domain.valor.RenglonSolicitado;

/**
 * Lee el cuerpo de {@code POST /interno/reservas} de forma ESTRICTA (revisión del paso 7): un campo que no existe
 * ({@code "minuto"} mal escrito), un número que llega como texto ({@code "cantidad":"1"}) o escrito como decimal o con exponente
 * ({@code 1.0}, {@code 1e0}) es un 400, no algo que se corrige en silencio. Sin eco: el mensaje es fijo y nunca repite lo recibido.
 *
 * <p>Entre servicios no hay persona que perdone un error de escritura: un campo ignorado en silencio (por ejemplo los minutos de
 * vigencia mal escritos) cambiaría lo que se reserva sin que nadie se entere. Un {@code null} explícito en {@code minutos} equivale a
 * no mandarlo.</p>
 */
final class LectorEstrictoDeReserva {

    private static final Set<String> CAMPOS = Set.of("pedido_id", "renglones", "minutos");
    private static final Set<String> CAMPOS_DEL_RENGLON = Set.of("articulo_id", "cantidad");
    private static final Pattern UUID_CANONICO = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    private LectorEstrictoDeReserva() {
    }

    /**
     * Lee el texto del cuerpo: exactamente UN valor JSON, sin nada detrás ({@code {...} basura} y {@code {...}{}} son 400). El
     * mensaje de un JSON mal formado nunca se repite (traería trozos del cuerpo).
     */
    static SolicitudDeReserva leer(String texto, ObjectMapper json) {
        try {
            return leer(json.readerFor(JsonNode.class).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(texto));
        } catch (JsonProcessingException | RuntimeException e) {
            if (e instanceof SolicitudDeCatalogoInvalida invalida) {
                throw invalida;
            }
            throw invalida("El cuerpo no es un JSON válido");
        }
    }

    static SolicitudDeReserva leer(JsonNode cuerpo) {
        if (cuerpo == null || !cuerpo.isObject()) {
            throw invalida("El cuerpo debe ser un objeto JSON");
        }
        exigirSoloCampos(cuerpo, CAMPOS);
        UUID pedido = uuid(cuerpo.get("pedido_id"), "pedido_id");
        JsonNode lista = cuerpo.get("renglones");
        if (lista == null || !lista.isArray()) {
            throw invalida("Falta la lista de renglones");
        }
        List<RenglonSolicitado> renglones = new ArrayList<>();
        for (JsonNode renglon : lista) {
            if (renglon == null || !renglon.isObject()) {
                throw invalida("Cada renglón debe ser un objeto");
            }
            exigirSoloCampos(renglon, CAMPOS_DEL_RENGLON);
            renglones.add(new RenglonSolicitado(uuid(renglon.get("articulo_id"), "articulo_id"), entero(renglon.get("cantidad"), "cantidad")));
        }
        JsonNode minutos = cuerpo.get("minutos");
        return new SolicitudDeReserva(pedido, renglones, minutos == null || minutos.isNull() ? null : entero(minutos, "minutos"));
    }

    private static void exigirSoloCampos(JsonNode objeto, Set<String> permitidos) {
        objeto.fieldNames().forEachRemaining(nombre -> {
            if (!permitidos.contains(nombre)) {
                throw invalida("El cuerpo trae un campo que no existe");
            }
        });
    }

    private static UUID uuid(JsonNode nodo, String campo) {
        if (nodo == null || !nodo.isTextual() || !UUID_CANONICO.matcher(nodo.asText()).matches()) {
            throw invalida("El campo %s debe ser un identificador válido".formatted(campo));
        }
        return UUID.fromString(nodo.asText());
    }

    /** Solo un número entero escrito como entero: ni texto, ni decimal, ni exponente, ni nulo. */
    private static BigDecimal entero(JsonNode nodo, String campo) {
        if (nodo == null || !nodo.isIntegralNumber()) {
            throw invalida("El campo %s debe ser un número entero".formatted(campo));
        }
        return nodo.decimalValue();
    }

    private static SolicitudDeCatalogoInvalida invalida(String mensaje) {
        return new SolicitudDeCatalogoInvalida(mensaje);
    }
}
