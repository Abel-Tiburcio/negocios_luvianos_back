package mx.rutaluvianos.identidad.adapter.in.rest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.http.HttpServletResponse;

import mx.rutaluvianos.identidad.domain.error.CalificacionInvalida;
import mx.rutaluvianos.identidad.domain.error.CodigoAgotado;
import mx.rutaluvianos.identidad.domain.error.CodigoInvalido;
import mx.rutaluvianos.identidad.domain.error.CodigoVencido;
import mx.rutaluvianos.identidad.domain.error.CodigoYaUsado;
import mx.rutaluvianos.identidad.domain.error.ConcurrenciaEnConflicto;
import mx.rutaluvianos.identidad.domain.error.ContrasenaDebil;
import mx.rutaluvianos.identidad.domain.error.CorreoInvalido;
import mx.rutaluvianos.identidad.domain.error.CorreoYaRegistrado;
import mx.rutaluvianos.identidad.domain.error.CredencialesInvalidas;
import mx.rutaluvianos.identidad.domain.error.CuentaBloqueada;
import mx.rutaluvianos.identidad.domain.error.DemasiadosEnvios;
import mx.rutaluvianos.identidad.domain.error.DemasiadosIntentos;
import mx.rutaluvianos.identidad.domain.error.ErrorDominio;
import mx.rutaluvianos.identidad.domain.error.FechaNacimientoInvalida;
import mx.rutaluvianos.identidad.domain.error.FechaNacimientoRequerida;
import mx.rutaluvianos.identidad.domain.error.HashInvalido;
import mx.rutaluvianos.identidad.domain.error.MontoInvalido;
import mx.rutaluvianos.identidad.domain.error.MotivoRequerido;
import mx.rutaluvianos.identidad.domain.error.NombreInvalido;
import mx.rutaluvianos.identidad.domain.error.SesionInvalida;
import mx.rutaluvianos.identidad.domain.error.SesionRevocada;
import mx.rutaluvianos.identidad.domain.error.SesionVencida;
import mx.rutaluvianos.identidad.domain.error.TelefonoInvalido;
import mx.rutaluvianos.identidad.domain.error.TelefonoYaRegistrado;
import mx.rutaluvianos.identidad.domain.error.TransicionInvalida;
import mx.rutaluvianos.identidad.domain.error.UsuarioNoActivo;

/**
 * Traduce la jerarquía {@link ErrorDominio} al formato único de error de la plataforma
 * (docs/59 §2), traduce también los errores propios del framework web (404, 405, 406 y 400 de
 * cuerpo ilegible) y convierte en 500 <strong>solo</strong> lo verdaderamente inesperado, sin
 * detalle técnico (decisión 163).
 *
 * <p>Es un adaptador de entrada: conoce HTTP y Spring, y por eso vive en
 * {@code adapter/in/rest}. El dominio no sabe nada de códigos de estado.</p>
 *
 * <p><strong>Regla de oro del 500:</strong> a la persona se le dice solo "algo salió mal"; el
 * mensaje real y la pila van al registro del servidor con la misma traza que recibe el cliente.
 * Los errores del framework se registran como {@code WARN} (son peticiones mal formadas, no
 * fallos del servicio): así un escáner que pide {@code /wp-admin} no dispara alertas de 500.</p>
 */
@RestControllerAdvice
public class ManejadorDeErrores {

    private static final Logger REGISTRO = LoggerFactory.getLogger(ManejadorDeErrores.class);

    /** Base de los {@code type} RFC 7807; el último segmento sale del código. */
    private static final String BASE_TIPO = "https://rutaluvianos.com/errores/";

    /** Texto único del 500: nunca lleva detalle técnico. */
    private static final String DETALLE_INTERNO = "Algo salió mal. Intenta de nuevo";

    /** Textos fijos de los errores del framework: nada de mensajes de Jackson ni de Spring. */
    private static final String DETALLE_RUTA = "Esa dirección no existe";
    private static final String DETALLE_METODO = "Ese método no se permite en esta dirección";
    private static final String DETALLE_FORMATO = "No podemos responder en el formato que pediste";
    private static final String DETALLE_FORMATO_ENVIADO =
            "No podemos aceptar ese formato de contenido";
    private static final String DETALLE_CUERPO_GRANDE =
            "El contenido enviado es demasiado grande";
    private static final String DETALLE_PETICION =
            "Revisa los datos enviados: falta algo o está mal escrito";

