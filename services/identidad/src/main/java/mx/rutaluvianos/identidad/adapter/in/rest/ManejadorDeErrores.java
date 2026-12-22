package mx.rutaluvianos.identidad.adapter.in.rest;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import mx.rutaluvianos.identidad.domain.error.AmbitoInvalido;
import mx.rutaluvianos.identidad.domain.error.CalificacionInvalida;
import mx.rutaluvianos.identidad.domain.error.CambioDeContrasenaRequerido;
import mx.rutaluvianos.identidad.domain.error.CodigoAgotado;
import mx.rutaluvianos.identidad.domain.error.ContrasenaActualIncorrecta;
import mx.rutaluvianos.identidad.domain.error.DemasiadasPeticiones;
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
import mx.rutaluvianos.identidad.domain.error.InvitacionInvalida;
import mx.rutaluvianos.identidad.domain.error.InvitacionRequiereSesion;
import mx.rutaluvianos.identidad.domain.error.MontoInvalido;
import mx.rutaluvianos.identidad.domain.error.MotivoRequerido;
import mx.rutaluvianos.identidad.domain.error.NombreInvalido;
import mx.rutaluvianos.identidad.domain.error.NoPuedesAsignarteEseRol;
import mx.rutaluvianos.identidad.domain.error.RolInvalido;
import mx.rutaluvianos.identidad.domain.error.RolYaAsignado;
import mx.rutaluvianos.identidad.domain.error.SegundoPasoBloqueado;
import mx.rutaluvianos.identidad.domain.error.SegundoPasoNoConfigurado;
import mx.rutaluvianos.identidad.domain.error.SegundoPasoRequerido;
import mx.rutaluvianos.identidad.domain.error.SegundoPasoYaConfigurado;
import mx.rutaluvianos.identidad.domain.error.SesionInvalida;
import mx.rutaluvianos.identidad.domain.error.SesionRevocada;
import mx.rutaluvianos.identidad.domain.error.SesionVencida;
import mx.rutaluvianos.identidad.domain.error.SinPermiso;
import mx.rutaluvianos.identidad.domain.error.SinPermisoParaAsignar;
import mx.rutaluvianos.identidad.domain.error.TelefonoInvalido;
import mx.rutaluvianos.identidad.domain.error.TelefonoYaRegistrado;
import mx.rutaluvianos.identidad.domain.error.TransicionInvalida;
import mx.rutaluvianos.identidad.domain.error.UsuarioNoActivo;
import mx.rutaluvianos.identidad.domain.error.UsuarioNoEncontrado;

/**
 * Traduce la jerarquía {@link ErrorDominio} al formato único de error de la plataforma
 * (docs/59 §2) y, para <strong>todo</strong> lo que produce el framework web, usa una sola
 * puerta: {@link #handleExceptionInternal} (decisión 168).
 *
 * <p>Extiende {@link ResponseEntityExceptionHandler}: Spring ya sabe qué excepciones suyas
 * existen y con qué estado HTTP salen; aquí solo se decide qué cuerpo y qué registro les
 * corresponde. Así cualquier excepción nueva del framework —incluidas las que hoy nadie
 * contempló, como {@code MethodArgumentTypeMismatchException}— sale como RFC 7807 sin escribir
 * otro {@code @ExceptionHandler}.</p>
 *
 * <p>Es un adaptador de entrada: conoce HTTP y Spring, y por eso vive en
 * {@code adapter/in/rest}. El dominio no sabe nada de códigos de estado.</p>
 *
 * <p><strong>Regla de oro del 500:</strong> a la persona se le dice solo "algo salió mal"; el
 * mensaje real y la pila van al registro del servidor con la misma traza que recibe el cliente.
 * Los errores <em>4xx</em> del framework se registran como {@code WARN} (son peticiones mal
 * formadas, no fallos del servicio): así un escáner que pide {@code /wp-admin} no dispara
 * alertas de 500. Un <em>5xx</em> del framework sí es un fallo del servicio y va como
 * {@code ERROR}, igual que el 500 inesperado.</p>
 */
