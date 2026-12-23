package mx.rutaluvianos.catalogo.domain.politica;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Garantiza que un secreto no entre a la auditoria (docs/83, U4; {@code AGENTS.md}: nada
 * sensible en logs ni en rastros).
 *
 * <p>Recorre el {@code antes}/{@code despues} de una fila y <strong>tapa por completo</strong> el
 * valor de toda clave que huela a secreto (contrasena, token, codigo, hash, refresco...), sin
 * dejar ni un pedazo: «ni en claro ni a medias». Tambien tapa los valores de texto que tienen
 * forma de token JWT o de cabecera {@code Bearer}, aunque vengan bajo una clave inocente.</p>
 *
 * <p>La clave se compara <em>normalizada</em> (minusculas, sin acentos, sin guiones ni
 * espacios), asi {@code codigo_de_recuperacion}, {@code codigoDeRecuperacion} y
 * {@code Código-De-Recuperación} caen en la misma regla. Es una lista de fragmentos: prefiere
 * tapar de mas (un {@code codigo_postal}) a dejar pasar un secreto.</p>
 *
 * <p>Los valores admitidos son los que cabe en JSON: texto, numero, booleano, nulo, mapa con
 * claves de texto y lista. Cualquier otra cosa se rechaza, porque no se puede garantizar que no
 * lleve un secreto dentro.</p>
 */
public final class SaneadorDeDatosAuditados {

    /** Lo que se escribe en lugar de un valor secreto. */
    public static final String OCULTO = "[OCULTO]";

    /** Profundidad maxima: protege de estructuras ciclicas o absurdamente anidadas. */
    private static final int PROFUNDIDAD_MAXIMA = 10;

    /**
     * Fragmentos LARGOS (ya normalizados): basta que aparezcan dentro de la clave pegada
     * ({@code codigoDeRecuperacion} -> {@code codigoderecuperacion}). Son lo bastante largos para
     * no aparecer por accidente dentro de una palabra comun.
     */
    private static final List<String> FRAGMENTOS_LARGOS = List.of(
            "contrasena", "password", "passwd", "passw", "clave", "llave", "secret", "token",
            "codigo", "code", "totp", "tarjeta", "refresco", "refresh", "hash", "jwt",
            "authorization", "bearer", "apikey", "privatekey", "recuperacion", "credencial",
            "semilla", "passphrase", "cookie", "signature", "segundopaso", "cardnumber", "numerodetarjeta");

    /**
     * Fragmentos CORTOS: solo cuentan como PALABRA COMPLETA de la clave (segmentos separados por
     * guion, guion bajo, espacio o cambio de mayuscula). Asi {@code pin} tapa {@code pin} y
     * {@code user_pin}, pero NO {@code campin} ni {@code spinner}; {@code key} tapa
     * {@code private_key} pero no {@code monkey}; {@code firma} no tapa {@code confirmar}.
     */
    private static final Set<String> PALABRAS_SECRETAS = Set.of(
            "pwd", "pass", "psw", "contra", "key", "seed", "pin", "nip", "cvv", "cvc", "otp", "tok",
            "session", "sesion", "firma", "mfa", "clabe", "card", "secreto",
            // El costo de un artículo es privado del dueño (docs/84 R12, decisión 221): nunca en claro en un rastro.
            "costo");

    /**
     * Palabras que se pegan a una palabra corta secreta formando UNA sola palabra
     * ({@code userpin}, {@code nuevopin}, {@code masterkey}, {@code sessionkey}, {@code newpass}).
     * Una palabra corta pegada a algo que NO esta aqui no cuenta: {@code campin}, {@code spinner},
     * {@code compass}, {@code passport}, {@code monkey} y {@code keyboard} se quedan sin tapar.
     * Lista cerrada a proposito: es lo que evita las coincidencias absurdas.
     */
    private static final Set<String> AFIJOS = Set.of(
            "user", "usuario", "nuevo", "nueva", "new", "my", "mi", "old", "viejo", "vieja", "actual",
            "current", "master", "session", "sesion", "admin", "app", "confirm", "confirma", "repeat",
            "repetir", "api", "login", "root", "db");

