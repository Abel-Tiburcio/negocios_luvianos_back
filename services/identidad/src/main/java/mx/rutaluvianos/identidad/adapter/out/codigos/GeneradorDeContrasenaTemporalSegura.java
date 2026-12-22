package mx.rutaluvianos.identidad.adapter.out.codigos;

import java.security.SecureRandom;
import java.util.random.RandomGenerator;

import org.springframework.stereotype.Component;

import mx.rutaluvianos.identidad.application.port.salida.GeneradorDeContrasenaTemporal;

/**
 * Contraseña temporal del primer admin con {@link SecureRandom} (docs/83 A2).
 *
 * <p>25 caracteres en cinco grupos de cinco separados por guion ({@code Kq7Zt-m3VxA-...}), tomados de
 * un alfabeto sin los caracteres que se confunden al leerlos (sin {@code 0 O 1 l I}), unos 145 bits de
 * azar. Cada caracter se elige con {@link SecureRandom#nextInt(int)}, que descarta los valores que
 * sesgarian el resultado. Siempre trae mayuscula, minuscula y numero.</p>
 *
 * <p>Este adaptador no guarda ni registra lo que genera: la contraseña vive solo en el valor que
 * devuelve.</p>
 */
@Component
public class GeneradorDeContrasenaTemporalSegura implements GeneradorDeContrasenaTemporal {

    private static final String MINUSCULAS = "abcdefghijkmnpqrstuvwxyz";
    private static final String MAYUSCULAS = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String NUMEROS = "23456789";
    private static final String ALFABETO = MINUSCULAS + MAYUSCULAS + NUMEROS;
    private static final int GRUPOS = 5;
    private static final int LARGO_DEL_GRUPO = 5;

    private final RandomGenerator azar;

    /** Produccion: siempre {@link SecureRandom}. */
    public GeneradorDeContrasenaTemporalSegura() {
        this(new SecureRandom());
    }

    /** Para pruebas: permite inyectar la fuente de azar y comprobar que de verdad se usa. */
    GeneradorDeContrasenaTemporalSegura(RandomGenerator azar) {
        this.azar = azar;
    }

    /** La fuente de azar en uso (para que una prueba vigile que sigue siendo criptografica). */
    RandomGenerator azarEnUso() {
        return azar;
    }

    @Override
    public String generar() {
        char[] caracteres = new char[GRUPOS * LARGO_DEL_GRUPO];
        do {
            for (int i = 0; i < caracteres.length; i++) {
                caracteres[i] = ALFABETO.charAt(azar.nextInt(ALFABETO.length()));
            }
        } while (!tieneDeCadaClase(caracteres));

        StringBuilder texto = new StringBuilder(caracteres.length + GRUPOS - 1);
        for (int i = 0; i < caracteres.length; i++) {
            if (i > 0 && i % LARGO_DEL_GRUPO == 0) {
                texto.append('-');
            }
            texto.append(caracteres[i]);
        }
        return texto.toString();
    }

    private static boolean tieneDeCadaClase(char[] caracteres) {
        boolean minuscula = false;
        boolean mayuscula = false;
        boolean numero = false;
        for (char caracter : caracteres) {
            minuscula |= MINUSCULAS.indexOf(caracter) >= 0;
            mayuscula |= MAYUSCULAS.indexOf(caracter) >= 0;
            numero |= NUMEROS.indexOf(caracter) >= 0;
        }
        return minuscula && mayuscula && numero;
    }
}
