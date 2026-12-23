package mx.rutaluvianos.catalogo.application.caso;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.CambiosDeProducto;
import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.DatosDeArticuloNuevo;
import mx.rutaluvianos.catalogo.application.dto.DatosDeProductoNuevo;
import mx.rutaluvianos.catalogo.application.dto.ProductoConArticulos;
import mx.rutaluvianos.catalogo.application.dto.ValorDeAtributoSolicitado;
import mx.rutaluvianos.catalogo.application.port.entrada.AdministrarProductos;
import mx.rutaluvianos.catalogo.application.port.salida.GeneradorId;
import mx.rutaluvianos.catalogo.application.port.salida.Reloj;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioArticulos;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioAtributosDeCategoria;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioCategorias;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioCategoriasAutorizadas;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioLimitesDePlan;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioNegocios;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioProductos;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioValoresDeAtributo;
import mx.rutaluvianos.catalogo.application.soporte.FiltroDeRechazosAuditados;
import mx.rutaluvianos.catalogo.application.soporte.LecturaDeProductos;
import mx.rutaluvianos.catalogo.application.soporte.OperacionAuditada;
import mx.rutaluvianos.catalogo.domain.error.ErrorDominio;
import mx.rutaluvianos.catalogo.domain.error.NegocioNoEncontrado;
import mx.rutaluvianos.catalogo.domain.error.ProductoNoEncontrado;
import mx.rutaluvianos.catalogo.domain.error.SkuRepetido;
import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;
import mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada;
import mx.rutaluvianos.catalogo.domain.estado.EstadoProducto;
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
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeCategoriaDeNegocio;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeLimitesDePlan;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeProductos;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDePublicacion;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeValoresDeAtributo;
import mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.valor.AsignacionDeRol;

/**
 * Crea, edita, publica, pausa y reactiva productos. Orden de cada operación: (1) el rol EN ESE negocio, antes de abrir nada
 * (sin rol: el mismo 403 exista o no el negocio); (2) dentro de la transacción del negocio, el negocio (404 solo para quien
 * tiene rol) y, si lo que se hace pone algo a la venta, que esté {@code ACTIVO}; (3) los datos (400), la categoría (403) y el
 * plan (409); (4) la auditoría con el antes y el después. Si la auditoría falla, todo se deshace. Un rechazo también deja rastro,
 * con tope.
 *
 * <p>Lo que cuenta productos o unidades contra el plan (crear, publicar, reactivar) toma el candado del negocio
 * ({@link RepositorioNegocios#buscarBloqueando}): dos altas a la vez no pasan las dos por el último lugar. El estado
 * {@code AGOTADO} nunca lo marca el negocio: lo calcula el sistema con el stock.</p>
 */
public final class ServicioAdministrarProductos implements AdministrarProductos {

    static final String ACCION_CREAR = "CREAR_PRODUCTO_BORRADOR";
    static final String ACCION_EDITAR = "EDITAR_PRODUCTO";
    static final String ACCION_PUBLICAR = "PUBLICAR_PRODUCTO";
    static final String ACCION_PAUSAR = "PAUSAR_PRODUCTO";
    static final String ACCION_REACTIVAR = "REACTIVAR_PRODUCTO";

    private final OperacionAuditada operacionAuditada;
    private final RepositorioNegocios negocios;
    private final RepositorioProductos productos;
    private final RepositorioArticulos articulos;
    private final RepositorioValoresDeAtributo valores;
    private final RepositorioLimitesDePlan limites;
    private final RepositorioCategorias categorias;
    private final RepositorioCategoriasAutorizadas autorizadas;
    private final RepositorioAtributosDeCategoria atributos;
    private final GeneradorId ids;
    private final Reloj reloj;
    private final FiltroDeRechazosAuditados rechazos;

    public ServicioAdministrarProductos(OperacionAuditada operacionAuditada, RepositorioNegocios negocios,
            RepositorioProductos productos, RepositorioArticulos articulos, RepositorioValoresDeAtributo valores,
            RepositorioLimitesDePlan limites, RepositorioCategorias categorias,
            RepositorioCategoriasAutorizadas autorizadas, RepositorioAtributosDeCategoria atributos, GeneradorId ids,
            Reloj reloj, FiltroDeRechazosAuditados rechazos) {
        this.operacionAuditada = Objects.requireNonNull(operacionAuditada);
        this.negocios = Objects.requireNonNull(negocios);
        this.productos = Objects.requireNonNull(productos);
        this.articulos = Objects.requireNonNull(articulos);
        this.valores = Objects.requireNonNull(valores);
        this.limites = Objects.requireNonNull(limites);
        this.categorias = Objects.requireNonNull(categorias);
        this.autorizadas = Objects.requireNonNull(autorizadas);
        this.atributos = Objects.requireNonNull(atributos);
        this.ids = Objects.requireNonNull(ids);
        this.reloj = Objects.requireNonNull(reloj);
        this.rechazos = Objects.requireNonNull(rechazos);
    }

