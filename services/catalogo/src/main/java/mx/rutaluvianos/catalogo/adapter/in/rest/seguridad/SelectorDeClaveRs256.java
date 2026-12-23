package mx.rutaluvianos.catalogo.adapter.in.rest.seguridad;

import java.security.Key;
import java.security.interfaces.RSAPublicKey;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.KeySourceException;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKMatcher;
import com.nimbusds.jose.jwk.JWKSelector;
import com.nimbusds.jose.jwk.KeyType;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.JWSKeySelector;
import com.nimbusds.jose.proc.SecurityContext;

/**
 * Elige la clave pública que verifica un token, con las reglas de `identidad` (docs/70, decisión 241):
 *
 * <ul>
 *   <li>solo {@code alg = RS256}: HS256, {@code none} y cualquier otro algoritmo no obtienen ninguna clave
 *       (así tampoco funciona el truco de firmar con HMAC usando la clave pública como secreto);</li>
 *   <li>el token <strong>debe traer {@code kid}</strong> y el JWKS debe conocerlo: sin {@code kid} o con uno
 *       desconocido no hay clave (el selector estándar sin {@code kid} aceptaría cualquiera);</li>
 *   <li>un {@code kid} repetido en el JWKS (dos claves con el mismo) es ambiguo y no da clave;</li>
 *   <li>solo claves RSA de firma ({@code use = sig} o sin {@code use}) de 2048 bits o más.</li>
 * </ul>
 *
 * <p>La rotación sale sola: ante un {@code kid} que no está en el conjunto en caché, la fuente de claves
 * vuelve a pedir el JWKS (con tope de frecuencia). Si el JWKS no se puede leer, la excepción sube y el token
 * se rechaza: falla cerrada.</p>
 */
public final class SelectorDeClaveRs256 implements JWSKeySelector<SecurityContext> {

    /** Tamaño mínimo del módulo RSA aceptado. */
    static final int BITS_MINIMOS = 2048;

    private final JWKSource<SecurityContext> fuente;

    public SelectorDeClaveRs256(JWKSource<SecurityContext> fuente) {
        this.fuente = Objects.requireNonNull(fuente, "La fuente de claves es obligatoria");
    }

    @Override
    public List<? extends Key> selectJWSKeys(JWSHeader cabecera, SecurityContext contexto)
            throws KeySourceException {
        if (!JWSAlgorithm.RS256.equals(cabecera.getAlgorithm())) {
            return List.of();
        }
        String kid = cabecera.getKeyID();
        if (kid == null || kid.isBlank()) {
            return List.of();
        }
        // Primero TODAS las claves con ese kid, de cualquier tipo: un JWKS con el kid repetido es ambiguo (no se
        // sabe cuál firmó) y se rechaza completo en vez de probar una y otra.
        List<JWK> conEseKid = fuente.get(new JWKSelector(new JWKMatcher.Builder().keyID(kid).build()), contexto);
        if (conEseKid.size() != 1) {
            return List.of();
        }
        JWKMatcher coincide = new JWKMatcher.Builder()
                .keyType(KeyType.RSA)
                .keyID(kid)
                .keyUses(KeyUse.SIGNATURE, null)
                .build();
        List<Key> claves = new ArrayList<>();
        for (JWK jwk : conEseKid) {
            if (coincide.matches(jwk) && jwk instanceof RSAKey rsa) {
                try {
                    RSAPublicKey publica = rsa.toRSAPublicKey();
                    if (publica.getModulus().bitLength() >= BITS_MINIMOS) {
                        claves.add(publica);
                    }
                } catch (JOSEException clavePocoUtil) {
                    // Una clave que no se puede leer no verifica nada.
                }
            }
        }
        return claves;
    }
}
