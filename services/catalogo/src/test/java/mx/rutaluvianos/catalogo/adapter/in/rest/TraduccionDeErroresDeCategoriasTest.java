package mx.rutaluvianos.catalogo.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import mx.rutaluvianos.catalogo.domain.error.AperturaNoPermitida;
import mx.rutaluvianos.catalogo.domain.error.AtributoNoEncontrado;
import mx.rutaluvianos.catalogo.domain.error.CategoriaDemasiadoProfunda;
import mx.rutaluvianos.catalogo.domain.error.CategoriaNoEncontrada;
import mx.rutaluvianos.catalogo.domain.error.CategoriaProhibidaNoCambia;
import mx.rutaluvianos.catalogo.domain.error.ErrorDominio;
import mx.rutaluvianos.catalogo.domain.error.NombreDeCatalogoInvalido;
import mx.rutaluvianos.catalogo.domain.error.NombreRepetido;
import mx.rutaluvianos.catalogo.domain.error.SegundoPasoRequerido;
import mx.rutaluvianos.catalogo.domain.error.SinPermisoDeAdministracion;
import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;
import mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada;

/**
 * Cada error del dominio de categorías sale con SU código y su estado (revisión H-08): que «falta el segundo paso» no se
 * confunda con «no tienes permiso», que la app usa para pedir el segundo paso.
 */
class TraduccionDeErroresDeCategoriasTest {

    private record Esperado(int estado, String codigo) {
    }

    @Test
    void cada_error_de_categorias_se_traduce_a_su_codigo_y_estado() {
        Map<ErrorDominio, Esperado> casos = new LinkedHashMap<>();
        casos.put(new SegundoPasoRequerido(), new Esperado(403, "SEGUNDO_PASO_REQUERIDO"));
        casos.put(new SinPermisoDeAdministracion(), new Esperado(403, "SIN_PERMISO"));
        casos.put(new CategoriaNoEncontrada(), new Esperado(404, "CATEGORIA_NO_ENCONTRADA"));
        casos.put(new AtributoNoEncontrado(), new Esperado(404, "ATRIBUTO_NO_ENCONTRADO"));
        casos.put(new NombreDeCatalogoInvalido("x"), new Esperado(400, "NOMBRE_INVALIDO"));
        casos.put(new SolicitudDeCatalogoInvalida("x"), new Esperado(400, "PETICION_INVALIDA"));
        casos.put(new NombreRepetido("x"), new Esperado(409, "NOMBRE_REPETIDO"));
        casos.put(new CategoriaDemasiadoProfunda(), new Esperado(409, "ARBOL_DE_DOS_NIVELES"));
        casos.put(new CategoriaProhibidaNoCambia(), new Esperado(409, "CATEGORIA_PROHIBIDA"));
        casos.put(new AperturaNoPermitida(), new Esperado(409, "APERTURA_NO_PERMITIDA"));
        casos.put(new VersionDesactualizada(), new Esperado(409, "VERSION_DESACTUALIZADA"));
        ManejadorDeErrores manejador = new ManejadorDeErrores();
        casos.forEach((error, esperado) -> {
            ResponseEntity<?> respuesta = manejador.errorDeDominio(error);
            assertThat(respuesta.getStatusCode().value()).as(error.getClass().getSimpleName()).isEqualTo(esperado.estado());
            assertThat(respuesta.getBody().toString()).as(error.getClass().getSimpleName()).contains("codigo=%s".formatted(esperado.codigo()));
        });
    }
}