    // ------------------------------------------------------------------------------------------------------- crear

    @Override
    public ProductoConArticulos crear(ContextoDeLlamada contexto, UUID negocioId, DatosDeProductoNuevo datos) {
        AsignacionDeRol[] rol = new AsignacionDeRol[1];
        return operacionAuditada.ejecutar(
                () -> rol[0] = PoliticaDeAcceso.exigirEscribir(contexto.actor(), negocioId),
                negocioId,
                () -> {
                    Negocio negocio = negocios.buscarBloqueando(negocioId).orElseThrow(NegocioNoEncontrado::new);
                    PoliticaDeProductos.exigirNegocioActivo(negocio);
                    Instant ahora = reloj.ahora();
                    Producto producto = Producto.borrador(ids.nuevo(), negocioId, datos.categoriaId(), datos.nombre(),
                            datos.descripcion(), datos.pesoKg(), datos.altoCm(), datos.anchoCm(), datos.largoCm(),
                            Boolean.TRUE.equals(datos.esFragil()), Boolean.TRUE.equals(datos.requiereRefrigeracion()), ahora);
                    List<DatosDeArticuloNuevo> pedidos = sinNulos(datos.articulos(), "artículos");
                    List<Articulo> nuevos = new ArrayList<>();
                    for (DatosDeArticuloNuevo pedido : pedidos) {
                        nuevos.add(Articulo.nuevo(ids.nuevo(), negocioId, producto.id(), pedido.sku(), pedido.nombre(),
                                pedido.precio(), pedido.costo(), pedido.stock(), pedido.unidadVenta(), ahora));
                    }
                    exigirSkusDistintos(nuevos);
                    if (producto.categoriaId() != null) {
                        PoliticaDeCategoriaDeNegocio.exigirElegible(producto.categoriaId(), categorias::buscar,
                                autorizadas.idsDe(negocioId));
                    }
                    List<AtributoDeCategoria> aplicables = LecturaDeProductos.atributosAplicables(categorias, atributos,
                            producto.categoriaId());
                    List<ValorDeAtributo> valoresDelProducto = PoliticaDeValoresDeAtributo.validar(
                            pares(datos.atributos()), aplicables, NivelDeAtributo.PRODUCTO, ids::nuevo);
                    Map<UUID, List<ValorDeAtributo>> valoresPorArticulo = new HashMap<>();
                    for (int i = 0; i < nuevos.size(); i++) {
                        valoresPorArticulo.put(nuevos.get(i).id(), PoliticaDeValoresDeAtributo.validar(
                                pares(pedidos.get(i).atributos()), aplicables, NivelDeAtributo.ARTICULO, ids::nuevo));
                    }
                    LimiteDePlan plan = PoliticaDeLimitesDePlan.exigirPlan(limites.buscar(negocioId).orElse(null));
                    PoliticaDeLimitesDePlan.exigirQueCabeUnProducto(plan, productos.contarDelNegocio(negocioId));
                    long unidades = nuevos.stream().mapToLong(Articulo::stock).sum();
                    if (unidades > 0) {
                        PoliticaDeLimitesDePlan.exigirQueCabenUnidades(plan, articulos.sumarUnidadesDelNegocio(negocioId), unidades);
                    }
                    productos.guardar(producto);
                    for (Articulo articulo : nuevos) {
                        exigirSkuLibre(negocioId, articulo.sku(), null);
                        articulos.guardar(articulo);
                    }
                    if (!valoresDelProducto.isEmpty()) {
                        valores.fijarDeProducto(negocioId, producto.id(), valoresDelProducto, ahora);
                    }
                    valoresPorArticulo.forEach((articuloId, deArticulo) -> {
                        if (!deArticulo.isEmpty()) {
                            valores.fijarDeArticulo(negocioId, articuloId, deArticulo, ahora);
                        }
                    });
                    return new ProductoConArticulos(producto, nuevos, valoresDelProducto, valoresPorArticulo);
                },
                creado -> EventosDeProducto.productoCreado(ACCION_CREAR, llamada(contexto), rol[0].comoTexto(),
                        creado.producto(), creado.articulos()),
                rechazo -> rechazo(contexto, ACCION_CREAR, negocioId, rechazo));
    }

    // ------------------------------------------------------------------------------------------------------ editar