    /** Títulos legibles por código. El {@code detail} siempre viene del dominio. */
    private static final Map<String, String> TITULOS = Map.ofEntries(
            Map.entry("NOMBRE_INVALIDO", "El nombre no es válido"),
            Map.entry("CORREO_INVALIDO", "El correo no es válido"),
            Map.entry("TELEFONO_INVALIDO", "El teléfono no es válido"),
            Map.entry("CONTRASENA_DEBIL", "La contraseña es débil"),
            Map.entry("MONTO_INVALIDO", "El monto no es válido"),
            Map.entry("CALIFICACION_INVALIDA", "La calificación no es válida"),
            Map.entry("FECHA_NACIMIENTO_INVALIDA", "La fecha de nacimiento no es válida"),
            Map.entry("FECHA_NACIMIENTO_REQUERIDA", "Falta la fecha de nacimiento"),
            Map.entry("CODIGO_INVALIDO", "El código no es válido"),
            Map.entry("CORREO_YA_REGISTRADO", "Ese correo ya tiene cuenta"),
            Map.entry("TELEFONO_YA_REGISTRADO", "Ese teléfono ya tiene cuenta"),
            Map.entry("ESTADO_INVALIDO", "La acción no está permitida en este estado"),
            Map.entry("DATOS_DESACTUALIZADOS", "Los datos cambiaron mientras los tenías abiertos"),
            Map.entry("CREDENCIALES_INVALIDAS", "El correo o la contraseña no son correctos"),
            Map.entry("SESION_INVALIDA", "Tu sesión ya no es válida"),
            Map.entry("CUENTA_BLOQUEADA", "La cuenta no puede entrar"),
            Map.entry("DEMASIADOS_INTENTOS", "Demasiados intentos"),
            Map.entry("DEMASIADOS_ENVIOS", "Demasiadas solicitudes de código"),
            Map.entry("RUTA_NO_ENCONTRADA", "La dirección no existe"),
            Map.entry("METODO_NO_PERMITIDO", "Ese método no se permite"),
            Map.entry("FORMATO_NO_ACEPTABLE", "No podemos responder en ese formato"),
            Map.entry("FORMATO_NO_SOPORTADO", "No podemos aceptar ese formato"),
            Map.entry("CUERPO_DEMASIADO_GRANDE", "El contenido es demasiado grande"),
            Map.entry("PETICION_INVALIDA", "La petición no es válida"),
            Map.entry("ERROR_INTERNO", "Algo salió mal"));

    private final ObjectMapper json;

    public ManejadorDeErrores(ObjectMapper json) {
        this.json = json;
    }

    @ExceptionHandler(ErrorDominio.class)
    public ResponseEntity<Problema> errorDeDominio(ErrorDominio error) {
        Traduccion traduccion = traducir(error);
        String traza = FiltroDeTraza.trazaActual();
        REGISTRO.warn("traza={} codigo={} status={} detalle={}",
                traza, traduccion.codigo(), traduccion.estado().value(), traduccion.detalle());
        return problema(traduccion, traza);
    }

    /**
     * Ruta que no existe (docs/59 §2, decisión 163): 404 en RFC 7807 en vez del 500 genérico.
     * Es el caso de un escáner pidiendo {@code /wp-admin}; debe quedar como WARN, no como ERROR.
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Problema> rutaNoEncontrada(NoResourceFoundException error) {
        return errorDelFramework(HttpStatus.NOT_FOUND, "RUTA_NO_ENCONTRADA", DETALLE_RUTA);
    }

    /**
     * Método no permitido: 405 con la cabecera {@code Allow} que exige RFC 9110 §15.5.6, para
     * que quien integró sepa qué métodos sí existen en esa dirección.
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Problema> metodoNoPermitido(HttpRequestMethodNotSupportedException error) {
        Traduccion traduccion = new Traduccion(
                HttpStatus.METHOD_NOT_ALLOWED, "METODO_NO_PERMITIDO", DETALLE_METODO, null);
        String traza = FiltroDeTraza.trazaActual();
        REGISTRO.warn("traza={} codigo={} status={}", traza, traduccion.codigo(),
                traduccion.estado().value());
        ResponseEntity.BodyBuilder respuesta = ResponseEntity.status(traduccion.estado())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON);
        Set<HttpMethod> permitidos = error.getSupportedHttpMethods();
        if (permitidos != null && !permitidos.isEmpty()) {
            respuesta.allow(permitidos.toArray(HttpMethod[]::new));
        }
        return respuesta.body(cuerpo(traduccion, traza));
    }

    /**
     * Formato de respuesta no aceptable: 406. Se escribe el cuerpo a mano porque el cliente ya
     * declaró que no acepta {@code application/problem+json}: si se devolviera como
     * {@code ResponseEntity}, Spring intentaría negociar otra vez y dejaría la respuesta sin
     * cuerpo.
     */
    @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
    public void formatoNoAceptable(HttpServletResponse respuesta) throws IOException {
        Traduccion traduccion = new Traduccion(
                HttpStatus.NOT_ACCEPTABLE, "FORMATO_NO_ACEPTABLE", DETALLE_FORMATO, null);
        String traza = FiltroDeTraza.trazaActual();
        REGISTRO.warn("traza={} codigo={} status={}", traza, traduccion.codigo(),
                traduccion.estado().value());
        respuesta.setStatus(traduccion.estado().value());
        respuesta.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        respuesta.setCharacterEncoding(StandardCharsets.UTF_8.name());
        respuesta.getWriter().write(json.writeValueAsString(cuerpo(traduccion, traza)));
    }

