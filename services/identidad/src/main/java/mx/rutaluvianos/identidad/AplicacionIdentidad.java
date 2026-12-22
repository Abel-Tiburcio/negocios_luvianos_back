package mx.rutaluvianos.identidad;

import mx.rutaluvianos.identidad.adapter.in.comando.ArranqueDeComando;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;

/**
 * Arranque del servicio {@code identidad} (entrega 6a, docs/59).
 *
 * <p>Vive en {@code adapter/} a propósito: es el <strong>borde de composición</strong>, el único
 * lugar que conoce a la vez el núcleo, los adaptadores de entrada y los de salida. El núcleo
 * ({@code domain/} y {@code application/}) sigue sin saber que Spring existe.</p>
 *
 * <p>Las entidades JPA están en {@code adapter/out/persistencia}, fuera del paquete de esta
 * clase, por eso se declaran con {@link EntityScan}. El esquema lo manda Flyway
 * ({@code ddl-auto: validate}, docs/56 §7): Hibernate solo comprueba, nunca crea ni cambia
 * tablas.</p>
 */
@SpringBootApplication(scanBasePackages = "mx.rutaluvianos.identidad")
@EntityScan(basePackages = "mx.rutaluvianos.identidad.adapter.out.persistencia")
public class AplicacionIdentidad {

    public static void main(String[] argumentos) {
        // Modo comando (crear-admin): sin abrir ningun puerto y termina al acabar. Solo se activa con el
        // argumento explicito --rutaluvianos.comando=...; el servicio normal nunca lo ejecuta.
        if (ArranqueDeComando.pideComando(argumentos)) {
            System.exit(ArranqueDeComando.ejecutar(AplicacionIdentidad.class, argumentos));
            return;
        }
        SpringApplication.run(AplicacionIdentidad.class, argumentos);
    }
}
