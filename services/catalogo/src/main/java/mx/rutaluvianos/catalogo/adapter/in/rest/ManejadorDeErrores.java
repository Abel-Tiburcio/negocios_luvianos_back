package mx.rutaluvianos.catalogo.adapter.in.rest;

import java.util.Locale;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import mx.rutaluvianos.catalogo.domain.error.ArticuloNoDisponible;
import mx.rutaluvianos.catalogo.domain.error.ReservaConsumida;
import mx.rutaluvianos.catalogo.domain.error.ReservaEnConflicto;
import mx.rutaluvianos.catalogo.domain.error.ReservaLiberada;
import mx.rutaluvianos.catalogo.domain.error.ReservaNoEncontrada;
import mx.rutaluvianos.catalogo.domain.error.ReservaVencida;
import mx.rutaluvianos.catalogo.domain.error.StockInsuficiente;
import mx.rutaluvianos.catalogo.domain.error.CuentaNoVerificada;
import mx.rutaluvianos.catalogo.domain.error.CategoriaNoPermitida;
import mx.rutaluvianos.catalogo.domain.error.DecisionSobreNegocioPropio;
import mx.rutaluvianos.catalogo.domain.error.TransicionDeNegocioInvalida;
import mx.rutaluvianos.catalogo.domain.error.NegocioNoEditable;
import mx.rutaluvianos.catalogo.domain.error.DatosDeNegocioIncompletos;
import mx.rutaluvianos.catalogo.domain.error.CategoriaYaAutorizada;
import mx.rutaluvianos.catalogo.domain.error.CategoriaNoAutorizable;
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
import mx.rutaluvianos.catalogo.domain.error.ArticuloNoEncontrado;
import mx.rutaluvianos.catalogo.domain.error.ImporteInvalido;
import mx.rutaluvianos.catalogo.domain.error.LimiteDePlanExcedido;
import mx.rutaluvianos.catalogo.domain.error.NegocioNoActivo;
import mx.rutaluvianos.catalogo.domain.error.NegocioNoEncontrado;
import mx.rutaluvianos.catalogo.domain.error.PlanNoConfigurado;
import mx.rutaluvianos.catalogo.domain.error.ProductoNoEncontrado;
import mx.rutaluvianos.catalogo.domain.error.ProductoNoPublicable;
import mx.rutaluvianos.catalogo.domain.error.SkuRepetido;
import mx.rutaluvianos.catalogo.domain.error.StockPorDebajoDeLoReservado;
import mx.rutaluvianos.catalogo.domain.error.TransicionDeProductoInvalida;
import mx.rutaluvianos.catalogo.domain.error.NombreDeProductoInvalido;
import mx.rutaluvianos.catalogo.adapter.in.rest.seguridad.CuerpoDemasiadoGrande;
import mx.rutaluvianos.catalogo.domain.error.SinPermiso;
import mx.rutaluvianos.catalogo.application.soporte.BusquedaNoDisponible;
import mx.rutaluvianos.catalogo.application.soporte.BusquedaSaturada;
import mx.rutaluvianos.catalogo.application.soporte.ProcesadorSaturado;
import mx.rutaluvianos.catalogo.application.soporte.ServicioNoDisponible;
import mx.rutaluvianos.catalogo.domain.error.FormatoDeImagenNoSoportado;
import mx.rutaluvianos.catalogo.domain.error.ImagenDemasiadoGrande;
import mx.rutaluvianos.catalogo.domain.error.ImagenInvalida;
import mx.rutaluvianos.catalogo.domain.error.ImagenNoEncontrada;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

/**
 * Traduce los errores al <strong>mismo formato que `identidad`</strong> (RFC 7807, {@code application/problem+json}
 * con {@code type}, {@code title}, {@code status}, {@code detail}, {@code codigo} y {@code traza}).
 *
 * <p>Una sola puerta para lo que lanza el framework ({@link #handleExceptionInternal}): una excepción
 * nueva de Spring sale como 4xx genérico o 500 con texto fijo, nunca con el mensaje de Jackson ni de
 * Spring. <strong>Regla de oro del 500:</strong> a la persona solo «algo salió mal»; la pila va al registro
 * con la misma traza. Lo que no es de la persona (auditoría que no se pudo escribir, base caída) es 500.</p>
 */
