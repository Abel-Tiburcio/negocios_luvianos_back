package mx.rutaluvianos.catalogo.application.caso;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.dto.ContextoDeLlamada;
import mx.rutaluvianos.catalogo.application.dto.ImagenRecompuesta;
import mx.rutaluvianos.catalogo.application.dto.ImagenesDelProducto;
import mx.rutaluvianos.catalogo.application.port.entrada.AdministrarImagenes;
import mx.rutaluvianos.catalogo.application.port.salida.AlmacenDeImagenes;
import mx.rutaluvianos.catalogo.application.port.salida.GeneradorId;
import mx.rutaluvianos.catalogo.application.port.salida.ProcesadorDeImagenes;
import mx.rutaluvianos.catalogo.application.port.salida.Reloj;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioImagenes;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioLimitesDePlan;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioNegocios;
import mx.rutaluvianos.catalogo.application.port.salida.RepositorioProductos;
import mx.rutaluvianos.catalogo.application.port.salida.Transaccion;
import mx.rutaluvianos.catalogo.application.soporte.FiltroDeRechazosAuditados;
import mx.rutaluvianos.catalogo.application.soporte.OperacionAuditada;
import mx.rutaluvianos.catalogo.domain.error.ErrorDominio;
import mx.rutaluvianos.catalogo.domain.error.ImagenInvalida;
import mx.rutaluvianos.catalogo.domain.error.ImagenNoEncontrada;
import mx.rutaluvianos.catalogo.domain.error.NegocioNoEncontrado;
import mx.rutaluvianos.catalogo.domain.error.ProductoNoEncontrado;
import mx.rutaluvianos.catalogo.domain.error.SolicitudDeCatalogoInvalida;
import mx.rutaluvianos.catalogo.domain.error.VersionDesactualizada;
import mx.rutaluvianos.catalogo.domain.estado.TamanoDeImagen;
import mx.rutaluvianos.catalogo.domain.evento.EventosDeImagen;
import mx.rutaluvianos.catalogo.domain.evento.EventosDeNegocio;
import mx.rutaluvianos.catalogo.domain.evento.EventosDeNegocio.Llamada;
import mx.rutaluvianos.catalogo.domain.modelo.ImagenProducto;
import mx.rutaluvianos.catalogo.domain.modelo.LimiteDePlan;
import mx.rutaluvianos.catalogo.domain.modelo.Negocio;
import mx.rutaluvianos.catalogo.domain.modelo.Producto;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeAcceso;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeImagenes;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeLimitesDePlan;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeProductos;
import mx.rutaluvianos.catalogo.domain.valor.AsignacionDeRol;
import mx.rutaluvianos.catalogo.domain.valor.EventoDeAuditoria;
import mx.rutaluvianos.catalogo.domain.valor.RutaDeImagen;

/**
 * Sube, borra, reordena y marca la principal de las fotos de un producto (docs/84 §5.2; docs/90 F1 a F17 y F21 a F25). Mismo orden
 * que los demás casos: rol en ese negocio antes de abrir nada; dentro de la transacción, negocio, producto, plan (409) y la
 * auditoría con el antes y el después.
 *
 * <p><strong>Subir:</strong> la foto se recompone (decodificar, reducir, codificar) <em>antes</em> de abrir la transacción y sin
 * conexión de base tomada: es lo caro y tiene su propio tope de concurrencia. Ya con el candado del negocio se comprueba el
 * plan y el tope de 5, se escriben los tres archivos y la fila; si algo falla después (auditoría, confirmación, disco) la
 * transacción se deshace y los archivos de esta subida se borran: nunca quedan archivos huérfanos de una operación cancelada.</p>
 *
 * <p><strong>Borrar:</strong> los archivos se borran DESPUÉS de confirmar. Si la auditoría falla, la foto sigue entera.</p>
 *
 * <p>Todo lo que cambia fotos sube la versión del producto, y todo toma el candado del negocio: la fila de fotos (orden 1 a n,
 * una sola principal) la deja exacta aunque lleguen varias a la vez.</p>
 */
public final class ServicioAdministrarImagenes implements AdministrarImagenes {

