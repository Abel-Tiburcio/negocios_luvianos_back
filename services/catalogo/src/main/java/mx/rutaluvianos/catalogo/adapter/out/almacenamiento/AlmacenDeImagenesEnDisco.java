package mx.rutaluvianos.catalogo.adapter.out.almacenamiento;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Optional;
import java.util.UUID;

import mx.rutaluvianos.catalogo.application.port.salida.AlmacenDeImagenes;
import mx.rutaluvianos.catalogo.application.soporte.AlmacenamientoNoDisponible;
import mx.rutaluvianos.catalogo.domain.valor.RutaDeImagen;

/**
 * Las fotos en una carpeta del servidor ({@code rutaluvianos.imagenes.carpeta}): un subdirectorio por negocio y, adentro, los
 * tres WebP de cada foto. MinIO lo sustituirá detrás del mismo puerto (docs/90 decisión 1).
 *
 * <p><strong>Escritura atómica:</strong> se escribe un archivo temporal dentro de la carpeta del negocio y se mueve (rename
 * atómico) a su nombre definitivo; si algo falla el temporal se borra. Nadie ve jamás un archivo a medias.</p>
 *
 * <p><strong>Contra el path traversal y los enlaces simbólicos:</strong> (1) solo se aceptan rutas con la forma exacta de
 * {@link RutaDeImagen} (UUID/UUID_tamaño.webp), así que no hay {@code ..}, barras ni nombres libres; (2) la carpeta del negocio
 * no puede ser un enlace simbólico y su ruta real tiene que seguir dentro de la raíz real; (3) un archivo que es un enlace
 * simbólico no se lee ni se escribe.</p>
 */
public class AlmacenDeImagenesEnDisco implements AlmacenDeImagenes {

    private static final System.Logger REGISTRO = System.getLogger(AlmacenDeImagenesEnDisco.class.getName());

    /** Un archivo de salida nunca pasa de esto (los tres tamaños son pequeños); protege de leer algo enorme puesto a mano. */
    private static final long LECTURA_MAXIMA_EN_BYTES = 16L * 1024 * 1024;

    /** Cómo se mueve el temporal a su nombre final; solo cambia en las pruebas (para inyectar un fallo después de escribir). */
    @FunctionalInterface
    interface Movedor {
        void mover(Path origen, Path destino) throws IOException;
    }

    private final Path raiz;
    private final Movedor movedor;

    public AlmacenDeImagenesEnDisco(Path raiz) {
        this(raiz, (origen, destino) -> {
            try {
                Files.move(origen, destino, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(origen, destino);
            }
        });
    }

    AlmacenDeImagenesEnDisco(Path raiz, Movedor movedor) {
        this.movedor = movedor;
        try {
            Files.createDirectories(raiz);
            this.raiz = raiz.toRealPath();
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo preparar la carpeta de las imagenes", e);
        }
    }

    @Override
    public void guardar(String ruta, byte[] contenido) {
        Path destino = null;
        Path temporal = null;
        try {
            destino = resolver(ruta, true);
            if (Files.exists(destino, LinkOption.NOFOLLOW_LINKS)) {
                // Los nombres llevan un UUID nuevo: que ya exista es un error, nunca se pisa un archivo.
                throw new IOException("ya existe");
            }
            temporal = destino.resolveSibling(".tmp-%s".formatted(UUID.randomUUID()));
            try (FileChannel canal = FileChannel.open(temporal, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                ByteBuffer buffer = ByteBuffer.wrap(contenido);
                while (buffer.hasRemaining()) {
                    canal.write(buffer);
                }
                canal.force(true);
            }
            movedor.mover(temporal, destino);
        } catch (IOException | RuntimeException e) {
            borrarTemporal(temporal);
            // Sin la ruta ni el mensaje del sistema: pueden revelar la estructura del servidor.
            REGISTRO.log(System.Logger.Level.ERROR, "No se pudo escribir un archivo de foto; fallo de tipo {0}", e.getClass().getName());
            throw new AlmacenamientoNoDisponible();
        }
    }

    @Override
    public void eliminar(String ruta) {
        try {
            if (RutaDeImagen.esValida(ruta)
                    && !Files.exists(raiz.resolve(RutaDeImagen.negocioDe(ruta).toString()), LinkOption.NOFOLLOW_LINKS)) {
                return; // ya no hay nada que borrar
            }
            Path archivo = resolver(ruta, false);
            Files.deleteIfExists(archivo);
        } catch (IOException | RuntimeException e) {
            REGISTRO.log(System.Logger.Level.ERROR, "No se pudo borrar un archivo de foto; fallo de tipo {0}", e.getClass().getName());
            throw new AlmacenamientoNoDisponible();
        }
    }

    @Override
    public Optional<byte[]> leer(String ruta) {
        try {
            if (!RutaDeImagen.esValida(ruta)) {
                return Optional.empty();
            }
            Path archivo = resolver(ruta, false);
            if (!Files.isRegularFile(archivo, LinkOption.NOFOLLOW_LINKS) || Files.size(archivo) > LECTURA_MAXIMA_EN_BYTES) {
                return Optional.empty();
            }
            // La ruta real (ya sin enlaces) sigue dentro de la raíz real.
            if (!archivo.toRealPath().startsWith(raiz)) {
                return Optional.empty();
            }
            return Optional.of(Files.readAllBytes(archivo));
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
    }

    /** La ruta absoluta del archivo, comprobando la forma, que la carpeta del negocio no sea un enlace y que siga dentro de la raíz. */
    private Path resolver(String ruta, boolean crearCarpeta) throws IOException {
        if (!RutaDeImagen.esValida(ruta)) {
            throw new IOException("ruta no valida");
        }
        Path carpeta = raiz.resolve(RutaDeImagen.negocioDe(ruta).toString());
        if (crearCarpeta && !Files.exists(carpeta, LinkOption.NOFOLLOW_LINKS)) {
            Files.createDirectory(carpeta);
        }
        if (Files.isSymbolicLink(carpeta) || !Files.isDirectory(carpeta, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("carpeta no valida");
        }
        if (!carpeta.toRealPath().equals(carpeta)) {
            throw new IOException("carpeta fuera de la raiz");
        }
        Path archivo = carpeta.resolve(ruta.substring(ruta.indexOf('/') + 1)).normalize();
        if (!archivo.getParent().equals(carpeta)) {
            throw new IOException("archivo fuera de su carpeta");
        }
        return archivo;
    }

    private static void borrarTemporal(Path temporal) {
        if (temporal != null) {
            try {
                Files.deleteIfExists(temporal);
            } catch (IOException e) {
                REGISTRO.log(System.Logger.Level.ERROR, "No se pudo borrar un temporal de foto");
            }
        }
    }
}