@RestControllerAdvice
public class ManejadorDeErrores extends ResponseEntityExceptionHandler {

    private static final Logger REGISTRO = LoggerFactory.getLogger(ManejadorDeErrores.class);

    private static final String BASE_TIPO = "https://rutaluvianos.com/errores/";
    private static final String DETALLE_INTERNO = "Algo salió mal. Intenta de nuevo";
    private static final String DETALLE_RUTA = "Esa dirección no existe";
    private static final String DETALLE_METODO = "Ese método no se permite en esta dirección";
    private static final String DETALLE_FORMATO = "No podemos responder en el formato que pediste";
    private static final String DETALLE_FORMATO_ENVIADO = "No podemos aceptar ese formato de contenido";
    private static final String DETALLE_CUERPO_GRANDE = "El contenido enviado es demasiado grande";
    private static final String DETALLE_PETICION = "Revisa los datos enviados: falta algo o está mal escrito";

    private static final Map<String, String> TITULOS = Map.ofEntries(
            Map.entry("NOMBRE_INVALIDO", "El nombre no es válido"),
            Map.entry("SIN_PERMISO", "No puedes hacer esa operación"),
            Map.entry("NEGOCIO_NO_ENCONTRADO", "No existe ese negocio"),
            Map.entry("CATEGORIA_NO_ENCONTRADA", "No existe esa categoría"),
            Map.entry("ATRIBUTO_NO_ENCONTRADO", "No existe ese atributo"),
            Map.entry("NOMBRE_REPETIDO", "Ese nombre ya existe"),
            Map.entry("ARBOL_DE_DOS_NIVELES", "El árbol tiene solo 2 niveles"),
            Map.entry("CATEGORIA_PROHIBIDA", "Una categoría prohibida no cambia"),
            Map.entry("APERTURA_NO_PERMITIDA", "Ese cambio de apertura no se permite"),
            Map.entry("CUENTA_NO_VERIFICADA", "Falta verificar tu cuenta"),
            Map.entry("CATEGORIA_NO_PERMITIDA", "Esa categoría no está permitida para tu negocio"),
            Map.entry("NEGOCIO_PROPIO", "No puedes decidir sobre tu propio negocio"),
            Map.entry("TRANSICION_INVALIDA", "Ese paso no es válido en el estado actual"),
            Map.entry("NEGOCIO_NO_EDITABLE", "El negocio no se puede editar ahora"),
            Map.entry("DATOS_INCOMPLETOS", "Faltan datos del negocio"),
            Map.entry("CATEGORIA_YA_AUTORIZADA", "Esa categoría ya estaba autorizada"),
            Map.entry("CATEGORIA_NO_AUTORIZABLE", "Esa categoría no necesita ni admite autorización"),
            Map.entry("VERSION_DESACTUALIZADA", "Otra persona cambió esto antes"),
            Map.entry("NEGOCIO_NO_ACTIVO", "El negocio todavía no está activo"),
            Map.entry("PLAN_NO_CONFIGURADO", "Tu plan todavía no está configurado"),
            Map.entry("PRODUCTO_NO_ENCONTRADO", "No existe ese producto"),
            Map.entry("ARTICULO_NO_ENCONTRADO", "No existe ese artículo"),
            Map.entry("SKU_REPETIDO", "Ese SKU ya existe en tu negocio"),
            Map.entry("TRANSICION_DE_PRODUCTO_INVALIDA", "Ese paso no es válido para el producto"),
            Map.entry("STOCK_POR_DEBAJO_DE_LO_RESERVADO", "El stock no puede quedar por debajo de lo reservado"),
            Map.entry("LIMITE_DE_PLAN", "Llegaste al límite de tu plan"),
            Map.entry("PRODUCTO_NO_PUBLICABLE", "Al producto le falta algo para publicarse"),
            Map.entry("IMPORTE_INVALIDO", "El importe no es válido"),
            Map.entry("SEGUNDO_PASO_REQUERIDO", "Falta el segundo paso"),
            Map.entry("RUTA_NO_ENCONTRADA", "La dirección no existe"),
            Map.entry("METODO_NO_PERMITIDO", "Ese método no se permite"),
            Map.entry("FORMATO_NO_ACEPTABLE", "No podemos responder en ese formato"),
            Map.entry("FORMATO_NO_SOPORTADO", "No podemos aceptar ese formato"),
            Map.entry("CUERPO_DEMASIADO_GRANDE", "El contenido es demasiado grande"),
            Map.entry("PETICION_INVALIDA", "La petición no es válida"),
            Map.entry("IMAGEN_INVALIDA", "La foto no se puede usar"),
            Map.entry("IMAGEN_DEMASIADO_GRANDE", "La foto es demasiado grande"),
            Map.entry("IMAGEN_NO_ENCONTRADA", "No existe esa foto"),
            Map.entry("STOCK_INSUFICIENTE", "No alcanza el stock"),
            Map.entry("ARTICULO_NO_DISPONIBLE", "El artículo no está disponible"),
            Map.entry("RESERVA_EN_CONFLICTO", "Ese pedido ya tiene otra reserva"),
            Map.entry("RESERVA_VENCIDA", "La reserva venció"),
            Map.entry("RESERVA_CONSUMIDA", "La reserva ya se consumió"),
            Map.entry("RESERVA_LIBERADA", "La reserva ya se liberó"),
            Map.entry("RESERVA_NO_ENCONTRADA", "No existe esa reserva"),
            Map.entry("SERVICIO_NO_DISPONIBLE", "El servicio no está disponible ahora"),
            Map.entry("ERROR_INTERNO", "Algo salió mal"));