    static final String ACCION_SUBIR = "SUBIR_IMAGEN";
    static final String ACCION_BORRAR = "BORRAR_IMAGEN";
    static final String ACCION_REORDENAR = "REORDENAR_IMAGENES";
    static final String ACCION_MARCAR_PRINCIPAL = "MARCAR_IMAGEN_PRINCIPAL";

    private static final System.Logger REGISTRO = System.getLogger(ServicioAdministrarImagenes.class.getName());

    private final OperacionAuditada operacionAuditada;
    private final Transaccion transaccion;
    private final RepositorioNegocios negocios;
    private final RepositorioProductos productos;
    private final RepositorioImagenes imagenes;
    private final RepositorioLimitesDePlan limites;
    private final AlmacenDeImagenes almacen;
    private final ProcesadorDeImagenes procesador;
    private final GeneradorId ids;
    private final Reloj reloj;
    private final FiltroDeRechazosAuditados rechazos;
    private final long entradaMaximaEnBytes;

    public ServicioAdministrarImagenes(OperacionAuditada operacionAuditada, Transaccion transaccion, RepositorioNegocios negocios,
            RepositorioProductos productos, RepositorioImagenes imagenes, RepositorioLimitesDePlan limites,
            AlmacenDeImagenes almacen, ProcesadorDeImagenes procesador, GeneradorId ids, Reloj reloj,
            FiltroDeRechazosAuditados rechazos, long entradaMaximaEnBytes) {
        this.operacionAuditada = Objects.requireNonNull(operacionAuditada);
        this.transaccion = Objects.requireNonNull(transaccion);
        this.negocios = Objects.requireNonNull(negocios);
        this.productos = Objects.requireNonNull(productos);
        this.imagenes = Objects.requireNonNull(imagenes);
        this.limites = Objects.requireNonNull(limites);
        this.almacen = Objects.requireNonNull(almacen);
        this.procesador = Objects.requireNonNull(procesador);
        this.ids = Objects.requireNonNull(ids);
        this.reloj = Objects.requireNonNull(reloj);
        this.rechazos = Objects.requireNonNull(rechazos);
        if (entradaMaximaEnBytes <= 0) {
            throw new IllegalArgumentException("El peso máximo de entrada tiene que ser mayor que cero");
        }
        this.entradaMaximaEnBytes = entradaMaximaEnBytes;
    }

    @Override
    public ImagenProducto subir(ContextoDeLlamada contexto, UUID negocioId, UUID productoId, byte[] contenido) {
        AsignacionDeRol[] rol = new AsignacionDeRol[1];
        ImagenRecompuesta[] recompuesta = new ImagenRecompuesta[1];
        int[] fotos = new int[2];
        List<String> escritas = new ArrayList<>();
        try {
            return operacionAuditada.ejecutar(
                    () -> {
                        rol[0] = PoliticaDeAcceso.exigirEscribir(contexto.actor(), negocioId);
                        // Lo caro se hace con el rol ya comprobado y SIN transacción ni conexión de base tomadas.
                        recompuesta[0] = recomponer(contenido);
                    },
                    negocioId,
                    () -> {
                        Negocio negocio = negocios.buscarBloqueando(negocioId).orElseThrow(NegocioNoEncontrado::new);
                        PoliticaDeProductos.exigirNegocioActivo(negocio);
                        productos.buscar(productoId).orElseThrow(ProductoNoEncontrado::new);
                        List<ImagenProducto> actuales = imagenes.listarDeProducto(productoId);
                        LimiteDePlan plan = PoliticaDeLimitesDePlan.exigirPlan(limites.buscar(negocioId).orElse(null));
                        PoliticaDeImagenes.exigirQueCabeOtra(plan, actuales.size());
                        Instant ahora = reloj.ahora();
                        UUID imagenId = ids.nuevo();
                        ImagenProducto nueva = ImagenProducto.nueva(imagenId, negocioId, productoId, actuales.size() + 1,
                                actuales.isEmpty(), recompuesta[0].de(TamanoDeImagen.LADO_200).length,
                                recompuesta[0].de(TamanoDeImagen.LADO_600).length,
                                recompuesta[0].de(TamanoDeImagen.LADO_1200).length, ahora);
                        escribir(nueva, recompuesta[0], escritas);
                        imagenes.guardar(nueva);
                        productos.registrarCambioDeFotos(productoId, null, ahora);
                        fotos[0] = actuales.size();
                        fotos[1] = actuales.size() + 1;
                        return nueva;
                    },
                    creada -> EventosDeImagen.subida(ACCION_SUBIR, llamada(contexto), rol[0].comoTexto(), fotos[0], creada,
                            fotos[1]),
                    rechazo -> rechazo(contexto, ACCION_SUBIR, negocioId, rechazo));
        } catch (RuntimeException fallo) {
            // Una subida cancelada (rechazo, auditoría, disco, confirmación) no deja archivos: solo los de ESTA llamada.
            limpiar(escritas);
            throw fallo;
        }
    }