    private static final Pattern FORMA_DE_JWT = Pattern.compile("eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]*");
    private static final Pattern FORMA_DE_BEARER = Pattern.compile("\\bBearer\\s+\\S+", Pattern.CASE_INSENSITIVE);
    private static final Pattern FORMA_DE_CABECERA = Pattern.compile("\\bAuthorization\\s*:", Pattern.CASE_INSENSITIVE);
    private static final Pattern FORMA_DE_PEM = Pattern.compile("-----BEGIN [A-Z ]*(PRIVATE KEY|KEY|CERTIFICATE)-----");
    private static final Pattern FORMA_DE_HASH = Pattern.compile("\\$(argon2(id|i|d)|2[abxy]|pbkdf2[A-Za-z0-9-]*|scrypt)\\$");
    private static final Pattern ASIGNACION_SECRETA = Pattern.compile(
            "(contrasena|contrase\\u00f1a|password|passwd|passw0rd|pwd|secret|secreto|token|clave|llave|apikey|api_key)\\s*[=:]\\s*\\S+",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern MARCAS_DE_ACENTO = Pattern.compile("\\p{M}+");
    private static final Pattern NO_ALFANUMERICO = Pattern.compile("[^a-z0-9]+");
    private static final Pattern LIMITE_DE_PALABRA = Pattern.compile(
            "(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])|(?<=[A-Za-z])(?=[0-9])|(?<=[0-9])(?=[A-Za-z])|[^A-Za-z0-9]+");

    private SaneadorDeDatosAuditados() {
    }

    /**
     * Devuelve una copia profunda, inmutable y sin secretos.
     *
     * @param datos lo que se quiere guardar; {@code null} se queda {@code null}
     * @return el mapa saneado, o {@code null} si no habia datos
     * @throws IllegalArgumentException si hay una clave que no es texto, un valor de un tipo que no
     *                                  cabe en JSON o una estructura demasiado profunda
     */
    public static Map<String, Object> sanear(Map<String, ?> datos) {
        if (datos == null) {
            return null;
        }
        return copiarMapa(datos, 0);
    }

    /**
     * Un texto suelto (por ejemplo el {@code User-Agent}, que escribe quien llama): si tiene forma de secreto
     * se devuelve {@link #OCULTO} completo; si no, el mismo texto. {@code null} se queda {@code null}.
     */
    public static String sanearTexto(String texto) {
        return texto != null && esTextoSecreto(texto) ? OCULTO : texto;
    }

    /** {@code true} si la clave contiene un fragmento largo o una palabra secreta completa. */
    public static boolean esClaveSecreta(String clave) {
        String base = sinAcentosYAnchoCompleto(clave);
        String pegada = NO_ALFANUMERICO.matcher(base.toLowerCase(Locale.ROOT)).replaceAll("");
        if (FRAGMENTOS_LARGOS.stream().anyMatch(pegada::contains)) {
            return true;
        }
        for (String palabra : LIMITE_DE_PALABRA.split(base)) {
            if (esPalabraSecreta(palabra.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    /** Palabra secreta sola, o pegada a un afijo conocido por delante o por detras. */
    private static boolean esPalabraSecreta(String palabra) {
        if (PALABRAS_SECRETAS.contains(palabra)) {
            return true;
        }
        for (String corta : PALABRAS_SECRETAS) {
            if (palabra.length() > corta.length()
                    && ((palabra.endsWith(corta) && AFIJOS.contains(palabra.substring(0, palabra.length() - corta.length())))
                    || (palabra.startsWith(corta) && AFIJOS.contains(palabra.substring(corta.length()))))) {
                return true;
            }
        }
        return false;
    }

    private static Map<String, Object> copiarMapa(Map<?, ?> origen, int profundidad) {
        comprobarProfundidad(profundidad);
        Map<String, Object> copia = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entrada : origen.entrySet()) {
            if (!(entrada.getKey() instanceof String clave)) {
                throw new IllegalArgumentException("Las claves de los datos auditados deben ser texto");
            }
            copia.put(clave, esClaveSecreta(clave) ? OCULTO : copiarValor(entrada.getValue(), profundidad + 1));
        }
        return Collections.unmodifiableMap(copia);
    }

    private static Object copiarValor(Object valor, int profundidad) {
        comprobarProfundidad(profundidad);
        return switch (valor) {
            case null -> null;
            case String texto -> esTextoSecreto(texto) ? OCULTO : texto;
            case Number numero -> numero;
            case Boolean booleano -> booleano;
            case Map<?, ?> mapa -> copiarMapa(mapa, profundidad);
            case Iterable<?> lista -> copiarLista(lista, profundidad);
            default -> throw new IllegalArgumentException(
                    "Tipo no permitido en datos auditados: %s".formatted(valor.getClass().getSimpleName()));
        };
    }

    private static List<Object> copiarLista(Iterable<?> origen, int profundidad) {
        List<Object> copia = new ArrayList<>();
        for (Object elemento : origen) {
            copia.add(copiarValor(elemento, profundidad + 1));
        }
        return Collections.unmodifiableList(copia);
    }

    private static boolean esTextoSecreto(String texto) {
        return FORMA_DE_JWT.matcher(texto).find()
                || FORMA_DE_BEARER.matcher(texto).find()
                || FORMA_DE_CABECERA.matcher(texto).find()
                || FORMA_DE_PEM.matcher(texto).find()
                || FORMA_DE_HASH.matcher(texto).find()
                || ASIGNACION_SECRETA.matcher(texto).find();
    }

    private static void comprobarProfundidad(int profundidad) {
        if (profundidad > PROFUNDIDAD_MAXIMA) {
            throw new IllegalArgumentException("Los datos auditados estan demasiado anidados");
        }
    }

    /** NFKD: quita acentos y convierte los caracteres de ancho completo a su forma normal. */
    private static String sinAcentosYAnchoCompleto(String clave) {
        return MARCAS_DE_ACENTO
                .matcher(Normalizer.normalize(clave == null ? "" : clave, Normalizer.Form.NFKD))
                .replaceAll("");
    }
}
