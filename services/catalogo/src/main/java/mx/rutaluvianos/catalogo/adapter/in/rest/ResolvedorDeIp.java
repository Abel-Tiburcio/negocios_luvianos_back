package mx.rutaluvianos.catalogo.adapter.in.rest;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Locale;

import jakarta.servlet.http.HttpServletRequest;

/**
 * De dónde sale «la IP de quien llama» .
 *
 * <p><strong>Por defecto, la IP de la conexión</strong> ({@code getRemoteAddr}): es la única que quien llama
 * no puede inventar. {@code X-Forwarded-For}, {@code Forwarded} y {@code X-Real-IP} <strong>nunca</strong>
 * se leen: son cabeceras que cualquiera escribe y, si se creyeran, bastaría una IP distinta en cada
 * petición para saltarse el tope.</p>
 *
 * <p>Solo con {@code CATALOGO_PROXY_CONFIABLE=true} (servicio detrás del túnel de Cloudflare, único
 * camino de entrada) se lee {@code CF-Connecting-IP}: Cloudflare la escribe y reemplaza la que mande el
 * cliente. Aun así debe tener forma de IP; si no la tiene, se usa la de la conexión. Se normaliza a su
 * forma canónica para que {@code ::1} y {@code 0:0:0:0:0:0:0:1} sean la misma llave.</p>
 *
 * <p>Si el servicio recibe tráfico directo, <strong>no</strong> se activa: cualquiera podría mandar esa
 * cabecera.</p>
 */
public class ResolvedorDeIp {

    /** Cabecera que pone Cloudflare con la IP real del visitante. */
    public static final String CABECERA_DE_CLOUDFLARE = "CF-Connecting-IP";

    private final boolean proxyConfiable;

    public ResolvedorDeIp(boolean proxyConfiable) {
        this.proxyConfiable = proxyConfiable;
    }

    /**
     * La IP para <strong>auditar</strong>: la canónica, o {@code null} si no hay una con forma de dirección (por
     * ejemplo una IPv6 con zona {@code %eth0}); en la auditoría un valor raro cancelaría la operación.
     */
    public String ipParaAuditoria(HttpServletRequest peticion) {
        if (proxyConfiable) {
            String canonica = canonica(peticion.getHeader(CABECERA_DE_CLOUDFLARE));
            if (canonica != null) {
                return canonica;
            }
        }
        return canonica(sinZona(peticion.getRemoteAddr()));
    }

    private static String sinZona(String direccion) {
        if (direccion == null) {
            return null;
        }
        int zona = direccion.indexOf('%');
        return zona >= 0 ? direccion.substring(0, zona) : direccion;
    }

    /** La IP para <strong>limitar</strong>: la canónica o, si no hay, el texto de la conexión (nunca {@code null}). */
    public String ipDe(HttpServletRequest peticion) {
        if (proxyConfiable) {
            String reenviada = peticion.getHeader(CABECERA_DE_CLOUDFLARE);
            String canonica = canonica(reenviada);
            if (canonica != null) {
                return canonica;
            }
        }
        String remota = sinZona(peticion.getRemoteAddr());
        String canonicaRemota = canonica(remota);
        return canonicaRemota != null ? canonicaRemota : (remota == null ? "" : remota.trim());
    }

    /** La IP en su forma canónica, o {@code null} si el texto no es una dirección IP escrita con números. */
    static String canonica(String texto) {
        if (texto == null) {
            return null;
        }
        String limpio = texto.trim();
        byte[] bytes = limpio.contains(":") ? ipv6(limpio) : ipv4(limpio);
        if (bytes == null) {
            return null;
        }
        try {
            // A partir de bytes no hay resolución de nombres: es solo darle formato.
            return InetAddress.getByAddress(bytes).getHostAddress().toLowerCase(Locale.ROOT);
        } catch (UnknownHostException imposible) {
            return null;
        }
    }

    private static byte[] ipv4(String texto) {
        String[] partes = texto.split("\\.", -1);
        if (partes.length != 4) {
            return null;
        }
        byte[] bytes = new byte[4];
        for (int i = 0; i < 4; i++) {
            String parte = partes[i];
            if (parte.isEmpty() || parte.length() > 3 || !parte.chars().allMatch(c -> c >= '0' && c <= '9')) {
                return null;
            }
            int valor = Integer.parseInt(parte);
            if (valor > 255) {
                return null;
            }
            bytes[i] = (byte) valor;
        }
        return bytes;
    }

    private static byte[] ipv6(String texto) {
        if (texto.length() > 39 || texto.indexOf('%') >= 0) {
            return null;
        }
        int doble = texto.indexOf("::");
        if (doble >= 0 && texto.indexOf("::", doble + 1) >= 0) {
            return null;
        }
        String[] izquierda = grupos(doble >= 0 ? texto.substring(0, doble) : texto);
        String[] derecha = doble >= 0 ? grupos(texto.substring(doble + 2)) : new String[0];
        if (izquierda == null || derecha == null) {
            return null;
        }
        int total = izquierda.length + derecha.length;
        if (doble >= 0 ? total > 7 : total != 8) {
            return null;
        }
        byte[] bytes = new byte[16];
        if (!llenar(bytes, 0, izquierda) || !llenar(bytes, 16 - derecha.length * 2, derecha)) {
            return null;
        }
        return bytes;
    }

    private static String[] grupos(String texto) {
        if (texto.isEmpty()) {
            return new String[0];
        }
        String[] partes = texto.split(":", -1);
        for (String parte : partes) {
            if (parte.isEmpty() || parte.length() > 4 || !parte.chars().allMatch(ResolvedorDeIp::esHexadecimal)) {
                return null;
            }
        }
        return partes;
    }

    private static boolean llenar(byte[] destino, int desde, String[] grupos) {
        int posicion = desde;
        for (String grupo : grupos) {
            int valor = Integer.parseInt(grupo, 16);
            destino[posicion++] = (byte) (valor >> 8);
            destino[posicion++] = (byte) valor;
        }
        return true;
    }

    private static boolean esHexadecimal(int c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    }
}