    @Override
    public ImagenesDelProducto listar(ContextoDeLlamada contexto, UUID negocioId, UUID productoId) {
        PoliticaDeAcceso.exigirLeer(contexto.actor(), negocioId);
        return transaccion.ejecutarEnNegocio(negocioId, () -> {
            Producto producto = productos.buscar(productoId).orElseThrow(ProductoNoEncontrado::new);
            return new ImagenesDelProducto(producto.version(), imagenes.listarDeProducto(productoId));
        });
    }

    @Override
    public ImagenesDelProducto borrar(ContextoDeLlamada contexto, UUID negocioId, UUID productoId, UUID imagenId) {
        AsignacionDeRol[] rol = new AsignacionDeRol[1];
        List<ImagenProducto> antes = new ArrayList<>();
        ImagenProducto[] borrada = new ImagenProducto[1];
        UUID[] principalDespues = new UUID[1];
        ImagenesDelProducto resultado = operacionAuditada.ejecutar(
                () -> rol[0] = PoliticaDeAcceso.exigirEscribir(contexto.actor(), negocioId),
                negocioId,
                () -> {
                    // Borrar también se permite en un negocio suspendido: solo se exige que exista.
                    negocios.buscarBloqueando(negocioId).orElseThrow(NegocioNoEncontrado::new);
                    productos.buscar(productoId).orElseThrow(ProductoNoEncontrado::new);
                    antes.clear();
                    antes.addAll(imagenes.listarDeProducto(productoId));
                    borrada[0] = antes.stream().filter(i -> i.id().equals(imagenId)).findFirst()
                            .orElseThrow(ImagenNoEncontrada::new);
                    imagenes.borrarYRenumerar(productoId, imagenId);
                    Producto producto = productos.registrarCambioDeFotos(productoId, null, reloj.ahora());
                    List<ImagenProducto> despues = imagenes.listarDeProducto(productoId);
                    principalDespues[0] = despues.stream().filter(ImagenProducto::principal).map(ImagenProducto::id)
                            .findFirst().orElse(null);
                    return new ImagenesDelProducto(producto.version(), despues);
                },
                hecho -> EventosDeImagen.borrada(ACCION_BORRAR, llamada(contexto), rol[0].comoTexto(), antes.size(),
                        borrada[0], hecho.imagenes().size(), principalDespues[0]),
                rechazo -> rechazo(contexto, ACCION_BORRAR, negocioId, rechazo));
        // Ya confirmado: ahora sí se borran los archivos. Si fallara el borrado, la foto ya no existe y solo sobra espacio.
        limpiar(borrada[0].rutas());
        return resultado;
    }

    @Override
    public ImagenesDelProducto reordenar(ContextoDeLlamada contexto, UUID negocioId, UUID productoId, List<UUID> orden,
            Long version) {
        return cambiarFila(contexto, negocioId, productoId, ACCION_REORDENAR, version, true, actuales -> {
            if (version == null) {
                throw new SolicitudDeCatalogoInvalida("Falta la versión del producto que se leyó");
            }
            List<UUID> pedido = PoliticaDeImagenes.exigirOrdenCompleto(actuales, orden);
            UUID principal = actuales.stream().filter(ImagenProducto::principal).map(ImagenProducto::id).findFirst()
                    .orElseThrow();
            return new Cambio(pedido, principal);
        });
    }

