package mx.rutaluvianos.catalogo.bootstrap;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import mx.rutaluvianos.catalogo.application.caso.ServicioBuscarProductos;
import mx.rutaluvianos.catalogo.application.port.entrada.BuscarProductos;
import mx.rutaluvianos.catalogo.application.port.salida.BusquedaPublicaDeProductos;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionPublica;
import mx.rutaluvianos.catalogo.domain.valor.LimitesDeBusqueda;

/**
 * Cableado de la búsqueda pública (docs/93). Ningún tope está escrito en el código: salen de {@code rutaluvianos.busqueda.*}
 * (variables {@code CATALOGO_BUSQUEDA_*}, con su defecto en {@code application.yml}). Un valor sin sentido hace fallar el arranque.
 */
@Configuration
public class ConfiguracionDeBusqueda {

    @Bean
    LimitesDeBusqueda limitesDeBusqueda(
            @Value("${rutaluvianos.busqueda.largo-maximo-del-texto}") int largoMaximoDelTexto,
            @Value("${rutaluvianos.busqueda.palabras-maximas}") int palabrasMaximas,
            @Value("${rutaluvianos.busqueda.atributos-maximos}") int atributosMaximos,
            @Value("${rutaluvianos.busqueda.tamano-por-defecto}") int tamanoPorDefecto,
            @Value("${rutaluvianos.busqueda.tamano-maximo}") int tamanoMaximo,
            @Value("${rutaluvianos.busqueda.filas-alcanzables}") int filasAlcanzables) {
        return new LimitesDeBusqueda(largoMaximoDelTexto, palabrasMaximas, atributosMaximos, tamanoPorDefecto, tamanoMaximo,
                filasAlcanzables);
    }

    @Bean
    BuscarProductos buscarProductos(TransaccionPublica transaccion, BusquedaPublicaDeProductos busqueda, LimitesDeBusqueda limites,
            @Value("${rutaluvianos.busqueda.simultaneas-maximas}") int simultaneasMaximas,
            @Value("${rutaluvianos.busqueda.espera-maxima}") Duration esperaMaxima) {
        return new ServicioBuscarProductos(transaccion, busqueda, limites, simultaneasMaximas, esperaMaxima);
    }
}