    /** Los errores de negocio: 400, 403, 404 y 409. */
    @ExceptionHandler(ErrorDominio.class)
    public ResponseEntity<Problema> errorDeDominio(ErrorDominio error) {
        Traduccion traduccion = traducir(error);
        String traza = FiltroDeTraza.trazaActual();
        REGISTRO.warn("traza={} codigo={} status={}", traza, traduccion.codigo(), traduccion.estado().value());
        return problema(traduccion, traza);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception error, Object cuerpoOriginal, HttpHeaders cabecerasOriginales,
            HttpStatusCode estado, WebRequest peticion) {
        int codigoHttp = estado.value();
        String traza = FiltroDeTraza.trazaActual();
        Traduccion traduccion = porEstado(estado);

        if (peticion instanceof ServletWebRequest servlet
                && servlet.getResponse() != null && servlet.getResponse().isCommitted()) {
            return null;
        }
        if (codigoHttp >= 500) {
            REGISTRO.error("traza={} codigo={} status={} error del framework",
                    traza, traduccion.codigo(), codigoHttp, error);
        } else {
            REGISTRO.warn("traza={} codigo={} status={}", traza, traduccion.codigo(), codigoHttp);
        }
        HttpHeaders cabeceras = new HttpHeaders();
        if (cabecerasOriginales != null) {
            cabeceras.putAll(cabecerasOriginales);
        }
        cabeceras.setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        return new ResponseEntity<>(cuerpo(traduccion, traza), cabeceras, estado);
    }

