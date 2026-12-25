package mx.rutaluvianos.catalogo.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import mx.rutaluvianos.catalogo.application.caso.ServicioLeerImagenPublica;
import mx.rutaluvianos.catalogo.application.port.salida.AlmacenDeImagenes;
import mx.rutaluvianos.catalogo.domain.error.ImagenNoEncontrada;

/** F19: la ruta se valida ANTES de tocar el almacenamiento, aunque el almacenamiento «tuviera» cualquier cosa. */
class ServicioLeerImagenPublicaTest {

    private final List<String> consultadas = new ArrayList<>();

    private final AlmacenDeImagenes almacenQueTodoLoTiene = new AlmacenDeImagenes() {
        @Override
        public void guardar(String ruta, byte[] contenido) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void eliminar(String ruta) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<byte[]> leer(String ruta) {
            consultadas.add(ruta);
            return Optional.of(new byte[] {1, 2, 3});
        }
    };

    @Test
    void solo_las_rutas_con_la_forma_del_servidor_llegan_al_almacenamiento() {
        ServicioLeerImagenPublica servicio = new ServicioLeerImagenPublica(almacenQueTodoLoTiene);
        String negocio = UUID.randomUUID().toString();
        String archivo = "%s_200.webp".formatted(UUID.randomUUID());
        assertThat(servicio.ejecutar(negocio, archivo)).containsExactly(1, 2, 3);
        assertThat(consultadas).containsExactly("%s/%s".formatted(negocio, archivo));
        consultadas.clear();
        for (String[] mala : new String[][] {{"..", "passwd"}, {negocio, "../x_200.webp"}, {negocio, "x.webp"}, {"etc", "passwd"},
                {negocio.toUpperCase(), archivo}, {negocio, archivo.replace("webp", "png")}, {negocio, archivo + "/"}}) {
            assertThatThrownBy(() -> servicio.ejecutar(mala[0], mala[1])).isInstanceOf(ImagenNoEncontrada.class);
        }
        assertThat(consultadas).as("ninguna ruta rara llegó al almacenamiento").isEmpty();
    }
}
