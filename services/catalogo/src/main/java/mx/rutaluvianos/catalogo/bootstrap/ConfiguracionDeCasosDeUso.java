package mx.rutaluvianos.catalogo.bootstrap;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import mx.rutaluvianos.catalogo.application.caso.ServicioAdministrarAtributos;
import mx.rutaluvianos.catalogo.application.caso.ServicioAdministrarCategorias;
import mx.rutaluvianos.catalogo.application.caso.ServicioConsultarCategorias;
import mx.rutaluvianos.catalogo.application.caso.ServicioAdministrarArticulos;
import mx.rutaluvianos.catalogo.application.caso.ServicioAdministrarProductos;
import mx.rutaluvianos.catalogo.application.caso.ServicioConsultarProducto;
import mx.rutaluvianos.catalogo.application.caso.ServicioFijarLimitesDePlan;
import mx.rutaluvianos.catalogo.application.caso.ServicioListarProductosDelNegocio;
import mx.rutaluvianos.catalogo.application.port.entrada.AdministrarAtributos;
import mx.rutaluvianos.catalogo.application.port.entrada.AdministrarCategorias;
import mx.rutaluvianos.catalogo.application.port.entrada.ConsultarCategorias;
import mx.rutaluvianos.catalogo.application.port.entrada.AdministrarArticulos;
import mx.rutaluvianos.catalogo.application.port.entrada.AdministrarProductos;
import mx.rutaluvianos.catalogo.application.port.entrada.ConsultarProducto;
import mx.rutaluvianos.catalogo.application.port.entrada.FijarLimitesDePlan;
import mx.rutaluvianos.catalogo.application.port.entrada.ListarProductosDelNegocio;
import mx.rutaluvianos.catalogo.application.dto.TopeDeTasa;
import mx.rutaluvianos.catalogo.application.port.salida.GeneradorId;
import mx.rutaluvianos.catalogo.application.port.salida.LimitadorDeTasa;
import mx.rutaluvianos.catalogo.application.port.salida.RegistroDeAuditoria;
import mx.rutaluvianos.catalogo.application.port.salida.Reloj;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioAtributosDeCategoria;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioCategorias;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioNegocios;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioArticulos;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioLimitesDePlan;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioProductos;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioValoresDeAtributo;
import mx.rutaluvianos.catalogo.application.caso.ServicioAdministrarNegocios;
import mx.rutaluvianos.catalogo.application.caso.ServicioConsultarFichaDeNegocio;
import mx.rutaluvianos.catalogo.application.caso.ServicioConsultarNegociosDelDueno;
import mx.rutaluvianos.catalogo.application.caso.ServicioCrearNegocio;
import mx.rutaluvianos.catalogo.application.caso.ServicioEditarNegocio;
import mx.rutaluvianos.catalogo.application.caso.ServicioSolicitarRevisionDeNegocio;
import mx.rutaluvianos.catalogo.application.port.entrada.AdministrarNegocios;
import mx.rutaluvianos.catalogo.application.port.entrada.ConsultarFichaDeNegocio;
import mx.rutaluvianos.catalogo.application.port.entrada.ConsultarNegociosDelDueno;
import mx.rutaluvianos.catalogo.application.port.entrada.CrearNegocio;
import mx.rutaluvianos.catalogo.application.port.entrada.EditarNegocio;
import mx.rutaluvianos.catalogo.application.port.entrada.SolicitarRevisionDeNegocio;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioCategoriasAutorizadas;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDeAdministracionDeNegocio;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDelDueno;
import mx.rutaluvianos.catalogo.application.soporte.OperacionAuditadaDeAdministracionDeNegocio;
import mx.rutaluvianos.catalogo.application.soporte.OperacionAuditadaDeAdministracionDeNegocioTransaccional;
import mx.rutaluvianos.catalogo.application.port.salida.Transaccion;
import mx.rutaluvianos.catalogo.application.port.salida.TransaccionDeAdministracion;
import mx.rutaluvianos.catalogo.application.soporte.FiltroDeRechazosAuditados;
import mx.rutaluvianos.catalogo.application.soporte.FiltroDeRechazosAuditadosConTope;
import mx.rutaluvianos.catalogo.application.soporte.OperacionAuditadaDeAdministracion;
import mx.rutaluvianos.catalogo.application.soporte.OperacionAuditadaDeAdministracionTransaccional;
import mx.rutaluvianos.catalogo.application.soporte.OperacionAuditada;
import mx.rutaluvianos.catalogo.application.soporte.OperacionAuditadaTransaccional;