    /** JSON mal formado o tipo equivocado: 400 sin exponer el mensaje técnico de Jackson. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Problema> cuerpoIlegible(HttpMessageNotReadableException error) {
        return errorDelFramework(HttpStatus.BAD_REQUEST, "PETICION_INVALIDA", DETALLE_PETICION);
    }

    /** Campo obligatorio faltante o inválido: 400 sin exponer nombres de clases de Spring. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Problema> cuerpoInvalido(MethodArgumentNotValidException error) {
        return errorDelFramework(HttpStatus.BAD_REQUEST, "PETICION_INVALIDA", DETALLE_PETICION);
    }

    /**
     * Parámetro obligatorio ausente o con un tipo que no se puede convertir: 400 (decisión 165).
     *
     * <p>Es una petición mal formada, no un fallo del servicio; el mensaje de Spring —que incluye
     * el nombre del parámetro y la clase del tipo esperado— se queda en el registro. El cliente
     * recibe el texto fijo y la traza.</p>
     */
    @ExceptionHandler({MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class})
    public ResponseEntity<Problema> parametroInvalido(Exception error) {
        return errorDelFramework(HttpStatus.BAD_REQUEST, "PETICION_INVALIDA", DETALLE_PETICION);
    }

    /**
     * {@code Content-Type} no soportado en un POST: 415 (decisión 165, RFC 9110 §15.5.16).
     * Sin detalle técnico: no se dice qué convertidores tiene el servidor.
     */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<Problema> formatoNoSoportado(HttpMediaTypeNotSupportedException error) {
        return errorDelFramework(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "FORMATO_NO_SOPORTADO",
                DETALLE_FORMATO_ENVIADO);
    }

    /**
     * Cuerpo mayor al límite configurado: 413 (decisión 165). Va con texto fijo, sin tamaños ni
     * nombres de archivo; el detalle real queda en el registro con la traza.
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Problema> cuerpoDemasiadoGrande(MaxUploadSizeExceededException error) {
        return errorDelFramework(HttpStatus.PAYLOAD_TOO_LARGE, "CUERPO_DEMASIADO_GRANDE",
                DETALLE_CUERPO_GRANDE);
    }

    /** Cualquier otra excepción: 500 con texto fijo y alerta. La pila va solo al registro. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Problema> errorInesperado(Exception error) {
        String traza = FiltroDeTraza.trazaActual();
        // Pila y mensaje real SOLO al registro; el cliente recibe el texto fijo.
        REGISTRO.error("traza={} error inesperado", traza, error);
        Traduccion traduccion = new Traduccion(
                HttpStatus.INTERNAL_SERVER_ERROR, "ERROR_INTERNO", DETALLE_INTERNO, null);
        return problema(traduccion, traza);
    }

    /** Los errores del framework son peticiones mal formadas: se registran como WARN. */
    private static ResponseEntity<Problema> errorDelFramework(
            HttpStatus estado, String codigo, String detalle) {
        Traduccion traduccion = new Traduccion(estado, codigo, detalle, null);
        String traza = FiltroDeTraza.trazaActual();
        REGISTRO.warn("traza={} codigo={} status={}", traza, codigo, estado.value());
        return problema(traduccion, traza);
    }

    private static ResponseEntity<Problema> problema(Traduccion traduccion, String traza) {
        return ResponseEntity.status(traduccion.estado())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(cuerpo(traduccion, traza));
    }

    private static Problema cuerpo(Traduccion traduccion, String traza) {
        String codigo = traduccion.codigo();
        return new Problema(
                BASE_TIPO + codigo.toLowerCase().replace('_', '-'),
                TITULOS.getOrDefault(codigo, "Solicitud no válida"),
                traduccion.estado().value(),
                traduccion.detalle(),
                codigo,
                traza,
                traduccion.reintentarEnSegundos());
    }

