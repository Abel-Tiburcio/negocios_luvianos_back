package mx.rutaluvianos.identidad.adapter.in.comando;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintStream;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;

import mx.rutaluvianos.identidad.application.dto.OrigenDelComando;
import mx.rutaluvianos.identidad.application.dto.PrimerAdminCreado;
import mx.rutaluvianos.identidad.application.dto.SolicitudDePrimerAdmin;
import mx.rutaluvianos.identidad.application.port.entrada.CrearPrimerAdmin;
import mx.rutaluvianos.identidad.application.soporte.AuditoriaNoRegistrada;
import mx.rutaluvianos.identidad.domain.error.ErrorDominio;
import mx.rutaluvianos.identidad.domain.valor.Correo;
import mx.rutaluvianos.identidad.domain.valor.NombrePersona;
import mx.rutaluvianos.identidad.domain.valor.Telefono;

/**
 * La conversacion de {@code crear-admin} con quien lo corre en el servidor (docs/52 §2, docs/83 cambio A).
 *
 * <p>Es la <strong>unica puerta</strong> al caso de uso {@link CrearPrimerAdmin}: no hay controlador,
 * ni ruta HTTP, ni nada que lo llame desde fuera (A8). Se escribe como clase normal, sin Spring, para
 * probarla con entrada y salida falsas; {@link ComandoCrearPrimerAdmin} es quien la conecta al arranque.</p>
 *
 * <p>Lo que hace, en orden: (1) comprueba el entorno y que haya una terminal, porque la contraseña se
 * muestra <strong>una sola vez</strong> y no debe acabar en un archivo o en un registro (A2 y A6);
 * (2) pregunta correo, nombre, apellidos y telefono, validandolos con los mismos objetos de valor del
 * registro normal y repitiendo la pregunta si algo viene mal; (3) pide confirmacion, y en produccion
 * una frase escrita (A11); (4) llama al caso de uso; (5) muestra la contraseña.</p>
 *
 * <p>La contraseña solo pasa por {@code salida}, una vez. Nunca se escribe en {@code error}, ni en un
 * log, ni en un mensaje de excepcion: ante un fallo inesperado solo se dice la clase del error.</p>
 *
 * <p>Codigos de salida: {@link #OK} creado · {@link #RECHAZADO} lo nego una regla (ya hay admin, correo
 * en uso) · {@link #USO_INCORRECTO} entorno o terminal invalidos, entrada terminada o sin confirmacion ·
 * {@link #FALLO_TECNICO} error de infraestructura o de auditoria (no quedo nada creado).</p>
 */
public final class ConsolaDelPrimerAdmin {

    public static final int OK = 0;
    public static final int RECHAZADO = 1;
    public static final int USO_INCORRECTO = 2;
    public static final int FALLO_TECNICO = 3;

    /** Frase que se escribe a mano en produccion antes de crear (A11). */
    public static final String FRASE_DE_PRODUCCION = "CREAR ADMIN EN PRODUCCION";

    private static final String RESPUESTA_AFIRMATIVA = "si";
    private static final int INTENTOS_POR_DATO = 3;

    private final CrearPrimerAdmin caso;
    private final BufferedReader entrada;
    private final PrintStream salida;
    private final PrintStream error;
    private final String entorno;
    private final boolean hayTerminal;
    private final boolean permitirSinTerminal;
    private final OrigenDelComando origen;

    public ConsolaDelPrimerAdmin(CrearPrimerAdmin caso, BufferedReader entrada, PrintStream salida,
            PrintStream error, String entorno, boolean hayTerminal, boolean permitirSinTerminal,
            OrigenDelComando origen) {
        this.caso = Objects.requireNonNull(caso, "El caso de uso es obligatorio");
        this.entrada = Objects.requireNonNull(entrada, "La entrada es obligatoria");
        this.salida = Objects.requireNonNull(salida, "La salida es obligatoria");
        this.error = Objects.requireNonNull(error, "La salida de errores es obligatoria");
        this.entorno = entorno == null ? "" : entorno.trim().toLowerCase(Locale.ROOT);
        this.hayTerminal = hayTerminal;
        this.permitirSinTerminal = permitirSinTerminal;
        this.origen = Objects.requireNonNull(origen, "El origen es obligatorio");
    }

    /** Corre la conversacion completa y devuelve el codigo de salida del proceso. */
    public int ejecutar() {
        try {
            return conversar();
        } catch (EntradaTerminada terminada) {
            error.println("Entrada terminada antes de completar los datos. No se creó nada.");
            return USO_INCORRECTO;
        } catch (IOException fallo) {
            error.println("No se pudo leer lo que escribiste. No se creó nada.");
            return USO_INCORRECTO;
        }
    }

