package mx.rutaluvianos.catalogo.bootstrap;

import java.nio.file.Path;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import mx.rutaluvianos.catalogo.adapter.out.almacenamiento.AlmacenDeImagenesEnDisco;
import mx.rutaluvianos.catalogo.adapter.out.imagen.ProcesadorDeImagenesImageIo;
import mx.rutaluvianos.catalogo.application.caso.ServicioAdministrarImagenes;
import mx.rutaluvianos.catalogo.application.caso.ServicioConsultarFichaPublicaDeProducto;
import mx.rutaluvianos.catalogo.application.caso.ServicioLeerImagenPublica;
import mx.rutaluvianos.catalogo.application.port.entrada.AdministrarImagenes;
import mx.rutaluvianos.catalogo.application.port.entrada.ConsultarFichaPublicaDeProducto;
import mx.rutaluvianos.catalogo.application.port.entrada.LeerImagenPublica;
import mx.rutaluvianos.catalogo.application.port.salida.AlmacenDeImagenes;
import mx.rutaluvianos.catalogo.application.port.salida.GeneradorId;
import mx.rutaluvianos.catalogo.application.port.salida.ProcesadorDeImagenes;
import mx.rutaluvianos.catalogo.application.port.salida.Reloj;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioArticulos;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioImagenes;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioLimitesDePlan;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioNegocios;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioProductos;
import mx.rutaluvianos.catalogo.application.port.salida.Transaccion;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionPublica;
import mx.rutaluvianos.catalogo.application.soporte.FiltroDeRechazosAuditados;
import mx.rutaluvianos.catalogo.application.soporte.OperacionAuditada;

/**
 * Cableado de las fotos. Ningún número está en el código: carpeta, pesos, medidas, calidad y tope de concurrencia salen de
 * {@code rutaluvianos.imagenes.*} ({@code application.yml}). Los tres tamaños (200, 600 y 1,200) son parte del formato de la
 * tabla y están en {@code TamanoDeImagen}.
 */
@Configuration
public class ConfiguracionDeImagenes {

    @Bean
    AlmacenDeImagenes almacenDeImagenes(@Value("${rutaluvianos.imagenes.carpeta}") String carpeta) {
        return new AlmacenDeImagenesEnDisco(Path.of(carpeta));
    }

    @Bean
    ProcesadorDeImagenes procesadorDeImagenes(@Value("${rutaluvianos.imagenes.lado-maximo}") int ladoMaximo,
            @Value("${rutaluvianos.imagenes.megapixeles-maximos}") int megapixeles,
            @Value("${rutaluvianos.imagenes.calidad}") int calidad,
            @Value("${rutaluvianos.imagenes.decodificaciones-simultaneas}") int simultaneas,
            @Value("${rutaluvianos.imagenes.espera-maxima}") Duration espera) {
        return new ProcesadorDeImagenesImageIo(ladoMaximo, megapixeles * 1_000_000L, calidad, simultaneas, espera);
    }

    @Bean
    AdministrarImagenes administrarImagenes(OperacionAuditada operacionAuditada, Transaccion transaccion,
            RepositorioNegocios negocios, RepositorioProductos productos, RepositorioImagenes imagenes,
            RepositorioLimitesDePlan limites, AlmacenDeImagenes almacen, ProcesadorDeImagenes procesador, GeneradorId ids,
            Reloj reloj, FiltroDeRechazosAuditados rechazos,
            @Value("${rutaluvianos.imagenes.entrada-maxima-bytes}") long entradaMaxima) {
        return new ServicioAdministrarImagenes(operacionAuditada, transaccion, negocios, productos, imagenes, limites, almacen,
                procesador, ids, reloj, rechazos, entradaMaxima);
    }

    @Bean
    ConsultarFichaPublicaDeProducto consultarFichaPublicaDeProducto(TransaccionPublica transaccion,
            RepositorioProductos productos, RepositorioArticulos articulos, RepositorioImagenes imagenes) {
        return new ServicioConsultarFichaPublicaDeProducto(transaccion, productos, articulos, imagenes);
    }

    @Bean
    LeerImagenPublica leerImagenPublica(AlmacenDeImagenes almacen) {
        return new ServicioLeerImagenPublica(almacen);
    }
}