/**
 * Cableado de los casos de uso: el núcleo no lleva anotaciones de Spring (decisión 191), así que aquí
 * se construyen a mano con los puertos que implementan los adaptadores.
 */
@Configuration
public class ConfiguracionDeCasosDeUso {

    @Bean
    OperacionAuditada operacionAuditada(Transaccion transaccion, RegistroDeAuditoria auditoria) {
        return new OperacionAuditadaTransaccional(transaccion, auditoria);
    }

    @Bean
    AdministrarProductos administrarProductos(OperacionAuditada operacionAuditada, RepositorioNegocios negocios,
            RepositorioProductos productos, RepositorioArticulos articulos, RepositorioValoresDeAtributo valores,
            RepositorioLimitesDePlan limites, RepositorioCategorias categorias, RepositorioCategoriasAutorizadas autorizadas,
            RepositorioAtributosDeCategoria atributos, GeneradorId ids, Reloj reloj, FiltroDeRechazosAuditados rechazos) {
        return new ServicioAdministrarProductos(operacionAuditada, negocios, productos, articulos, valores, limites,
                categorias, autorizadas, atributos, ids, reloj, rechazos);
    }

    @Bean
    AdministrarArticulos administrarArticulos(OperacionAuditada operacionAuditada, RepositorioNegocios negocios,
            RepositorioProductos productos, RepositorioArticulos articulos, RepositorioValoresDeAtributo valores,
            RepositorioLimitesDePlan limites, RepositorioCategorias categorias, RepositorioAtributosDeCategoria atributos,
            GeneradorId ids, Reloj reloj, FiltroDeRechazosAuditados rechazos) {
        return new ServicioAdministrarArticulos(operacionAuditada, negocios, productos, articulos, valores, limites,
                categorias, atributos, ids, reloj, rechazos);
    }

    @Bean
    ListarProductosDelNegocio listarProductosDelNegocio(Transaccion transaccion, RepositorioProductos productos,
            RepositorioArticulos articulos, RepositorioLimitesDePlan limites,
            @Value("${rutaluvianos.listado.maximo}") int maximo) {
        return new ServicioListarProductosDelNegocio(transaccion, productos, articulos, limites, maximo);
    }

    @Bean
    ConsultarProducto consultarProducto(Transaccion transaccion, RepositorioProductos productos,
            RepositorioArticulos articulos, RepositorioValoresDeAtributo valores) {
        return new ServicioConsultarProducto(transaccion, productos, articulos, valores);
    }

    @Bean
    FijarLimitesDePlan fijarLimitesDePlan(OperacionAuditadaDeAdministracionDeNegocio operacionAuditada,
            RepositorioNegocios negocios, RepositorioLimitesDePlan limites, Reloj reloj, FiltroDeRechazosAuditados rechazos) {
        return new ServicioFijarLimitesDePlan(operacionAuditada, negocios, limites, reloj, rechazos);
    }

    @Bean
    OperacionAuditadaDeAdministracion operacionAuditadaDeAdministracion(TransaccionDeAdministracion administracion,
            Transaccion transaccion, RegistroDeAuditoria auditoria) {
        return new OperacionAuditadaDeAdministracionTransaccional(administracion, transaccion, auditoria);
    }

    /** Los mismos topes de rechazos auditados que los demás casos de uso (nada de números en el código). */
    @Bean
    FiltroDeRechazosAuditados filtroDeRechazosAuditados(LimitadorDeTasa limitador,
            @Qualifier("topeDeRechazoRepetido") TopeDeTasa topeDeRechazoRepetido,
            @Qualifier("topeDeRechazosPorUsuario") TopeDeTasa topeDeRechazosPorUsuario) {
        return new FiltroDeRechazosAuditadosConTope(limitador, topeDeRechazoRepetido, topeDeRechazosPorUsuario);
    }