    /** Un cuerpo ilegible es 400; si lo que falló fue el tope del cuerpo (llegó por partes), es 413. */
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException error,
            HttpHeaders cabeceras, HttpStatusCode estado, WebRequest peticion) {
        for (Throwable causa = error; causa != null; causa = causa.getCause() == causa ? null : causa.getCause()) {
            if (causa instanceof CuerpoDemasiadoGrande) {
                return handleExceptionInternal(error, null, cabeceras, HttpStatus.PAYLOAD_TOO_LARGE, peticion);
            }
        }
        return super.handleHttpMessageNotReadable(error, cabeceras, estado, peticion);
    }

    /**
     * Lo que sale mal al leer un {@code multipart}: si pasó el tope (de Spring o del filtro del cuerpo) es 413; cualquier otra
     * cosa (no era multipart, estaba cortado) es 400. Nunca se devuelve el mensaje del framework.
     */
    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<Problema> multipartInvalido(MultipartException error) {
        String traza = FiltroDeTraza.trazaActual();
        boolean grande = false;
        for (Throwable causa = error; causa != null; causa = causa.getCause() == causa ? null : causa.getCause()) {
            if (causa instanceof CuerpoDemasiadoGrande || causa instanceof MaxUploadSizeExceededException) {
                grande = true;
            }
        }
        Traduccion traduccion = grande
                ? new Traduccion(HttpStatus.PAYLOAD_TOO_LARGE, "CUERPO_DEMASIADO_GRANDE", DETALLE_CUERPO_GRANDE)
                : new Traduccion(HttpStatus.BAD_REQUEST, "PETICION_INVALIDA", DETALLE_PETICION);
        REGISTRO.warn("traza={} codigo={} status={}", traza, traduccion.codigo(), traduccion.estado().value());
        return problema(traduccion, traza);
    }

    /** El almacenamiento falló o no hay capacidad: 503 con texto fijo, sin rutas ni detalles. */
    @ExceptionHandler(ServicioNoDisponible.class)
    public ResponseEntity<Problema> servicioNoDisponible(ServicioNoDisponible error) {
        String traza = FiltroDeTraza.trazaActual();
        if (error instanceof BusquedaNoDisponible busqueda) {
            // Solo el estado SQL (un código, no un texto de la base): lo buscado y el SQL no se registran (docs/93 B21).
            REGISTRO.error("traza={} busqueda no disponible sqlstate={}", traza, busqueda.estadoSql());
        } else {
            REGISTRO.error("traza={} servicio no disponible: {}", traza, error.getClass().getSimpleName());
        }
        String detalle = error instanceof ProcesadorSaturado || error instanceof BusquedaNoDisponible || error instanceof BusquedaSaturada
                ? error.getMessage()
                : "No se pudo guardar la foto en este momento. Intenta de nuevo";
        ResponseEntity<Problema> base = problema(new Traduccion(HttpStatus.SERVICE_UNAVAILABLE, "SERVICIO_NO_DISPONIBLE", detalle), traza);
        return ResponseEntity.status(base.getStatusCode()).contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .header(HttpHeaders.RETRY_AFTER, "5").body(base.getBody());
    }

    /** La librería nativa de WebP (u otra) no cargó: 503 de texto fijo, sin rutas ni nombres de clases. */
    @ExceptionHandler(LinkageError.class)
    public ResponseEntity<Problema> libreriaNoDisponible(LinkageError error) {
        return servicioNoDisponible(new mx.rutaluvianos.catalogo.application.soporte.CodificadorNoDisponible());
    }

    /** Cualquier otra excepción: 500 con texto fijo. La pila va solo al registro. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Problema> errorInesperado(Exception error) {
        String traza = FiltroDeTraza.trazaActual();
        REGISTRO.error("traza={} error inesperado", traza, error);
        return problema(new Traduccion(HttpStatus.INTERNAL_SERVER_ERROR, "ERROR_INTERNO", DETALLE_INTERNO), traza);
    }

    private static Traduccion porEstado(HttpStatusCode estado) {
        return switch (estado.value()) {
            case 400 -> new Traduccion(estado, "PETICION_INVALIDA", DETALLE_PETICION);
            case 404 -> new Traduccion(estado, "RUTA_NO_ENCONTRADA", DETALLE_RUTA);
            case 405 -> new Traduccion(estado, "METODO_NO_PERMITIDO", DETALLE_METODO);
            case 406 -> new Traduccion(estado, "FORMATO_NO_ACEPTABLE", DETALLE_FORMATO);
            case 413 -> new Traduccion(estado, "CUERPO_DEMASIADO_GRANDE", DETALLE_CUERPO_GRANDE);
            case 415 -> new Traduccion(estado, "FORMATO_NO_SOPORTADO", DETALLE_FORMATO_ENVIADO);
            default -> estado.is4xxClientError()
                    ? new Traduccion(estado, "PETICION_INVALIDA", DETALLE_PETICION)
                    : new Traduccion(estado, "ERROR_INTERNO", DETALLE_INTERNO);
        };
    }

    private static ResponseEntity<Problema> problema(Traduccion traduccion, String traza) {
        return ResponseEntity.status(traduccion.estado())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(cuerpo(traduccion, traza));
    }

    private static Problema cuerpo(Traduccion traduccion, String traza) {
        String codigo = traduccion.codigo();
        return new Problema(
                BASE_TIPO + codigo.toLowerCase(Locale.ROOT).replace('_', '-'),
                TITULOS.getOrDefault(codigo, "Solicitud no válida"),
                traduccion.estado().value(),
                traduccion.detalle(),
                codigo,
                traza,
                null,
                null);
    }

    private static Traduccion traducir(ErrorDominio error) {
        String detalle = error.getMessage();
        return switch (error) {
            case SinPermiso sinPermiso -> new Traduccion(HttpStatus.FORBIDDEN, "SIN_PERMISO", detalle);
            case NegocioNoEncontrado noEncontrado ->
                    new Traduccion(HttpStatus.NOT_FOUND, "NEGOCIO_NO_ENCONTRADO", detalle);
            case NombreDeProductoInvalido invalido ->
                    new Traduccion(HttpStatus.BAD_REQUEST, "NOMBRE_INVALIDO", detalle);
            case SinPermisoDeAdministracion sinPermiso -> new Traduccion(HttpStatus.FORBIDDEN, "SIN_PERMISO", detalle);
            case SegundoPasoRequerido segundoPaso ->
                    new Traduccion(HttpStatus.FORBIDDEN, "SEGUNDO_PASO_REQUERIDO", detalle);
            case CategoriaNoEncontrada noEncontrada ->
                    new Traduccion(HttpStatus.NOT_FOUND, "CATEGORIA_NO_ENCONTRADA", detalle);
            case AtributoNoEncontrado noEncontrado ->
                    new Traduccion(HttpStatus.NOT_FOUND, "ATRIBUTO_NO_ENCONTRADO", detalle);
            case NombreDeCatalogoInvalido invalido -> new Traduccion(HttpStatus.BAD_REQUEST, "NOMBRE_INVALIDO", detalle);
            case SolicitudDeCatalogoInvalida invalida ->
                    new Traduccion(HttpStatus.BAD_REQUEST, "PETICION_INVALIDA", detalle);
            case NombreRepetido repetido -> new Traduccion(HttpStatus.CONFLICT, "NOMBRE_REPETIDO", detalle);
            case CategoriaDemasiadoProfunda profunda ->
                    new Traduccion(HttpStatus.CONFLICT, "ARBOL_DE_DOS_NIVELES", detalle);
            case CategoriaProhibidaNoCambia prohibida ->
                    new Traduccion(HttpStatus.CONFLICT, "CATEGORIA_PROHIBIDA", detalle);
            case AperturaNoPermitida apertura -> new Traduccion(HttpStatus.CONFLICT, "APERTURA_NO_PERMITIDA", detalle);
            case CuentaNoVerificada c -> new Traduccion(HttpStatus.FORBIDDEN, "CUENTA_NO_VERIFICADA", detalle);
            case CategoriaNoPermitida c -> new Traduccion(HttpStatus.FORBIDDEN, "CATEGORIA_NO_PERMITIDA", detalle);
            case DecisionSobreNegocioPropio c -> new Traduccion(HttpStatus.FORBIDDEN, "NEGOCIO_PROPIO", detalle);
            case TransicionDeNegocioInvalida c -> new Traduccion(HttpStatus.CONFLICT, "TRANSICION_INVALIDA", detalle);
            case NegocioNoEditable c -> new Traduccion(HttpStatus.CONFLICT, "NEGOCIO_NO_EDITABLE", detalle);
            case DatosDeNegocioIncompletos c -> new Traduccion(HttpStatus.BAD_REQUEST, "DATOS_INCOMPLETOS", detalle);
            case CategoriaYaAutorizada c -> new Traduccion(HttpStatus.CONFLICT, "CATEGORIA_YA_AUTORIZADA", detalle);
            case CategoriaNoAutorizable c -> new Traduccion(HttpStatus.CONFLICT, "CATEGORIA_NO_AUTORIZABLE", detalle);
            case VersionDesactualizada version ->
                    new Traduccion(HttpStatus.CONFLICT, "VERSION_DESACTUALIZADA", detalle);
            case NegocioNoActivo c -> new Traduccion(HttpStatus.CONFLICT, "NEGOCIO_NO_ACTIVO", detalle);
            case PlanNoConfigurado c -> new Traduccion(HttpStatus.CONFLICT, "PLAN_NO_CONFIGURADO", detalle);
            case ProductoNoEncontrado c -> new Traduccion(HttpStatus.NOT_FOUND, "PRODUCTO_NO_ENCONTRADO", detalle);
            case ArticuloNoEncontrado c -> new Traduccion(HttpStatus.NOT_FOUND, "ARTICULO_NO_ENCONTRADO", detalle);
            case SkuRepetido c -> new Traduccion(HttpStatus.CONFLICT, "SKU_REPETIDO", detalle);
            case TransicionDeProductoInvalida c ->
                    new Traduccion(HttpStatus.CONFLICT, "TRANSICION_DE_PRODUCTO_INVALIDA", detalle);
            case StockPorDebajoDeLoReservado c ->
                    new Traduccion(HttpStatus.CONFLICT, "STOCK_POR_DEBAJO_DE_LO_RESERVADO", detalle);
            case LimiteDePlanExcedido c -> new Traduccion(HttpStatus.CONFLICT, "LIMITE_DE_PLAN", detalle);
            case ProductoNoPublicable c -> new Traduccion(HttpStatus.BAD_REQUEST, "PRODUCTO_NO_PUBLICABLE", detalle);
            case ImporteInvalido c -> new Traduccion(HttpStatus.BAD_REQUEST, "IMPORTE_INVALIDO", detalle);
            case ImagenInvalida c -> new Traduccion(HttpStatus.BAD_REQUEST, "IMAGEN_INVALIDA", detalle);
            case ImagenDemasiadoGrande c -> new Traduccion(HttpStatus.PAYLOAD_TOO_LARGE, "IMAGEN_DEMASIADO_GRANDE", detalle);
            case FormatoDeImagenNoSoportado c ->
                    new Traduccion(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "FORMATO_NO_SOPORTADO", detalle);
            case ImagenNoEncontrada c -> new Traduccion(HttpStatus.NOT_FOUND, "IMAGEN_NO_ENCONTRADA", detalle);
            case StockInsuficiente c -> new Traduccion(HttpStatus.CONFLICT, "STOCK_INSUFICIENTE", detalle);
            case ArticuloNoDisponible c -> new Traduccion(HttpStatus.CONFLICT, "ARTICULO_NO_DISPONIBLE", detalle);
            case ReservaEnConflicto c -> new Traduccion(HttpStatus.CONFLICT, "RESERVA_EN_CONFLICTO", detalle);
            case ReservaVencida c -> new Traduccion(HttpStatus.CONFLICT, "RESERVA_VENCIDA", detalle);
            case ReservaConsumida c -> new Traduccion(HttpStatus.CONFLICT, "RESERVA_CONSUMIDA", detalle);
            case ReservaLiberada c -> new Traduccion(HttpStatus.CONFLICT, "RESERVA_LIBERADA", detalle);
            case ReservaNoEncontrada c -> new Traduccion(HttpStatus.NOT_FOUND, "RESERVA_NO_ENCONTRADA", detalle);
            // Un ErrorDominio futuro sin traducción sigue siendo un error mostrable, no un 500.
            default -> new Traduccion(HttpStatus.BAD_REQUEST, "PETICION_INVALIDA", detalle);
        };
    }

    private record Traduccion(HttpStatusCode estado, String codigo, String detalle) {
    }
}
