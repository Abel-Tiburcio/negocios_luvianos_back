package mx.rutaluvianos.catalogo.application.caso;

import java.time.Instant;
import java.util.AbstractMap.SimpleImmutableEntry;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.AjusteDeStock;
import mx.rutaluvianos.catalogo.application.dto.CambiosDeArticulo;
import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.DatosDeArticuloNuevo;
import mx.rutaluvianos.catalogo.application.dto.ValorDeAtributoSolicitado;
import mx.rutaluvianos.catalogo.application.port.entrada.AdministrarArticulos;
import mx.rutaluvianos.catalogo.application.port.salida.GeneradorId;
import mx.rutaluvianos.catalogo.application.port.salida.Reloj;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioArticulos;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioAtributosDeCategoria;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioCategorias;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioLimitesDePlan;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioNegocios;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioProductos;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioValoresDeAtributo;
import mx.rutaluvianos.catalogo.application.soporte.FiltroDeRechazosAuditados;
import mx.rutaluvianos.catalogo.application.soporte.LecturaDeProductos;
import mx.rutaluvianos.catalogo.application.soporte.OperacionAuditada;
import mx.rutaluvianos.catalogo.domain.error.ArticuloNoEncontrado;
import mx.rutaluvianos.catalogo.domain.error.ErrorDominio;
import mx.rutaluvianos.catalogo.domain.error.NegocioNoEncontrado;
import mx.rutaluvianos.catalogo.domain.error.ProductoNoEncontrado;
import mx.rutaluvianos.catalogo.domain.error.SkuRepetido;
import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;
import mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada;
import mx.rutaluvianos.catalogo.domain.estado.EstadoProducto;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDePublicacion;
import mx.rutaluvianos.catalogo.domain.estado.NivelDeAtributo;
import mx.rutaluvianos.catalogo.domain.evento.EventosDeNegocio;
import mx.rutaluvianos.catalogo.domain.evento.EventosDeNegocio.Llamada;
import mx.rutaluvianos.catalogo.domain.evento.EventosDeProducto;
import mx.rutaluvianos.catalogo.domain.modelo.Articulo;
import mx.rutaluvianos.catalogo.domain.modelo.AtributoDeCategoria;
import mx.rutaluvianos.catalogo.domain.modelo.LimiteDePlan;
import mx.rutaluvianos.catalogo.domain.modelo.Negocio;
import mx.rutaluvianos.catalogo.domain.modelo.Producto;
import mx.rutaluvianos.catalogo.domain.modelo.ValorDeAtributo;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeAcceso;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeLimitesDePlan;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeProductos;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeValoresDeAtributo;
import mx.rutaluvianos.catalogo.domain.valor.AsignacionDeRol;
import mx.rutaluvianos.catalogo.domain.valor.Cantidad;
import mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.valor.MotivoDeDecision;

/**
 * Crea y edita artículos y ajusta su stock. Mismo orden que {@link ServicioAdministrarProductos}: rol en ese negocio antes de
 * abrir nada; dentro de la transacción, negocio, datos (400), plan (409) y la auditoría con el antes y el después. Lo que
 * cuenta unidades contra el plan (crear un artículo, subir el stock) toma el candado del negocio: dos ajustes a la vez no se
 * pisan ni pasan los dos por el último lugar.
 *
 * <p><strong>El stock</strong> nunca es negativo, nunca baja de lo reservado y este paso nunca toca lo reservado. Cada ajuste
 * exige motivo y la versión leída; si dos llegan juntos, uno gana y el otro recibe 409. Después de cada cambio el sistema
 * recalcula el estado del producto: sin unidades en ningún artículo pasa a {@code AGOTADO}, y con alguna vuelve a
 * {@code ACTIVO}.</p>
 */
public final class ServicioAdministrarArticulos implements AdministrarArticulos {

    static final String ACCION_CREAR = "CREAR_ARTICULO";
    static final String ACCION_EDITAR = "EDITAR_ARTICULO";
    static final String ACCION_AJUSTAR_STOCK = "AJUSTAR_STOCK";