    @Override
    public ImagenesDelProducto marcarPrincipal(ContextoDeLlamada contexto, UUID negocioId, UUID productoId, UUID imagenId,
            Long version) {
        return cambiarFila(contexto, negocioId, productoId, ACCION_MARCAR_PRINCIPAL, version, false, actuales -> {
            if (actuales.stream().noneMatch(i -> i.id().equals(imagenId))) {
                throw new ImagenNoEncontrada();
            }
            return new Cambio(actuales.stream().map(ImagenProducto::id).toList(), imagenId);
        });
    }

    /** El orden y la principal con que deben quedar las fotos. */
    private record Cambio(List<UUID> orden, UUID principalId) {
    }

    private ImagenesDelProducto cambiarFila(ContextoDeLlamada contexto, UUID negocioId, UUID productoId, String accion,
            Long version, boolean versionObligatoria, java.util.function.Function<List<ImagenProducto>, Cambio> decidir) {
        AsignacionDeRol[] rol = new AsignacionDeRol[1];
        List<ImagenProducto> antes = new ArrayList<>();
        return operacionAuditada.ejecutar(
                () -> rol[0] = PoliticaDeAcceso.exigirEscribir(contexto.actor(), negocioId),
                negocioId,
                () -> {
                    negocios.buscarBloqueando(negocioId).orElseThrow(NegocioNoEncontrado::new);
                    Producto producto = productos.buscar(productoId).orElseThrow(ProductoNoEncontrado::new);
                    antes.clear();
                    antes.addAll(imagenes.listarDeProducto(productoId));
                    // Primero lo que está mal escrito (400), después lo que ya no está vigente (409).
                    Cambio cambio = decidir.apply(antes);
                    if (version != null && version != producto.version()) {
                        throw new VersionDesactualizada();
                    }
                    Instant ahora = reloj.ahora();
                    List<ImagenProducto> despues = imagenes.reordenar(productoId, cambio.orden(), cambio.principalId(), ahora);
                    Producto actualizado = productos.registrarCambioDeFotos(productoId, null, ahora);
                    return new ImagenesDelProducto(actualizado.version(), despues);
                },
                hecho -> EventosDeImagen.reordenada(accion, llamada(contexto), rol[0].comoTexto(), productoId, negocioId, antes,
                        hecho.imagenes()),
                rechazo -> rechazo(contexto, accion, negocioId, rechazo));
    }

    /** Las tres escrituras de una foto; cada ruta se anota ANTES de escribirla para poder limpiar aunque falle a la mitad. */
    private void escribir(ImagenProducto foto, ImagenRecompuesta recompuesta, List<String> escritas) {
        for (TamanoDeImagen tamano : TamanoDeImagen.values()) {
            String ruta = RutaDeImagen.de(foto.negocioId(), foto.id(), tamano);
            escritas.add(ruta);
            almacen.guardar(ruta, recompuesta.de(tamano));
        }
    }

    private ImagenRecompuesta recomponer(byte[] contenido) {
        if (contenido == null || contenido.length == 0) {
            throw new ImagenInvalida("Falta la foto o el archivo está vacío");
        }
        PoliticaDeImagenes.exigirPesoDeEntrada(contenido.length, entradaMaximaEnBytes);
        return procesador.recomponer(contenido);
    }

    /** Borra archivos sin que un fallo del disco cambie el resultado: solo se anota (sin ruta) y se sigue. */
    private void limpiar(List<String> rutas) {
        for (String ruta : rutas) {
            try {
                almacen.eliminar(ruta);
            } catch (RuntimeException fallo) {
                REGISTRO.log(System.Logger.Level.ERROR, "No se pudo borrar un archivo de foto; fallo de tipo {0}",
                        fallo.getClass().getName());
            }
        }
    }

    private Llamada llamada(ContextoDeLlamada contexto) {
        return new Llamada(contexto.actor().usuarioId(), contexto.origen(), contexto.ip(), contexto.userAgent(), reloj.ahora());
    }

    private EventoDeAuditoria rechazo(ContextoDeLlamada contexto, String accion, UUID negocioId, ErrorDominio motivo) {
        if (!rechazos.anotar(contexto.actor().usuarioId(), "%s:%s".formatted(accion, negocioId),
                motivo.getClass().getSimpleName())) {
            return null;
        }
        return EventosDeNegocio.rechazo(accion, EventosDeImagen.ENTIDAD_IMAGEN, llamada(contexto), negocioId, motivo);
    }
}
