package mx.rutaluvianos.catalogo.adapter.out.almacenamiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import mx.rutaluvianos.catalogo.application.soporte.AlmacenamientoNoDisponible;
import mx.rutaluvianos.catalogo.domain.estado.TamanoDeImagen;
import mx.rutaluvianos.catalogo.domain.valor.RutaDeImagen;

/** El adaptador de disco (docs/90 F11, F19, F22): escritura atómica, limpieza y protección contra traversal y enlaces. */
class AlmacenDeImagenesEnDiscoTest {

    @TempDir
    Path raiz;

    @TempDir
    Path fuera;

    AlmacenDeImagenesEnDisco almacen;

    @BeforeEach
    void preparar() {
        almacen = new AlmacenDeImagenesEnDisco(raiz.resolve("fotos"));
    }

    private static String ruta(UUID negocio, UUID foto) {
        return RutaDeImagen.de(negocio, foto, TamanoDeImagen.LADO_200);
    }

    private long archivos() throws IOException {
        try (Stream<Path> s = Files.walk(raiz)) {
            return s.filter(Files::isRegularFile).count();
        }
    }

    @Test
    void guarda_lee_y_elimina_sin_dejar_temporales() throws IOException {
        UUID negocio = UUID.randomUUID();
        String ruta = ruta(negocio, UUID.randomUUID());
        almacen.guardar(ruta, new byte[] {1, 2, 3});
        assertThat(almacen.leer(ruta)).hasValueSatisfying(b -> assertThat(b).containsExactly(1, 2, 3));
        try (Stream<Path> s = Files.list(raiz.resolve("fotos").resolve(negocio.toString()))) {
            assertThat(s.map(p -> p.getFileName().toString())).containsExactly(ruta.substring(ruta.indexOf('/') + 1));
        }
        almacen.eliminar(ruta);
        assertThat(almacen.leer(ruta)).isEmpty();
        almacen.eliminar(ruta);
        assertThat(archivos()).isZero();
        almacen.eliminar(ruta(UUID.randomUUID(), UUID.randomUUID()));
    }

    @Test
    void no_pisa_un_archivo_que_ya_existe() {
        String ruta = ruta(UUID.randomUUID(), UUID.randomUUID());
        almacen.guardar(ruta, new byte[] {1});
        assertThatThrownBy(() -> almacen.guardar(ruta, new byte[] {2})).isInstanceOf(AlmacenamientoNoDisponible.class);
        assertThat(almacen.leer(ruta)).hasValueSatisfying(b -> assertThat(b).containsExactly(1));
    }

    @Test
    void rechaza_rutas_que_no_son_las_del_servidor_sin_escribir_ni_leer_fuera() throws IOException {
        UUID negocio = UUID.randomUUID();
        UUID foto = UUID.randomUUID();
        for (String mala : new String[] {"../escape.webp", "%s/../../escape_200.webp".formatted(negocio), "/etc/passwd", "%s/x.webp".formatted(negocio),
                ruta(negocio, foto).toUpperCase(), "", ruta(negocio, foto).replace("/", "\\")}) {
            assertThatThrownBy(() -> almacen.guardar(mala, new byte[] {9})).as(mala).isInstanceOf(AlmacenamientoNoDisponible.class);
            assertThatThrownBy(() -> almacen.eliminar(mala)).as(mala).isInstanceOf(AlmacenamientoNoDisponible.class);
            assertThat(almacen.leer(mala)).as(mala).isEmpty();
        }
        assertThat(almacen.leer(null)).isEmpty();
        assertThat(archivos()).isZero();
        assertThat(Files.exists(raiz.resolve("escape.webp"))).isFalse();
    }