    private final OperacionAuditada operacionAuditada;
    private final RepositorioNegocios negocios;
    private final RepositorioProductos productos;
    private final RepositorioArticulos articulos;
    private final RepositorioValoresDeAtributo valores;
    private final RepositorioLimitesDePlan limites;
    private final RepositorioCategorias categorias;
    private final RepositorioAtributosDeCategoria atributos;
    private final GeneradorId ids;
    private final Reloj reloj;
    private final FiltroDeRechazosAuditados rechazos;

    public ServicioAdministrarArticulos(OperacionAuditada operacionAuditada, RepositorioNegocios negocios,
            RepositorioProductos productos, RepositorioArticulos articulos, RepositorioValoresDeAtributo valores,
            RepositorioLimitesDePlan limites, RepositorioCategorias categorias, RepositorioAtributosDeCategoria atributos,
            GeneradorId ids, Reloj reloj, FiltroDeRechazosAuditados rechazos) {
        this.operacionAuditada = Objects.requireNonNull(operacionAuditada);
        this.negocios = Objects.requireNonNull(negocios);
        this.productos = Objects.requireNonNull(productos);
        this.articulos = Objects.requireNonNull(articulos);
        this.valores = Objects.requireNonNull(valores);
        this.limites = Objects.requireNonNull(limites);
        this.categorias = Objects.requireNonNull(categorias);
        this.atributos = Objects.requireNonNull(atributos);
        this.ids = Objects.requireNonNull(ids);
        this.reloj = Objects.requireNonNull(reloj);
        this.rechazos = Objects.requireNonNull(rechazos);
    }

    @Override
    public Articulo crear(ContextoDeLlamada contexto, UUID negocioId, UUID productoId, DatosDeArticuloNuevo datos) {
        AsignacionDeRol[] rol = new AsignacionDeRol[1];
        Producto[] productoAntes = new Producto[1];
        Producto[] productoDespues = new Producto[1];
        return operacionAuditada.ejecutar(
                () -> rol[0] = PoliticaDeAcceso.exigirEscribir(contexto.actor(), negocioId),
                negocioId,
                () -> {
                    Negocio negocio = negocios.buscarBloqueando(negocioId).orElseThrow(NegocioNoEncontrado::new);
                    PoliticaDeProductos.exigirNegocioActivo(negocio);
                    Producto producto = productos.buscar(productoId).orElseThrow(ProductoNoEncontrado::new);
                    productoAntes[0] = producto;
                    Instant ahora = reloj.ahora();
                    Articulo nuevo = Articulo.nuevo(ids.nuevo(), negocioId, productoId, datos.sku(), datos.nombre(),
                            datos.precio(), datos.costo(), datos.stock(), datos.unidadVenta(), ahora);
                    List<ValorDeAtributo> susValores = PoliticaDeValoresDeAtributo.validar(pares(datos.atributos()),
                            LecturaDeProductos.atributosAplicables(categorias, atributos, producto.categoriaId()),
                            NivelDeAtributo.ARTICULO, ids::nuevo);
                    PoliticaDePublicacion.exigirAtributosDelArticulo(producto,
                            LecturaDeProductos.atributosAplicables(categorias, atributos, producto.categoriaId()),
                            LecturaDeProductos.idsConValor(susValores));
                    exigirSkuLibre(negocioId, nuevo.sku(), null);
                    LimiteDePlan plan = PoliticaDeLimitesDePlan.exigirPlan(limites.buscar(negocioId).orElse(null));
                    PoliticaDeLimitesDePlan.exigirQueCabenUnidades(plan, articulos.sumarUnidadesDelNegocio(negocioId),
                            nuevo.stock());
                    articulos.guardar(nuevo);
                    if (!susValores.isEmpty()) {
                        valores.fijarDeArticulo(negocioId, nuevo.id(), susValores, ahora);
                    }
                    productoDespues[0] = recalcular(productoId, ahora);
                    return nuevo;
                },
                creado -> EventosDeProducto.articuloCreado(ACCION_CREAR, llamada(contexto), rol[0].comoTexto(), creado,
                        productoAntes[0], productoDespues[0]),
                rechazo -> rechazo(contexto, ACCION_CREAR, negocioId, rechazo));
    }

