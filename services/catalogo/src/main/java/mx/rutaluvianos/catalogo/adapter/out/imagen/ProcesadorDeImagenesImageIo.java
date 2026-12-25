package mx.rutaluvianos.catalogo.adapter.out.imagen;

import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;


import mx.rutaluvianos.catalogo.application.dto.ImagenRecompuesta;
import mx.rutaluvianos.catalogo.application.port.salida.ProcesadorDeImagenes;
import mx.rutaluvianos.catalogo.application.soporte.CodificadorNoDisponible;
import mx.rutaluvianos.catalogo.application.soporte.ProcesadorSaturado;
import mx.rutaluvianos.catalogo.domain.error.ImagenInvalida;
import mx.rutaluvianos.catalogo.domain.estado.TamanoDeImagen;
import mx.rutaluvianos.catalogo.domain.politica.PoliticaDeImagenes;
import mx.rutaluvianos.catalogo.domain.valor.FormatoDeImagen;

/**
 * Recompone una foto con {@code ImageIO}: decide el formato por los bytes, lee SOLO la cabecera para comprobar las medidas
 * (lado y megapíxeles) antes de decodificar un solo píxel, decodifica (con submuestreo si es enorme, para no gastar memoria),
 * endereza según el EXIF, reduce a los tres tamaños sin agrandar y escribe WebP con calidad fija. Los archivos de salida se
 * construyen desde cero a partir de los píxeles: no hay EXIF, GPS, XMP ni perfil de color heredados.
 *
 * <p><strong>Tope de concurrencia:</strong> un {@link Semaphore} deja decodificar a la vez solo a unas pocas fotos
 * ({@code rutaluvianos.imagenes.decodificaciones-simultaneas}); las demás esperan turno hasta {@code espera-maxima} y, si no lo
 * alcanzan, reciben 503. Así 8 subidas de 5 MB no agotan la memoria.</p>
 *
 * <p>El codificador de WebP es {@code com.github.usefulness:webp-imageio} (libwebp por JNI): no existe uno en Java puro.</p>
 */
public class ProcesadorDeImagenesImageIo implements ProcesadorDeImagenes {

    /** Pasa a submuestrear al leer cuando el lado mayor supera esto: deja margen para reducir bien después. */
    private static final int LADO_QUE_PIDE_SUBMUESTREO = 2 * TamanoDeImagen.LADO_1200.ladoMayor();

    private static final System.Logger REGISTRO = System.getLogger(ProcesadorDeImagenesImageIo.class.getName());

    private static final String MENSAJE_SIN_LIBRERIA = """
            La librería nativa de WebP (libwebp, webp-imageio) no carga en este sistema: revisa la arquitectura y la libc, \
            y que el directorio temporal sea escribible (propiedad com.luciad.imageio.webp.tmpdir)""";

    private final int ladoMaximo;
    private final long pixelesMaximos;
    private final float calidad;
    private final Semaphore turnos;
    private final Duration esperaMaxima;

    public ProcesadorDeImagenesImageIo(int ladoMaximo, long pixelesMaximos, int calidadDe0a100, int simultaneas,
            Duration esperaMaxima) {
        if (ladoMaximo <= 0 || pixelesMaximos <= 0 || simultaneas <= 0 || calidadDe0a100 < 1 || calidadDe0a100 > 100) {
            throw new IllegalArgumentException("Los parametros de las fotos no tienen sentido");
        }
        this.ladoMaximo = ladoMaximo;
        this.pixelesMaximos = pixelesMaximos;
        this.calidad = calidadDe0a100 / 100f;
        this.turnos = new Semaphore(simultaneas, true);
        this.esperaMaxima = esperaMaxima;
        // Sin cache en disco: todo en memoria, nada de archivos temporales con contenido de personas.
        ImageIO.setUseCache(false);
        // Falla rápido y claro al arrancar si la librería nativa de WebP no carga (en vez de un 503 en la primera foto).
        try {
            comprobarCodificador();
        } catch (RuntimeException | LinkageError e) {
            throw new IllegalStateException(MENSAJE_SIN_LIBRERIA, e);
        }
    }

