package mx.rutaluvianos.identidad.application.soporte;

import java.util.List;
import java.util.Objects;

import mx.rutaluvianos.identidad.domain.estado.ViaDelSegundoPaso;

/**
 * La marca que lleva el acceso de quien pasó el segundo paso: el claim {@code amr} (RFC 8176,
 * «authentication methods references»), docs/83 S21.
 *
 * <p>Un solo lugar para el nombre del claim y sus valores, porque lo escribe el emisor del token y lo lee
 * la autorización de las rutas (S22): si cada uno tuviera su propia cadena, un error de ortografía
 * dejaría las rutas del admin abiertas o cerradas sin que ninguna prueba lo note.</p>
 */
public final class MarcaDeSegundoPaso {

    /** Nombre del claim. */
    public static final String CLAIM = "amr";

    /** Se autenticó con contraseña. */
    public static final String CONTRASENA = "pwd";

    /** Se autenticó con más de un factor: es el valor que exigen las rutas del admin. */
    public static final String MULTIFACTOR = "mfa";

    private MarcaDeSegundoPaso() {
    }

    /** El valor del claim para una sesión que pasó el segundo paso con esa vía. */
    public static List<String> valores(ViaDelSegundoPaso via) {
        Objects.requireNonNull(via, "La vía del segundo paso es obligatoria");
        return List.of(CONTRASENA, MULTIFACTOR, via.codigo());
    }

    /** {@code true} si el valor del claim es la marca del segundo paso. */
    public static boolean contieneMultifactor(List<String> valores) {
        return valores != null && valores.contains(MULTIFACTOR);
    }
}