    private int conversar() throws IOException {
        boolean produccion = "produccion".equals(entorno);
        if (!produccion && !"desarrollo".equals(entorno) && !"qa".equals(entorno)) {
            error.println("ENTORNO debe ser desarrollo, qa o produccion (hoy: «%s»). No se creó nada."
                    .formatted(entorno.isEmpty() ? "vacío" : entorno));
            return USO_INCORRECTO;
        }
        if (!hayTerminal && !permitirSinTerminal) {
            error.println("""
                    Este comando muestra la contraseña temporal UNA sola vez y necesita una terminal \
                    interactiva: si la salida va a un archivo o a un registro, la contraseña quedaría \
                    guardada. Córrelo directo en la terminal del servidor. No se creó nada.""");
            return USO_INCORRECTO;
        }

        salida.println("== Crear al primer admin de Ruta Luvianos (entorno: %s) =="
                .formatted(produccion ? "PRODUCCIÓN" : entorno));
        salida.println("Se corre UNA sola vez. Si ya existe un admin, se niega y no cambia nada.");

        String nombre = preguntar("Nombre", valor -> new NombrePersona(valor, "Apellido"));
        String apellidos = preguntar("Apellidos", valor -> new NombrePersona("Nombre", valor));
        String correo = preguntar("Correo", Correo::new);
        String telefono = preguntar("Teléfono (10 dígitos)", Telefono::new);

        salida.println();
        salida.println("Se va a crear: %s %s <%s> tel. %s, rol admin, ACTIVO, con correo y teléfono ya verificados."
                .formatted(nombre, apellidos, correo, telefono));
        if (!confirmar(produccion)) {
            error.println("No se confirmó. No se creó nada.");
            return USO_INCORRECTO;
        }

        PrimerAdminCreado creado;
        try {
            creado = caso.ejecutar(new SolicitudDePrimerAdmin(nombre, apellidos, correo, telefono), origen);
        } catch (ErrorDominio rechazo) {
            error.println("No se creó el admin: %s".formatted(rechazo.getMessage()));
            return RECHAZADO;
        } catch (AuditoriaNoRegistrada sinRastro) {
            error.println("No se pudo dejar el rastro de auditoría, así que NO se creó nada.");
            return FALLO_TECNICO;
        } catch (RuntimeException inesperado) {
            // Solo la clase: el mensaje o la causa pueden traer filas de la base.
            error.println("Error inesperado (%s). Se canceló todo: no se creó nada."
                    .formatted(inesperado.getClass().getSimpleName()));
            return FALLO_TECNICO;
        }

        mostrarContrasena(creado);
        return OK;
    }

    /** Pregunta un dato hasta {@value #INTENTOS_POR_DATO} veces; el dominio decide si sirve. */
    private String preguntar(String etiqueta, Function<String, Object> validar) throws IOException {
        for (int intento = 1; intento <= INTENTOS_POR_DATO; intento++) {
            salida.print(etiqueta + ": ");
            salida.flush();
            String texto = leer().trim();
            try {
                validar.apply(texto);
                return texto;
            } catch (ErrorDominio invalido) {
                salida.println("  ✗ %s".formatted(invalido.getMessage()));
            }
        }
        throw new EntradaTerminada();
    }

    private boolean confirmar(boolean produccion) throws IOException {
        if (produccion) {
            salida.println("ESTÁS EN PRODUCCIÓN. Para continuar escribe exactamente: " + FRASE_DE_PRODUCCION);
            salida.print("> ");
            salida.flush();
            return FRASE_DE_PRODUCCION.equals(leer().trim());
        }
        salida.print("¿Crear? Escribe «si» para continuar: ");
        salida.flush();
        return RESPUESTA_AFIRMATIVA.equalsIgnoreCase(leer().trim());
    }

    /** H-02: la temporal sigue vigente hasta que exista el cambio de contraseña (docs/83 A7 pendiente). */
    static final String AVISO_DE_SEGUNDO_PASO = "Completa el segundo paso AHORA, en una terminal que no se grabe; esta contraseña es temporal y hoy no existe cambio de contraseña.";

    private void mostrarContrasena(PrimerAdminCreado creado) {
        salida.println();
        salida.println("Admin creado. Contraseña TEMPORAL (se muestra UNA sola vez; no se guarda en ningún lado):");
        salida.println();
        salida.println("    " + creado.contrasenaTemporal());
        salida.println();
        salida.println("Anótala ahora, en un lugar seguro. Para entrar necesitas además el segundo paso:");
        salida.println("en el primer inicio de sesión se te pedirá configurar la app autenticadora y guardar");
        salida.println("los 8 códigos de recuperación.");
        salida.println();
        salida.println(AVISO_DE_SEGUNDO_PASO);
        salida.flush();
    }

    private String leer() throws IOException {
        String linea = entrada.readLine();
        if (linea == null) {
            throw new EntradaTerminada();
        }
        return linea;
    }

    /** La entrada se acabo (Ctrl+D) o los intentos se agotaron: se aborta sin crear nada. */
    private static final class EntradaTerminada extends RuntimeException {
        private static final long serialVersionUID = 1L;

        EntradaTerminada() {
            super(null, null, false, false);
        }
    }
}