    @Test
    void un_enlace_simbolico_ni_se_lee_ni_se_escribe_ni_se_sigue() throws IOException {
        UUID negocio = UUID.randomUUID();
        UUID foto = UUID.randomUUID();
        String ruta = ruta(negocio, foto);
        Path carpeta = Files.createDirectories(raiz.resolve("fotos").resolve(negocio.toString()));
        Path secreto = Files.writeString(fuera.resolve("secreto"), "no debe salir");
        Files.createSymbolicLink(carpeta.resolve(ruta.substring(ruta.indexOf('/') + 1)), secreto);
        assertThat(almacen.leer(ruta)).isEmpty();
        assertThatThrownBy(() -> almacen.guardar(ruta, new byte[] {7})).isInstanceOf(AlmacenamientoNoDisponible.class);
        assertThat(Files.readString(secreto)).isEqualTo("no debe salir");
        // Borrar un enlace no borra lo que hay del otro lado.
        almacen.eliminar(ruta);
        assertThat(Files.readString(secreto)).isEqualTo("no debe salir");
        // Una carpeta de negocio que es un enlace a otra parte: ni leer ni escribir.
        UUID negocioEnlazado = UUID.randomUUID();
        Path destino = Files.createDirectory(fuera.resolve("otra"));
        Files.createSymbolicLink(raiz.resolve("fotos").resolve(negocioEnlazado.toString()), destino);
        String rutaEnlazada = ruta(negocioEnlazado, foto);
        Files.writeString(destino.resolve("%s_200.webp".formatted(foto)), "contenido ajeno");
        assertThat(almacen.leer(rutaEnlazada)).isEmpty();
        assertThatThrownBy(() -> almacen.guardar(ruta(negocioEnlazado, UUID.randomUUID()), new byte[] {1}))
                .isInstanceOf(AlmacenamientoNoDisponible.class);
        try (Stream<Path> s = Files.list(destino)) {
            assertThat(s.count()).isEqualTo(1);
        }
    }

    @Test
    void un_enlace_a_otro_archivo_de_la_misma_carpeta_tampoco_se_sirve() throws IOException {
        UUID negocio = UUID.randomUUID();
        String real = ruta(negocio, UUID.randomUUID());
        almacen.guardar(real, new byte[] {5, 5, 5});
        String enlazada = ruta(negocio, UUID.randomUUID());
        Path carpeta = raiz.resolve("fotos").resolve(negocio.toString());
        Files.createSymbolicLink(carpeta.resolve(enlazada.substring(enlazada.indexOf('/') + 1)),
                carpeta.resolve(real.substring(real.indexOf('/') + 1)));
        assertThat(almacen.leer(enlazada)).as("un enlace dentro de la raíz tampoco es una foto").isEmpty();
        assertThat(almacen.leer(real)).isPresent();
    }

    @Test
    void si_la_escritura_falla_no_queda_nada_a_medias_y_el_error_no_dice_la_ruta() throws IOException {
        UUID negocio = UUID.randomUUID();
        // Una carpeta de negocio que en realidad es un archivo: el almacenamiento falla.
        Files.writeString(raiz.resolve("fotos").resolve(negocio.toString()), "soy un archivo");
        assertThatThrownBy(() -> almacen.guardar(ruta(negocio, UUID.randomUUID()), new byte[] {1}))
                .isInstanceOf(AlmacenamientoNoDisponible.class)
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain(raiz.toString()).doesNotContain(negocio.toString()));
        assertThat(archivos()).isEqualTo(1);
    }

    @Test
    void si_falla_el_movimiento_despues_de_escribir_el_temporal_el_temporal_se_borra() throws IOException {
        UUID negocio = UUID.randomUUID();
        List<Path> temporalesVistos = new ArrayList<>();
        AlmacenDeImagenesEnDisco conFallo = new AlmacenDeImagenesEnDisco(raiz.resolve("otras"), (origen, destino) -> {
            // En este punto el temporal YA se escribió completo: se comprueba y se hace fallar el movimiento.
            assertThat(Files.readAllBytes(origen)).containsExactly(1, 2);
            temporalesVistos.add(origen);
            throw new IOException("disco lleno simulado");
        });
        String ruta = ruta(negocio, UUID.randomUUID());
        assertThatThrownBy(() -> conFallo.guardar(ruta, new byte[] {1, 2})).isInstanceOf(AlmacenamientoNoDisponible.class)
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain("disco lleno").doesNotContain(raiz.toString()));
        assertThat(temporalesVistos).hasSize(1);
        assertThat(temporalesVistos.getFirst()).doesNotExist();
        try (Stream<Path> s = Files.list(raiz.resolve("otras").resolve(negocio.toString()))) {
            assertThat(s.count()).as("ni temporal ni archivo final").isZero();
        }
        assertThat(conFallo.leer(ruta)).isEmpty();
    }
}
