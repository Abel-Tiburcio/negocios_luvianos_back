package mx.rutaluvianos.catalogo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;

/**
 * Arranque del servicio {@code catalogo} (docs/84, paso 1).
 *
 * <p>Es el borde de composición: el único lugar que conoce a la vez el núcleo y los adaptadores. El
 * núcleo ({@code domain/} y {@code application/}) no sabe que Spring existe. Las entidades JPA están en
 * {@code adapter/out/persistencia}, por eso se declaran con {@link EntityScan}. El esquema lo manda
 * Flyway; Hibernate solo valida.</p>
 */
@SpringBootApplication(scanBasePackages = "mx.rutaluvianos.catalogo")
@EntityScan(basePackages = "mx.rutaluvianos.catalogo.adapter.out.persistencia")
public class AplicacionCatalogo {

    public static void main(String[] argumentos) {
        SpringApplication.run(AplicacionCatalogo.class, argumentos);
    }
}