    /**
     * Tabla completa de docs/59 §2. Los códigos agrupados son deliberados: la app no debe poder
     * distinguir, por el código, un correo vencido de uno usado (los cuatro códigos de acceso dan
     * el mismo mensaje y código), ni una sesión vencida de una revocada.
     */
    private static Traduccion traducir(ErrorDominio error) {
        String detalle = error.getMessage();

        if (error instanceof CodigoInvalido || error instanceof CodigoVencido
                || error instanceof CodigoAgotado || error instanceof CodigoYaUsado) {
            // Mismo mensaje para los cuatro (docs/54 §6.5 y docs/59 §6): no se revela el estado.
            return new Traduccion(HttpStatus.BAD_REQUEST, "CODIGO_INVALIDO",
                    CodigoInvalido.MENSAJE, null);
        }
        if (error instanceof ConcurrenciaEnConflicto) {
            return new Traduccion(HttpStatus.CONFLICT, "DATOS_DESACTUALIZADOS", detalle, null);
        }
        if (error instanceof DemasiadosIntentos bloqueo) {
            return new Traduccion(HttpStatus.TOO_MANY_REQUESTS, "DEMASIADOS_INTENTOS", detalle,
                    bloqueo.espera().toSeconds());
        }
        if (error instanceof DemasiadosEnvios bloqueo) {
            return new Traduccion(HttpStatus.TOO_MANY_REQUESTS, "DEMASIADOS_ENVIOS", detalle,
                    bloqueo.espera().toSeconds());
        }
        if (error instanceof TransicionInvalida || error instanceof MotivoRequerido
                || error instanceof HashInvalido) {
            return new Traduccion(HttpStatus.CONFLICT, "ESTADO_INVALIDO", detalle, null);
        }
        if (error instanceof SesionInvalida || error instanceof SesionVencida
                || error instanceof SesionRevocada) {
            return new Traduccion(HttpStatus.UNAUTHORIZED, "SESION_INVALIDA", detalle, null);
        }
        if (error instanceof CuentaBloqueada || error instanceof UsuarioNoActivo) {
            return new Traduccion(HttpStatus.FORBIDDEN, "CUENTA_BLOQUEADA", detalle, null);
        }
        if (error instanceof CorreoYaRegistrado) {
            return new Traduccion(HttpStatus.CONFLICT, "CORREO_YA_REGISTRADO", detalle, null);
        }
        if (error instanceof TelefonoYaRegistrado) {
            return new Traduccion(HttpStatus.CONFLICT, "TELEFONO_YA_REGISTRADO", detalle, null);
        }
        if (error instanceof CredencialesInvalidas) {
            return new Traduccion(HttpStatus.UNAUTHORIZED, "CREDENCIALES_INVALIDAS", detalle, null);
        }
        if (error instanceof NombreInvalido) {
            return new Traduccion(HttpStatus.BAD_REQUEST, "NOMBRE_INVALIDO", detalle, null);
        }
        if (error instanceof CorreoInvalido) {
            return new Traduccion(HttpStatus.BAD_REQUEST, "CORREO_INVALIDO", detalle, null);
        }
        if (error instanceof TelefonoInvalido) {
            return new Traduccion(HttpStatus.BAD_REQUEST, "TELEFONO_INVALIDO", detalle, null);
        }
        if (error instanceof ContrasenaDebil) {
            return new Traduccion(HttpStatus.BAD_REQUEST, "CONTRASENA_DEBIL", detalle, null);
        }
        if (error instanceof MontoInvalido) {
            return new Traduccion(HttpStatus.BAD_REQUEST, "MONTO_INVALIDO", detalle, null);
        }
        if (error instanceof CalificacionInvalida) {
            return new Traduccion(HttpStatus.BAD_REQUEST, "CALIFICACION_INVALIDA", detalle, null);
        }
        if (error instanceof FechaNacimientoInvalida) {
            return new Traduccion(HttpStatus.BAD_REQUEST, "FECHA_NACIMIENTO_INVALIDA", detalle,
                    null);
        }
        if (error instanceof FechaNacimientoRequerida) {
            return new Traduccion(HttpStatus.BAD_REQUEST, "FECHA_NACIMIENTO_REQUERIDA", detalle,
                    null);
        }
        // Un ErrorDominio futuro sin traducción sigue siendo un error mostrable, no un 500.
        return new Traduccion(HttpStatus.BAD_REQUEST, codigoDe(error.getClass()), detalle, null);
    }

    private static String codigoDe(Class<?> tipo) {
        return tipo.getSimpleName()
                .replaceAll("([a-z])([A-Z])", "$1_$2")
                .toUpperCase(java.util.Locale.ROOT);
    }

    /** Resultado interno de traducir: HTTP, código estable, texto y espera opcional. */
    private record Traduccion(HttpStatus estado, String codigo, String detalle,
            Long reintentarEnSegundos) {
    }
}