    @Override
    public ProductoConArticulos editar(ContextoDeLlamada contexto, UUID negocioId, UUID productoId, CambiosDeProducto cambios,
            Long version) {
        AsignacionDeRol[] rol = new AsignacionDeRol[1];
        Producto[] antes = new Producto[1];
        return operacionAuditada.ejecutar(
                () -> rol[0] = PoliticaDeAcceso.exigirEscribir(contexto.actor(), negocioId),
                negocioId,
                () -> {
                    Producto actual = productoDelNegocio(negocioId, productoId);
                    antes[0] = actual;
                    exigirVersion(version, actual.version());
                    Instant ahora = reloj.ahora();
                    Producto editado = actual.editar(cambios.nombre(), cambios.descripcion(), cambios.categoriaId(),
                            cambios.pesoKg(), cambios.altoCm(), cambios.anchoCm(), cambios.largoCm(), cambios.esFragil(),
                            cambios.requiereRefrigeracion(), ahora);
                    boolean cambiaDeCategoria = cambios.categoriaId() != null && !cambios.categoriaId().equals(actual.categoriaId());
                    if (cambiaDeCategoria) {
                        PoliticaDeCategoriaDeNegocio.exigirElegible(cambios.categoriaId(), categorias::buscar,
                                autorizadas.idsDe(negocioId));
                    }
                    List<AtributoDeCategoria> aplicables = LecturaDeProductos.atributosAplicables(categorias, atributos,
                            editado.categoriaId());
                    List<ValorDeAtributo> nuevosValores = cambios.atributos() == null ? List.of()
                            : PoliticaDeValoresDeAtributo.validar(pares(cambios.atributos()), aplicables,
                                    NivelDeAtributo.PRODUCTO, ids::nuevo);
                    Producto guardado = productos.actualizar(editado);
                    if (!nuevosValores.isEmpty()) {
                        valores.fijarDeProducto(negocioId, productoId, nuevosValores, ahora);
                    }
                    ProductoConArticulos completo = LecturaDeProductos.completo(articulos, valores, guardado);
                    if (cambiaDeCategoria && guardado.estado() != EstadoProducto.BORRADOR) {
                        // Un producto ya publicado no puede quedarse sin los atributos obligatorios de su nueva categoría.
                        PoliticaDePublicacion.exigirPublicable(guardado, completo.articulos(), aplicables,
                                LecturaDeProductos.idsConValor(completo.valoresDelProducto()),
                                LecturaDeProductos.idsConValorPorArticulo(completo.valoresPorArticulo()), false);
                    }
                    return completo;
                },
                resultado -> EventosDeProducto.productoCambiado(ACCION_EDITAR, llamada(contexto), rol[0].comoTexto(), antes[0],
                        resultado.producto()),
                rechazo -> rechazo(contexto, ACCION_EDITAR, negocioId, rechazo));
    }

    // -------------------------------------------------------------------------------------------- estados del producto

    @Override
    public ProductoConArticulos publicar(ContextoDeLlamada contexto, UUID negocioId, UUID productoId, Long version) {
        AsignacionDeRol[] rol = new AsignacionDeRol[1];
        Producto[] antes = new Producto[1];
        return operacionAuditada.ejecutar(
                () -> rol[0] = PoliticaDeAcceso.exigirEscribir(contexto.actor(), negocioId),
                negocioId,
                () -> {
                    Negocio negocio = negocios.buscarBloqueando(negocioId).orElseThrow(NegocioNoEncontrado::new);
                    PoliticaDeProductos.exigirNegocioActivo(negocio);
                    Producto actual = productos.buscar(productoId).orElseThrow(ProductoNoEncontrado::new);
                    antes[0] = actual;
                    exigirVersion(version, actual.version());
                    Producto publicado = actual.publicar(reloj.ahora());
                    if (publicado.categoriaId() != null) {
                        PoliticaDeCategoriaDeNegocio.exigirElegible(publicado.categoriaId(), categorias::buscar,
                                autorizadas.idsDe(negocioId));
                    }
                    ProductoConArticulos completo = LecturaDeProductos.completo(articulos, valores, publicado);
                    PoliticaDePublicacion.exigirPublicable(publicado, completo.articulos(),
                            LecturaDeProductos.atributosAplicables(categorias, atributos, publicado.categoriaId()),
                            LecturaDeProductos.idsConValor(completo.valoresDelProducto()),
                            LecturaDeProductos.idsConValorPorArticulo(completo.valoresPorArticulo()), true);
                    return new ProductoConArticulos(productos.actualizar(publicado), completo.articulos(),
                            completo.valoresDelProducto(), completo.valoresPorArticulo());
                },
                resultado -> EventosDeProducto.productoCambiado(ACCION_PUBLICAR, llamada(contexto), rol[0].comoTexto(),
                        antes[0], resultado.producto()),
                rechazo -> rechazo(contexto, ACCION_PUBLICAR, negocioId, rechazo));
    }