    /** Codifica una imagen de 1x1 y comprueba que sale un WebP (cabecera RIFF/WEBP). Sobrescribible solo para las pruebas. */
    protected void comprobarCodificador() {
        byte[] prueba = codificar(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB));
        if (prueba.length < 12 || prueba[0] != 'R' || prueba[1] != 'I' || prueba[8] != 'W' || prueba[9] != 'E') {
            throw new IllegalStateException("El codificador de WebP no produjo un WebP");
        }
    }

    @Override
    public ImagenRecompuesta recomponer(byte[] entrada) {
        FormatoDeImagen formato = FormatoDeImagen.detectar(entrada);
        boolean conTurno = false;
        try {
            conTurno = turnos.tryAcquire(esperaMaxima.toMillis(), TimeUnit.MILLISECONDS);
            if (!conTurno) {
                throw new ProcesadorSaturado();
            }
            return trabajar(entrada, formato);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ProcesadorSaturado();
        } catch (OutOfMemoryError e) {
            REGISTRO.log(System.Logger.Level.ERROR, "Sin memoria al decodificar una foto");
            throw new ProcesadorSaturado();
        } catch (LinkageError e) {
            // UnsatisfiedLinkError, NoClassDefFoundError...: la librería nativa de WebP no está disponible. Sin rutas ni mensaje.
            REGISTRO.log(System.Logger.Level.ERROR, "La libreria de WebP no esta disponible; fallo de tipo {0}", e.getClass().getName());
            throw new CodificadorNoDisponible();
        } finally {
            if (conTurno) {
                turnos.release();
            }
        }
    }

    private ImagenRecompuesta trabajar(byte[] entrada, FormatoDeImagen formato) {
        BufferedImage origen = decodificar(entrada, formato);
        BufferedImage derecha = enderezar(origen, formato == FormatoDeImagen.JPEG ? OrientacionExif.leer(entrada) : 1);
        Map<TamanoDeImagen, byte[]> archivos = new EnumMap<>(TamanoDeImagen.class);
        for (TamanoDeImagen tamano : TamanoDeImagen.values()) {
            archivos.put(tamano, codificar(reducir(derecha, tamano.ladoMayor())));
        }
        return new ImagenRecompuesta(archivos);
    }

    // ------------------------------------------------------------------ decodificar

    protected BufferedImage decodificar(byte[] entrada, FormatoDeImagen formato) {
        ImageReader lector = lectorDe(formato);
        try (ImageInputStream flujo = ImageIO.createImageInputStream(new ByteArrayInputStream(entrada))) {
            lector.setInput(flujo, true, true);
            // Solo la cabecera: aquí todavía no hay un píxel decodificado.
            int ancho = lector.getWidth(0);
            int alto = lector.getHeight(0);
            PoliticaDeImagenes.exigirMedidas(ancho, alto, ladoMaximo, pixelesMaximos);
            ImageReadParam parametros = lector.getDefaultReadParam();
            int factor = formato == FormatoDeImagen.WEBP ? 1 : Math.max(1, Math.max(ancho, alto) / LADO_QUE_PIDE_SUBMUESTREO);
            if (factor > 1) {
                parametros.setSourceSubsampling(factor, factor, 0, 0);
            }
            // Un archivo cortado a la mitad se decodifica "a medias" avisando solo con una advertencia: eso es un archivo dañado.
            boolean[] advertencia = new boolean[1];
            lector.addIIOReadWarningListener((origen, aviso) -> advertencia[0] = true);
            BufferedImage imagen = lector.read(0, parametros);
            if (imagen == null || advertencia[0] || (formato == FormatoDeImagen.PNG && !terminaBien(entrada))) {
                throw new ImagenInvalida("La foto está dañada");
            }
            return imagen;
        } catch (IOException | RuntimeException e) {
            if (e instanceof mx.rutaluvianos.catalogo.domain.error.ErrorDominio dominio) {
                throw dominio;
            }
            // Truncada, corrupta o con un modo que no se sabe leer (por ejemplo CMYK): sin el mensaje, que puede traer el contenido.
            throw new ImagenInvalida("No se pudo leer la foto: está dañada o su formato no es compatible");
        } finally {
            lector.dispose();
        }
    }

    /** Un PNG completo termina con el trozo {@code IEND}; uno cortado no. */
    private static boolean terminaBien(byte[] png) {
        byte[] iend = {'I', 'E', 'N', 'D'};
        for (int i = png.length - 8; i >= 0 && i >= png.length - 4096; i--) {
            if (png[i] == iend[0] && png[i + 1] == iend[1] && png[i + 2] == iend[2] && png[i + 3] == iend[3]) {
                return true;
            }
        }
        return false;
    }

    private static ImageReader lectorDe(FormatoDeImagen formato) {
        String nombre = switch (formato) {
            case JPEG -> "jpeg";
            case PNG -> "png";
            case WEBP -> "webp";
        };
        Iterator<ImageReader> lectores = ImageIO.getImageReadersByFormatName(nombre);
        if (!lectores.hasNext()) {
            throw new IllegalStateException("No hay lector de %s".formatted(nombre));
        }
        return lectores.next();
    }

    // ------------------------------------------------------------------ transformar

    /** Copia a ARGB/RGB estándar aplicando la orientación; así los píxeles ya no dependen del modo de color del archivo. */
    private static BufferedImage enderezar(BufferedImage origen, int orientacion) {
        if (orientacion == 1 && (origen.getType() == BufferedImage.TYPE_INT_RGB || origen.getType() == BufferedImage.TYPE_INT_ARGB)) {
            return origen; // ya está en el formato estándar y derecha: sin una copia más en memoria
        }
        int ancho = origen.getWidth();
        int alto = origen.getHeight();
        boolean alfa = origen.getColorModel().hasAlpha();
        int tipo = alfa ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
        AffineTransform t = OrientacionExif.transformacion(orientacion, ancho, alto);
        boolean cambia = OrientacionExif.intercambiaLados(orientacion);
        BufferedImage destino = new BufferedImage(cambia ? alto : ancho, cambia ? ancho : alto, tipo);
        var g = destino.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            if (t == null) {
                g.drawImage(origen, 0, 0, null);
            } else {
                g.drawImage(origen, t, null);
            }
        } finally {
            g.dispose();
        }
        return destino;
    }

    /** Reduce hasta que el lado mayor mida {@code lado}; una imagen más chica queda igual (nunca se agranda). */
    static BufferedImage reducir(BufferedImage origen, int lado) {
        int mayor = Math.max(origen.getWidth(), origen.getHeight());
        if (mayor <= lado) {
            return origen;
        }
        double escala = (double) lado / mayor;
        int anchoFinal = Math.max(1, (int) Math.round(origen.getWidth() * escala));
        int altoFinal = Math.max(1, (int) Math.round(origen.getHeight() * escala));
        BufferedImage actual = origen;
        // De a mitades mientras sobre más del doble: evita el aliasing de reducir de golpe una foto enorme.
        while (actual.getWidth() / 2 >= anchoFinal && actual.getHeight() / 2 >= altoFinal) {
            actual = pintar(actual, actual.getWidth() / 2, actual.getHeight() / 2);
        }
        return pintar(actual, anchoFinal, altoFinal);
    }

    private static BufferedImage pintar(BufferedImage origen, int ancho, int alto) {
        BufferedImage destino = new BufferedImage(ancho, alto,
                origen.getColorModel().hasAlpha() ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        var g = destino.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(origen, 0, 0, ancho, alto, null);
        } finally {
            g.dispose();
        }
        return destino;
    }

    // ------------------------------------------------------------------ codificar

    private byte[] codificar(BufferedImage imagen) {
        Iterator<ImageWriter> escritores = ImageIO.getImageWritersByMIMEType("image/webp");
        if (!escritores.hasNext()) {
            throw new IllegalStateException("No hay escritor de WebP");
        }
        ImageWriter escritor = escritores.next();
        try (ByteArrayOutputStream salida = new ByteArrayOutputStream();
                ImageOutputStream flujo = ImageIO.createImageOutputStream(salida)) {
            ImageWriteParam parametros = escritor.getDefaultWriteParam();
            parametros.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            parametros.setCompressionType("Lossy");
            parametros.setCompressionQuality(calidad);
            escritor.setOutput(flujo);
            // Sin metadatos de entrada: lo único que se escribe son los píxeles.
            escritor.write(null, new IIOImage(imagen, null, null), parametros);
            flujo.flush();
            return salida.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo codificar la foto", e);
        } finally {
            escritor.dispose();
        }
    }
}