    @Bean
    ConsultarCategorias consultarCategorias(Transaccion transaccion, RepositorioCategorias categorias,
            RepositorioAtributosDeCategoria atributos) {
        return new ServicioConsultarCategorias(transaccion, categorias, atributos);
    }

    @Bean
    AdministrarCategorias administrarCategorias(OperacionAuditadaDeAdministracion operacionAuditada,
            RepositorioCategorias categorias, GeneradorId ids, Reloj reloj, FiltroDeRechazosAuditados rechazos) {
        return new ServicioAdministrarCategorias(operacionAuditada, categorias, ids, reloj, rechazos);
    }

    @Bean
    AdministrarAtributos administrarAtributos(OperacionAuditadaDeAdministracion operacionAuditada,
            RepositorioCategorias categorias, RepositorioAtributosDeCategoria atributos, GeneradorId ids, Reloj reloj,
            FiltroDeRechazosAuditados rechazos) {
        return new ServicioAdministrarAtributos(operacionAuditada, categorias, atributos, ids, reloj, rechazos);
    }

    @Bean
    OperacionAuditadaDeAdministracionDeNegocio operacionAuditadaDeAdministracionDeNegocio(
            TransaccionDeAdministracionDeNegocio administracion, Transaccion transaccion, RegistroDeAuditoria auditoria) {
        return new OperacionAuditadaDeAdministracionDeNegocioTransaccional(administracion, transaccion, auditoria);
    }

    @Bean
    CrearNegocio crearNegocio(OperacionAuditada operacionAuditada, RepositorioNegocios negocios,
            RepositorioCategorias categorias, GeneradorId ids, Reloj reloj, FiltroDeRechazosAuditados rechazos) {
        return new ServicioCrearNegocio(operacionAuditada, negocios, categorias, ids, reloj, rechazos);
    }

    @Bean
    EditarNegocio editarNegocio(OperacionAuditada operacionAuditada, RepositorioNegocios negocios,
            RepositorioCategorias categorias, RepositorioCategoriasAutorizadas autorizadas, GeneradorId ids, Reloj reloj,
            FiltroDeRechazosAuditados rechazos) {
        return new ServicioEditarNegocio(operacionAuditada, negocios, categorias, autorizadas, ids, reloj, rechazos);
    }

    @Bean
    SolicitarRevisionDeNegocio solicitarRevisionDeNegocio(OperacionAuditada operacionAuditada,
            RepositorioNegocios negocios, RepositorioCategorias categorias, RepositorioCategoriasAutorizadas autorizadas,
            Reloj reloj, FiltroDeRechazosAuditados rechazos) {
        return new ServicioSolicitarRevisionDeNegocio(operacionAuditada, negocios, categorias, autorizadas, reloj,
                rechazos);
    }

    @Bean
    ConsultarNegociosDelDueno consultarNegociosDelDueno(Transaccion transaccion, TransaccionDelDueno transaccionDelDueno,
            RepositorioNegocios negocios, @Value("${rutaluvianos.listado.maximo}") int maximo) {
        return new ServicioConsultarNegociosDelDueno(transaccion, transaccionDelDueno, negocios, maximo);
    }

    @Bean
    AdministrarNegocios administrarNegocios(OperacionAuditadaDeAdministracionDeNegocio operacionAuditada,
            TransaccionDeAdministracion administracion, RepositorioNegocios negocios, RepositorioCategorias categorias,
            RepositorioCategoriasAutorizadas autorizadas, GeneradorId ids, Reloj reloj, FiltroDeRechazosAuditados rechazos,
            @Value("${rutaluvianos.listado.maximo}") int maximo) {
        return new ServicioAdministrarNegocios(operacionAuditada, administracion, negocios, categorias, autorizadas, ids,
                reloj, rechazos, maximo);
    }

    @Bean
    ConsultarFichaDeNegocio consultarFichaDeNegocio(Transaccion transaccion, RepositorioNegocios negocios,
            RepositorioCategorias categorias) {
        return new ServicioConsultarFichaDeNegocio(transaccion, negocios, categorias);
    }
}