    @Override
    public ProductoConArticulos pausar(ContextoDeLlamada contexto, UUID negocioId, UUID productoId, Long version) {
        AsignacionDeRol[] rol = new AsignacionDeRol[1];
        Producto[] antes = new Producto[1];
        return operacionAuditada.ejecutar(
                () -> rol[0] = PoliticaDeAcceso.exigirEscribir(contexto.actor(), negocioId),
                negocioId,
                () -> {
                    Producto actual = productoDelNegocio(negocioId, productoId);
                    antes[0] = actual;
                    exigirVersion(version, actual.version());
                    Producto pausado = productos.actualizar(actual.pausar(reloj.ahora()));
                    return LecturaDeProductos.completo(articulos, valores, pausado);
                },
                resultado -> EventosDeProducto.productoCambiado(ACCION_PAUSAR, llamada(contexto), rol[0].comoTexto(), antes[0],
                        resultado.producto()),
                rechazo -> rechazo(contexto, ACCION_PAUSAR, negocioId, rechazo));
    }

    @Override
    public ProductoConArticulos reactivar(ContextoDeLlamada contexto, UUID negocioId, UUID productoId, Long version) {
        AsignacionDeRol[] rol = new AsignacionDeRol[1];
        Producto[] antes = new Producto[1];
        return operacionAuditada.ejecutar(
                () -> rol[0] = PoliticaDeAcceso.exigirEscribir(contexto.actor(), negocioId),
                negocioId,
                () -> {
                    Negocio negocio = negocios.buscarBloqueando(negocioId).orElseThrow(NegocioNoEncontrado::new);
                    PoliticaDeProductos.exigirNegocioActivo(negocio);
                    Producto actual = productos.buscar(productoId).orElseThrow(ProductoNoEncontrado::new);
                    antes[0] = actual;
                    exigirVersion(version, actual.version());
                    Producto reactivado = actual.reactivar(articulos.hayStock(productoId), reloj.ahora());
                    if (reactivado.categoriaId() != null) {
                        // La categoría pudo cerrarse o prohibirse mientras estaba pausado.
                        PoliticaDeCategoriaDeNegocio.exigirElegible(reactivado.categoriaId(), categorias::buscar,
                                autorizadas.idsDe(negocioId));
                    }
                    return LecturaDeProductos.completo(articulos, valores, productos.actualizar(reactivado));
                },
                resultado -> EventosDeProducto.productoCambiado(ACCION_REACTIVAR, llamada(contexto), rol[0].comoTexto(),
                        antes[0], resultado.producto()),
                rechazo -> rechazo(contexto, ACCION_REACTIVAR, negocioId, rechazo));
    }

    // --------------------------------------------------------------------------------------------------- utilidades

    /** El producto de ese negocio: 404 si el negocio no existe (solo lo ve quien ya tiene rol) o si el producto no es suyo. */
    private Producto productoDelNegocio(UUID negocioId, UUID productoId) {
        if (!negocios.existe(negocioId)) {
            throw new NegocioNoEncontrado();
        }
        return productos.buscar(productoId).orElseThrow(ProductoNoEncontrado::new);
    }

    private static void exigirVersion(Long pedida, long vigente) {
        if (pedida != null && pedida != vigente) {
            throw new VersionDesactualizada();
        }
    }

    private void exigirSkuLibre(UUID negocioId, String sku, UUID exceptoId) {
        if (articulos.existeSku(negocioId, sku, exceptoId)) {
            throw new SkuRepetido();
        }
    }

    private static void exigirSkusDistintos(List<Articulo> nuevos) {
        Set<String> vistos = new HashSet<>();
        for (Articulo articulo : nuevos) {
            if (!vistos.add(articulo.claveDeSku())) {
                throw new SkuRepetido();
            }
        }
    }

    private static <T> List<T> sinNulos(List<T> lista, String queEs) {
        if (lista == null) {
            return List.of();
        }
        if (lista.stream().anyMatch(Objects::isNull)) {
            throw new SolicitudDeCatalogoInvalida("La lista de %s trae un elemento vacío".formatted(queEs));
        }
        return lista;
    }

    private static List<Map.Entry<UUID, String>> pares(List<ValorDeAtributoSolicitado> pedidos) {
        List<Map.Entry<UUID, String>> pares = new ArrayList<>();
        for (ValorDeAtributoSolicitado pedido : sinNulos(pedidos, "atributos")) {
            pares.add(new java.util.AbstractMap.SimpleImmutableEntry<>(pedido.atributoId(), pedido.valor()));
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
        return EventosDeNegocio.rechazo(accion, EventosDeProducto.ENTIDAD_PRODUCTO, llamada(contexto), negocioId, motivo);
    }
}
