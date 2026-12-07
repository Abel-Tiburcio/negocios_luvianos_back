package mx.rutaluvianos.identidad.application.dobles;

import java.util.function.Supplier;

import mx.rutaluvianos.identidad.application.port.salida.Transaccion;

/**
 * Doble de {@link Transaccion} para las pruebas del nucleo: ejecuta el bloque y ya esta.
 *
 * <p>Sin base de datos no hay nada que revertir; sirve para que los casos de uso se comporten
 * igual que en produccion cuando todo va bien. El todo-o-nada de verdad (que un fallo no deje
 * una cuenta a medias) se prueba contra PostgreSQL en {@code RegistroAtomicoTest}. Si este doble
 * abriera algo, las pruebas del nucleo dejarian de ser Java puro.</p>
 */
public final class TransaccionDirecta implements Transaccion {

    @Override
    public <T> T ejecutar(Supplier<T> trabajo) {
        return trabajo.get();
    }
}