    @Override
    public Articulo editar(ContextoDeLlamada contexto, UUID negocioId, UUID articuloId, CambiosDeArticulo cambios,
            Long version) {
        AsignacionDeRol[] rol = new AsignacionDeRol[1];
        Articulo[] antes = new Articulo[1];
        return operacionAuditada.ejecutar(
                () -> rol[0] = PoliticaDeAcceso.exigirEscribir(contexto.actor(), negocioId),
                negocioId,
                () -> {
                    exigirNegocio(negocioId);
                    Articulo actual = articulos.buscar(articuloId).orElseThrow(ArticuloNoEncontrado::new);
                    antes[0] = actual;
                    if (version != null && version != actual.version()) {
                        throw new VersionDesactualizada();
                    }
                    Instant ahora = reloj.ahora();
                    Articulo editado = actual.editar(cambios.sku(), cambios.nombre(), cambios.precio(), cambios.costo(),
                            cambios.unidadVenta(), ahora);
                    List<ValorDeAtributo> nuevosValores = List.of();
                    if (cambios.atributos() != null) {
                        Producto producto = productos.buscar(actual.productoId()).orElseThrow(ProductoNoEncontrado::new);
                        nuevosValores = PoliticaDeValoresDeAtributo.validar(pares(cambios.atributos()),
                                LecturaDeProductos.atributosAplicables(categorias, atributos, producto.categoriaId()),
                                NivelDeAtributo.ARTICULO, ids::nuevo);
                    }
                    exigirSkuLibre(negocioId, editado.sku(), articuloId);
                    Producto suProducto = productos.buscar(actual.productoId()).orElseThrow(ProductoNoEncontrado::new);
                    if (suProducto.estado() != EstadoProducto.BORRADOR) {
                        // Un artículo de un producto ya publicado no se queda sin los atributos obligatorios de su nivel.
                        Set<UUID> conValor = new HashSet<>(LecturaDeProductos.idsConValor(
                                valores.deArticulosDelProducto(suProducto.id()).getOrDefault(articuloId, List.of())));
                        conValor.addAll(LecturaDeProductos.idsConValor(nuevosValores));
                        PoliticaDePublicacion.exigirAtributosDelArticulo(suProducto,
                                LecturaDeProductos.atributosAplicables(categorias, atributos, suProducto.categoriaId()), conValor);
                    }
                    Articulo guardado = articulos.actualizar(editado);
                    if (!nuevosValores.isEmpty()) {
                        valores.fijarDeArticulo(negocioId, articuloId, nuevosValores, ahora);
                    }
                    return guardado;
                },
                guardado -> EventosDeProducto.articuloCambiado(ACCION_EDITAR, llamada(contexto), rol[0].comoTexto(), antes[0],
                        guardado),
                rechazo -> rechazo(contexto, ACCION_EDITAR, negocioId, rechazo));
    }

