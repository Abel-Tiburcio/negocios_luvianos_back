package mx.rutaluvianos.identidad.application.dobles;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import mx.rutaluvianos.identidad.application.port.salida.RepositorioIntentosLogin;

/**
 * Doble en memoria de {@link RepositorioIntentosLogin}. Como el adaptador real, cuenta solo los
 * fallos posteriores al ultimo exito de ese correo (docs/55 seccion 5, paso 6).
 */
public final class RepositorioIntentosLoginEnMemoria implements RepositorioIntentosLogin {

    /** Un renglon de la tabla {@code intento_login} (docs/39 seccion 4.1 bis). */
    public record Intento(String correo, String ip, boolean exito, Instant creadoEn) {
    }

    private final List<Intento> intentos = new ArrayList<>();

    @Override
    public void registrar(String correo, String ip, boolean exito, Instant ahora) {
        intentos.add(new Intento(correo, ip, exito, ahora));
    }

    @Override
    public int contarFallidos(String correo, String ip, Instant desde) {
        Instant corte = desde;
        for (Intento intento : intentos) {
            if (mismoCorreo(intento, correo) && intento.exito() && intento.creadoEn().isAfter(desde)) {
                corte = intento.creadoEn().isAfter(corte) ? intento.creadoEn() : corte;
            }
        }
        Instant desdeDondeCuenta = corte;
        return (int) intentos.stream()
                .filter(intento -> mismoCorreo(intento, correo))
                .filter(intento -> !intento.exito())
                .filter(intento -> !intento.creadoEn().isBefore(desdeDondeCuenta))
                .filter(intento -> mismaIp(intento, ip))
                .count();
    }

    private static boolean mismoCorreo(Intento intento, String correo) {
        return intento.correo().equalsIgnoreCase(correo);
    }

    /** Una IP nula o vacia no filtra: cuenta solo por correo, como documenta el puerto. */
    private static boolean mismaIp(Intento intento, String ip) {
        if (ip == null || ip.isBlank()) {
            return true;
        }
        return ip.equals(intento.ip());
    }

    /** No es parte del puerto: lo usan las pruebas para comprobar cuantos intentos se anotaron. */
    public List<Intento> todos() {
        return List.copyOf(intentos);
    }

    public int cuantos() {
        return intentos.size();
    }
}