@RestControllerAdvice
public class ManejadorDeErrores extends ResponseEntityExceptionHandler {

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
            Map.entry("DEMASIADAS_PETICIONES", "Demasiadas peticiones"),
            Map.entry("CONTRASENA_ACTUAL_INCORRECTA", "La contraseña actual no es correcta"),
            Map.entry("CAMBIO_DE_CONTRASENA_REQUERIDO", "Tienes que cambiar tu contraseña"),
            Map.entry("RUTA_NO_ENCONTRADA", "La dirección no existe"),
            Map.entry("METODO_NO_PERMITIDO", "Ese método no se permite"),
            Map.entry("FORMATO_NO_ACEPTABLE", "No podemos responder en ese formato"),
            Map.entry("FORMATO_NO_SOPORTADO", "No podemos aceptar ese formato"),
            Map.entry("CUERPO_DEMASIADO_GRANDE", "El contenido es demasiado grande"),
            Map.entry("USUARIO_NO_ENCONTRADO", "No existe esa cuenta"),
            Map.entry("ROL_INVALIDO", "El rol no es válido"),
            Map.entry("AMBITO_INVALIDO", "El rol no corresponde a ese ámbito"),
            Map.entry("ROL_YA_ASIGNADO", "Ese rol ya está asignado"),
            Map.entry("NO_PUEDES_ASIGNARTE_ESE_ROL", "No puedes asignarte ese rol"),
            Map.entry("SIN_PERMISO_PARA_ASIGNAR", "No puedes gestionar esos roles"),
            Map.entry("SIN_PERMISO", "No puedes hacer esa operación"),
            Map.entry("SEGUNDO_PASO_BLOQUEADO", "El segundo paso está bloqueado un rato"),
            Map.entry("SEGUNDO_PASO_YA_CONFIGURADO", "El segundo paso ya está configurado"),
            Map.entry("SEGUNDO_PASO_NO_CONFIGURADO", "Falta configurar el segundo paso"),
            Map.entry("SEGUNDO_PASO_REQUERIDO", "Falta el segundo paso"),
            Map.entry("INVITACION_INVALIDA", "La invitación no es válida"),
            Map.entry("INVITACION_REQUIERE_SESION", "Inicia sesión para aceptar la invitación"),
            Map.entry("PETICION_INVALIDA", "La petición no es válida"),
            Map.entry("ERROR_INTERNO", "Algo salió mal"));

    /** Los errores de negocio conservan su tabla propia (400/401/403/409/429). */
    @ExceptionHandler(ErrorDominio.class)
    public ResponseEntity<Problema> errorDeDominio(ErrorDominio error) {
        Traduccion traduccion = traducir(error);
        String traza = FiltroDeTraza.trazaActual();
        REGISTRO.warn("traza={} codigo={} status={} detalle={}",
                traza, traduccion.codigo(), traduccion.estado().value(), traduccion.detalle());
        if (error instanceof DemasiadasPeticiones tope) {
            // El límite de tasa avisa la espera SOLO en la cabecera Retry-After: el cuerpo es genérico
            // (sin IP, sin tope, sin segundos) igual que el 429 del filtro (docs/85 R10).
            return ResponseEntity.status(traduccion.estado())
                    .header(HttpHeaders.RETRY_AFTER, Long.toString(tope.espera().toSeconds()))
                    .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                    .body(cuerpo(traduccion, traza));
        }
        return problema(traduccion, traza);
    }

    /**
     * <strong>Una sola puerta para todo lo que lanza el framework</strong> (decisión 168).
     *
     * <p>La clase base le pasa aquí cada excepción suya con el estado que ya eligió y, cuando
     * aplica, las cabeceras que el protocolo exige (el {@code Allow} del 405, el {@code Accept}
     * del 415). Aquí se arma el cuerpo RFC 7807 <em>una vez</em>, con la tabla por estado de
     * docs/59 §2, en vez de repetirlo en nueve manejadores.</p>
     *
     * <p><strong>Regla para estados fuera de la tabla:</strong> si es 4xx se responde
     * {@code PETICION_INVALIDA} (fue culpa de quien llamó, y no se inventa un código nuevo por
     * cada excepción que Spring agregue); si es 5xx, {@code ERROR_INTERNO} con el texto fijo de
     * siempre, nunca con el detalle técnico.</p>
     *
     * <p><strong>El 406 conserva su cuerpo.</strong> Quien pide {@code Accept: application/xml}
     * ya declaró que no acepta {@code application/problem+json}; por eso el {@code Content-Type}
     * se fija aquí explícitamente. Así Spring escribe el cuerpo en vez de renegociar, volver a
     * fallar y dejar el 406 vacío. Verificado en vivo contra el servidor real (ver docs/59 §2 y
     * la prueba {@code formatoNoAceptableEs406}).</p>
     */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception error, Object cuerpoOriginal, HttpHeaders cabecerasOriginales,
            HttpStatusCode estado, WebRequest peticion) {

        int codigoHttp = estado.value();
        String traza = FiltroDeTraza.trazaActual();
        Traduccion traduccion = porEstado(estado);

        // Igual que la clase base: si la respuesta ya se empezó a enviar (un error a mitad de
        // una respuesta en streaming), no hay nada que escribir; intentarlo lanzaría otra
        // excepción encima del error original.
        if (peticion instanceof ServletWebRequest servlet
                && servlet.getResponse() != null && servlet.getResponse().isCommitted()) {
            return null;
        }

        // Los 4xx son peticiones mal formadas (WARN); un 5xx del framework sí es un fallo del
        // servicio (ERROR, con la pila) y por eso se distingue aquí.
        if (codigoHttp >= 500) {
            REGISTRO.error("traza={} codigo={} status={} error del framework",
                    traza, traduccion.codigo(), codigoHttp, error);
        } else {
            REGISTRO.warn("traza={} codigo={} status={}", traza, traduccion.codigo(), codigoHttp);
        }

        // Nunca se reutiliza la instancia de la excepción: se copia para no alterarla. Las
        // cabeceras que el protocolo exige viajan intactas: Allow en el 405, Accept en el 415/406.
        HttpHeaders cabeceras = new HttpHeaders();
        if (cabecerasOriginales != null) {
            cabeceras.putAll(cabecerasOriginales);
        }
        // El Content-Type se fija a mano: así Spring escribe el cuerpo aunque el cliente haya
        // dicho que no acepta JSON (el caso del 406) en vez de renegociar y dejarlo vacío.
        cabeceras.setContentType(MediaType.APPLICATION_PROBLEM_JSON);

        return new ResponseEntity<>(cuerpo(traduccion, traza), cabeceras, estado);
    }

    /**
     * Cualquier otra excepción: 500 con texto fijo y alerta. La pila va solo al registro.
     *
     * <p>Solo entra aquí lo que ni la tabla del dominio ni la clase base de Spring reconocen:
     * un fallo de programación de verdad, no un error de la petición.</p>
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Problema> errorInesperado(Exception error) {
        String traza = FiltroDeTraza.trazaActual();
        // Pila y mensaje real SOLO al registro; el cliente recibe el texto fijo.
        REGISTRO.error("traza={} error inesperado", traza, error);
        Traduccion traduccion = new Traduccion(
                HttpStatus.INTERNAL_SERVER_ERROR, "ERROR_INTERNO", DETALLE_INTERNO);
        return problema(traduccion, traza);
    }

    /**
     * Tabla por estado de docs/59 §2 (no por clase de excepción: así una excepción nueva del
     * framework cae en el código correcto sin tocar esta clase).
     */
    private static Traduccion porEstado(HttpStatusCode estado) {
        return switch (estado.value()) {
            case 400 -> new Traduccion(estado, "PETICION_INVALIDA", DETALLE_PETICION);
            case 404 -> new Traduccion(estado, "RUTA_NO_ENCONTRADA", DETALLE_RUTA);
            case 405 -> new Traduccion(estado, "METODO_NO_PERMITIDO", DETALLE_METODO);
            case 406 -> new Traduccion(estado, "FORMATO_NO_ACEPTABLE", DETALLE_FORMATO);
            case 413 -> new Traduccion(estado, "CUERPO_DEMASIADO_GRANDE", DETALLE_CUERPO_GRANDE,
                    null, null);
            case 415 -> new Traduccion(estado, "FORMATO_NO_SOPORTADO", DETALLE_FORMATO_ENVIADO,
                    null, null);
            // Regla documentada arriba: 4xx desconocido -> PETICION_INVALIDA; 5xx -> ERROR_INTERNO.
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
                BASE_TIPO + codigo.toLowerCase().replace('_', '-'),
                TITULOS.getOrDefault(codigo, "Solicitud no válida"),
                traduccion.estado().value(),
                traduccion.detalle(),
                codigo,
                traza,
                traduccion.reintentarEnSegundos(),
                traduccion.requiereCaptcha());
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
                    CodigoInvalido.MENSAJE);
        }
        if (error instanceof InvitacionInvalida) {
            // Un solo código, un solo texto y un solo estado para inventada, vencida, gastada, anulada o de
            // otra persona (docs/83 I12, I13, I19): el texto es el fijo de la clase, nunca uno armado.
            return new Traduccion(HttpStatus.BAD_REQUEST, "INVITACION_INVALIDA", InvitacionInvalida.MENSAJE);
        }
        if (error instanceof InvitacionRequiereSesion) {
            return new Traduccion(HttpStatus.CONFLICT, "INVITACION_REQUIERE_SESION", detalle);
        }
        if (error instanceof ConcurrenciaEnConflicto) {
            return new Traduccion(HttpStatus.CONFLICT, "DATOS_DESACTUALIZADOS", detalle);
        }
        if (error instanceof DemasiadasPeticiones) {
            return new Traduccion(HttpStatus.TOO_MANY_REQUESTS, "DEMASIADAS_PETICIONES",
                    DemasiadasPeticiones.MENSAJE);
        }
        if (error instanceof ContrasenaActualIncorrecta) {
            return new Traduccion(HttpStatus.FORBIDDEN, "CONTRASENA_ACTUAL_INCORRECTA",
                    ContrasenaActualIncorrecta.MENSAJE);
        }
        if (error instanceof CambioDeContrasenaRequerido) {
            return new Traduccion(HttpStatus.FORBIDDEN, "CAMBIO_DE_CONTRASENA_REQUERIDO",
                    CambioDeContrasenaRequerido.MENSAJE);
        }
        if (error instanceof DemasiadosIntentos bloqueo) {
            return new Traduccion(HttpStatus.TOO_MANY_REQUESTS, "DEMASIADOS_INTENTOS", detalle,
                    bloqueo.espera().toSeconds(), bloqueo.requiereCaptcha());
        }
        if (error instanceof DemasiadosEnvios bloqueo) {
            return new Traduccion(HttpStatus.TOO_MANY_REQUESTS, "DEMASIADOS_ENVIOS", detalle,
                    bloqueo.espera().toSeconds(), null);
        }
        if (error instanceof SegundoPasoBloqueado bloqueo) {
            return new Traduccion(HttpStatus.TOO_MANY_REQUESTS, "SEGUNDO_PASO_BLOQUEADO", detalle,
                    bloqueo.espera().toSeconds(), null);
        }
        if (error instanceof SegundoPasoYaConfigurado) {
            return new Traduccion(HttpStatus.CONFLICT, "SEGUNDO_PASO_YA_CONFIGURADO", detalle);
        }
        if (error instanceof SegundoPasoNoConfigurado) {
            return new Traduccion(HttpStatus.CONFLICT, "SEGUNDO_PASO_NO_CONFIGURADO", detalle);
        }
        if (error instanceof SegundoPasoRequerido) {
            return new Traduccion(HttpStatus.FORBIDDEN, "SEGUNDO_PASO_REQUERIDO", detalle);
        }
        if (error instanceof TransicionInvalida || error instanceof MotivoRequerido
                || error instanceof HashInvalido) {
            return new Traduccion(HttpStatus.CONFLICT, "ESTADO_INVALIDO", detalle);
        }
        if (error instanceof SesionInvalida || error instanceof SesionVencida
                || error instanceof SesionRevocada) {
            return new Traduccion(HttpStatus.UNAUTHORIZED, "SESION_INVALIDA", detalle);
        }
        if (error instanceof SinPermisoParaAsignar) {
            return new Traduccion(HttpStatus.FORBIDDEN, "SIN_PERMISO_PARA_ASIGNAR", detalle);
        }
        if (error instanceof SinPermiso) {
            return new Traduccion(HttpStatus.FORBIDDEN, "SIN_PERMISO", detalle);
        }
        if (error instanceof NoPuedesAsignarteEseRol) {
            return new Traduccion(HttpStatus.CONFLICT, "NO_PUEDES_ASIGNARTE_ESE_ROL", detalle);
        }
        if (error instanceof RolYaAsignado) {
            return new Traduccion(HttpStatus.CONFLICT, "ROL_YA_ASIGNADO", detalle);
        }
        if (error instanceof UsuarioNoEncontrado) {
            return new Traduccion(HttpStatus.NOT_FOUND, "USUARIO_NO_ENCONTRADO", detalle);
        }
        if (error instanceof AmbitoInvalido) {
            return new Traduccion(HttpStatus.BAD_REQUEST, "AMBITO_INVALIDO", detalle);
        }
        if (error instanceof RolInvalido) {
            return new Traduccion(HttpStatus.BAD_REQUEST, "ROL_INVALIDO", detalle);
        }
        if (error instanceof CuentaBloqueada || error instanceof UsuarioNoActivo) {
            return new Traduccion(HttpStatus.FORBIDDEN, "CUENTA_BLOQUEADA", detalle);
        }
        if (error instanceof CorreoYaRegistrado) {
            return new Traduccion(HttpStatus.CONFLICT, "CORREO_YA_REGISTRADO", detalle);
        }
        if (error instanceof TelefonoYaRegistrado) {
            return new Traduccion(HttpStatus.CONFLICT, "TELEFONO_YA_REGISTRADO", detalle);
        }
        if (error instanceof CredencialesInvalidas) {
            return new Traduccion(HttpStatus.UNAUTHORIZED, "CREDENCIALES_INVALIDAS", detalle);
        }
        if (error instanceof NombreInvalido) {
            return new Traduccion(HttpStatus.BAD_REQUEST, "NOMBRE_INVALIDO", detalle);
        }
        if (error instanceof CorreoInvalido) {
            return new Traduccion(HttpStatus.BAD_REQUEST, "CORREO_INVALIDO", detalle);
        }
        if (error instanceof TelefonoInvalido) {
            return new Traduccion(HttpStatus.BAD_REQUEST, "TELEFONO_INVALIDO", detalle);
        }
        if (error instanceof ContrasenaDebil) {
            return new Traduccion(HttpStatus.BAD_REQUEST, "CONTRASENA_DEBIL", detalle);
        }
        if (error instanceof MontoInvalido) {
            return new Traduccion(HttpStatus.BAD_REQUEST, "MONTO_INVALIDO", detalle);
        }
        if (error instanceof CalificacionInvalida) {
            return new Traduccion(HttpStatus.BAD_REQUEST, "CALIFICACION_INVALIDA", detalle);
        }
        if (error instanceof FechaNacimientoInvalida) {
            return new Traduccion(HttpStatus.BAD_REQUEST, "FECHA_NACIMIENTO_INVALIDA", detalle,
                    null, null);
        }
        if (error instanceof FechaNacimientoRequerida) {
            return new Traduccion(HttpStatus.BAD_REQUEST, "FECHA_NACIMIENTO_REQUERIDA", detalle,
                    null, null);
        }
        // Un ErrorDominio futuro sin traducción sigue siendo un error mostrable, no un 500.
        return new Traduccion(HttpStatus.BAD_REQUEST, codigoDe(error.getClass()), detalle);
    }

    private static String codigoDe(Class<?> tipo) {
        return tipo.getSimpleName()
                .replaceAll("([a-z])([A-Z])", "$1_$2")
                .toUpperCase(java.util.Locale.ROOT);
    }

    /** Resultado interno de traducir: HTTP, código estable, texto y espera opcional. */
    private record Traduccion(HttpStatusCode estado, String codigo, String detalle,
            Long reintentarEnSegundos, Boolean requiereCaptcha) {

        /** Traducción sin datos de reintento (lo normal). */
        Traduccion(HttpStatusCode estado, String codigo, String detalle) {
            this(estado, codigo, detalle, null, null);
        }
    }
}
