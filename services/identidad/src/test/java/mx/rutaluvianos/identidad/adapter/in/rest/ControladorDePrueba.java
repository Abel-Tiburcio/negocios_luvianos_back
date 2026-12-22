package mx.rutaluvianos.identidad.adapter.in.rest;

import java.time.Duration;
import java.util.Map;

import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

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
 * Controlador de prueba: SOLO existe en {@code src/test}. Cada ruta lanza una excepción distinta
 * para comprobar el contrato del {@link ManejadorDeErrores}. Nunca se empaqueta con el servicio.
 */
@RestController
public class ControladorDePrueba {

    /**
     * Ruta mínima de administración de plataforma (docs/83 S22). Aún no existe ninguna de M1 a M13, así
     * que esta ruta de {@code src/test} hace de ellas: lo que la protege es la regla de
     * {@code /v1/admin/**} de {@code ConfiguracionDeSeguridad}, no esta clase.
     */
    @GetMapping("/v1/admin/prueba")
    public Map<String, String> rutaDeAdministracion() {
        return Map.of("estado", "admin");
    }

    @GetMapping("/prueba/ok")
    public Map<String, String> ok() {
        return Map.of("estado", "ok");
    }

    @GetMapping("/prueba/{caso}")
    public void falla(@PathVariable String caso) {
        switch (caso) {
            case "nombre" -> throw new NombreInvalido("El nombre solo puede tener letras");
            case "correo" -> throw new CorreoInvalido("Revisa tu correo e intenta de nuevo");
            case "telefono" -> throw new TelefonoInvalido("El teléfono debe tener 10 dígitos");
            case "contrasena" -> throw new ContrasenaDebil("La contraseña debe tener al menos 10");
            case "monto" -> throw new MontoInvalido("El monto debe ser mayor que cero");
            case "calificacion" -> throw new CalificacionInvalida("La calificación va de 1 a 5");
            case "fecha-nacimiento" ->
                    throw new FechaNacimientoInvalida("La fecha no puede estar en el futuro");
            case "fecha-requerida" ->
                    throw new FechaNacimientoRequerida("Falta la fecha de nacimiento");
            case "codigo" -> throw new CodigoInvalido();
            case "codigo-vencido" -> throw new CodigoVencido();
            case "codigo-agotado" -> throw new CodigoAgotado();
            case "codigo-usado" -> throw new CodigoYaUsado();
            case "correo-registrado" ->
                    throw new CorreoYaRegistrado("Ese correo ya tiene una cuenta");
            case "telefono-registrado" ->
                    throw new TelefonoYaRegistrado("Ese teléfono ya tiene una cuenta");
            case "transicion" -> throw new TransicionInvalida("Ese cambio de estado no se permite");
            case "motivo" -> throw new MotivoRequerido("Escribe el motivo");
            case "hash" -> throw new HashInvalido("La contraseña debe guardarse cifrada");
            case "concurrencia" -> throw new ConcurrenciaEnConflicto();
            case "credenciales" -> throw new CredencialesInvalidas();
            case "sesion" -> throw new SesionInvalida();
            case "sesion-vencida" -> throw new SesionVencida();
            case "sesion-revocada" -> throw new SesionRevocada();
            case "bloqueada" -> throw new CuentaBloqueada();
            case "no-activo" -> throw new UsuarioNoActivo("Tu cuenta todavía no está activa");
            case "intentos" -> throw new DemasiadosIntentos(Duration.ofMinutes(15), false);
            case "intentos-captcha" -> throw new DemasiadosIntentos(Duration.ofHours(1), true);
            case "envios" -> throw new DemasiadosEnvios(Duration.ofHours(1));
            case "inesperado" -> throw new IllegalStateException(
                    "detalle técnico secreto: la conexión con el servicio interno falló");
            case "ilegal" -> throw new IllegalArgumentException(
                    "argumento técnico secreto que no debe salir al cliente");
            default -> throw new IllegalArgumentException("caso de prueba desconocido: " + caso);
        }
    }

    /** Endpoint POST para probar JSON mal formado (400) y validación de campos (400). */
    @PostMapping("/prueba/cuerpo")
    public Map<String, String> cuerpo(@Valid @RequestBody CuerpoDePrueba cuerpo) {
        return Map.of("estado", "ok");
    }

    /**
     * Parámetro obligatorio con tipo: sirve para el 400 de la decisión 165 (ausente o no
     * convertible), sin depender de ningún endpoint real.
     */
    @GetMapping("/prueba/numero")
    public Map<String, String> numero(@RequestParam("valor") int valor) {
        return Map.of("valor", String.valueOf(valor));
    }

    /**
     * Parámetro con restricción de validación. En Spring 6.1 esta ruta lanza
     * {@code HandlerMethodValidationException}, que <strong>ningún</strong> {@code @ExceptionHandler}
     * de esta aplicación menciona: es la prueba viva de que la clase base de la decisión 168 la
     * atiende sola (antes era un 500, porque caía en {@code Exception.class}).
     */
    @GetMapping("/prueba/pagina")
    public Map<String, String> pagina(@RequestParam("pagina") @Min(1) int pagina) {
        return Map.of("pagina", String.valueOf(pagina));
    }

    /** Lanza un 500 del propio framework (no del negocio): escritura de respuesta imposible. */
    @GetMapping("/prueba/no-escribible")
    public void noEscribible() {
        throw new HttpMessageNotWritableException(
                "detalle técnico secreto: no se pudo serializar la respuesta");
    }

    /** Lanza el 413 que produce el servidor cuando el cuerpo pasa del límite. */
    @GetMapping("/prueba/cuerpo-grande")
    public void cuerpoGrande() {
        throw new MaxUploadSizeExceededException(1024);
    }

    /** Cuerpo mínimo de prueba: el nombre no puede venir vacío. */
    public record CuerpoDePrueba(@NotBlank String nombre) {
    }
}