    @Override
    public Articulo ajustarStock(ContextoDeLlamada contexto, UUID negocioId, UUID articuloId, AjusteDeStock ajuste) {
        AsignacionDeRol[] rol = new AsignacionDeRol[1];
        Articulo[] antes = new Articulo[1];
        Producto[] productoAntes = new Producto[1];
        Producto[] productoDespues = new Producto[1];
        String[] motivo = new String[1];
        return operacionAuditada.ejecutar(
                () -> rol[0] = PoliticaDeAcceso.exigirEscribir(contexto.actor(), negocioId),
                negocioId,
                () -> {
                    negocios.buscarBloqueando(negocioId).orElseThrow(NegocioNoEncontrado::new);
                    Articulo actual = articulos.buscar(articuloId).orElseThrow(ArticuloNoEncontrado::new);
                    antes[0] = actual;
                    // Primero lo que está mal escrito (400), después lo que ya no está vigente (409).
                    motivo[0] = MotivoDeDecision.de(ajuste.motivo(), "el motivo del ajuste").texto();
                    if (ajuste.version() == null) {
                        throw new SolicitudDeCatalogoInvalida("Falta la versión del artículo que se leyó");
                    }
                    int pedido = Cantidad.entera(ajuste.stock(), "el stock");
                    if (ajuste.version() != actual.version()) {
                        throw new VersionDesactualizada();
                    }
                    Instant ahora = reloj.ahora();
                    Articulo nuevo = actual.conStock(ajuste.stock(), ahora);
                    long sube = (long) pedido - actual.stock();
                    if (sube > 0) {
                        LimiteDePlan plan = PoliticaDeLimitesDePlan.exigirPlan(limites.buscar(negocioId).orElse(null));
                        PoliticaDeLimitesDePlan.exigirQueCabenUnidades(plan, articulos.sumarUnidadesDelNegocio(negocioId), sube);
                    }
                    // El estado de ANTES se lee antes de tocar el artículo: el disparador de la base puede moverlo al escribirlo.
                    productoAntes[0] = productos.buscar(actual.productoId()).orElseThrow(ProductoNoEncontrado::new);
                    Articulo guardado = articulos.actualizar(nuevo);
                    productoDespues[0] = recalcular(actual.productoId(), ahora);
                    return guardado;
                },
                guardado -> EventosDeProducto.stockAjustado(ACCION_AJUSTAR_STOCK, llamada(contexto), rol[0].comoTexto(),
                        antes[0], guardado, motivo[0], productoAntes[0], productoDespues[0]),
                rechazo -> rechazo(contexto, ACCION_AJUSTAR_STOCK, negocioId, rechazo));
    }

    /** {@code AGOTADO} lo calcula el sistema: con algún artículo con stock el producto publicado es {@code ACTIVO}, sin ninguno {@code AGOTADO}. */
    private Producto recalcular(UUID productoId, Instant ahora) {
        // Se relee: el disparador de la base ya pudo mover el estado y subir la versión al escribir el stock.
        Producto producto = productos.releer(productoId).orElseThrow(ProductoNoEncontrado::new);
        Producto debeQuedar = producto.conDisponibilidad(articulos.hayStock(producto.id()), ahora);
        return debeQuedar.equals(producto) ? producto : productos.actualizar(debeQuedar);
    }

    private void exigirNegocio(UUID negocioId) {
        if (!negocios.existe(negocioId)) {
            throw new NegocioNoEncontrado();
        }
    }

    private void exigirSkuLibre(UUID negocioId, String sku, UUID exceptoId) {
        if (articulos.existeSku(negocioId, sku, exceptoId)) {
            throw new SkuRepetido();
        }
    }

    private static List<Map.Entry<UUID, String>> pares(List<ValorDeAtributoSolicitado> pedidos) {
        List<Map.Entry<UUID, String>> pares = new ArrayList<>();
        if (pedidos == null) {
            return pares;
        }
        for (ValorDeAtributoSolicitado pedido : pedidos) {
            if (pedido == null) {
                throw new SolicitudDeCatalogoInvalida("La lista de atributos trae un elemento vacío");
            }
            pares.add(new SimpleImmutableEntry<>(pedido.atributoId(), pedido.valor()));
        }
        return pares;
    }

    private Llamada llamada(ContextoDeLlamada contexto) {
        return new Llamada(contexto.actor().usuarioId(), contexto.origen(), contexto.ip(), contexto.userAgent(), reloj.ahora());
    }

    private EventoDeAuditoria rechazo(ContextoDeLlamada contexto, String accion, UUID negocioId, ErrorDominio motivo) {
        if (!rechazos.anotar(contexto.actor().usuarioId(), "%s:%s".formatted(accion, negocioId),
                motivo.getClass().getSimpleName())) {
            return null;
        }
        return EventosDeNegocio.rechazo(accion, EventosDeProducto.ENTIDAD_ARTICULO, llamada(contexto), negocioId, motivo);
    }
}
