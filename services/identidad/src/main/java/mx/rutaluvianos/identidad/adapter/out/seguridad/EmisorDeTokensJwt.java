package mx.rutaluvianos.identidad.adapter.out.seguridad;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

import mx.rutaluvianos.identidad.application.dto.TokenDeAcceso;
import mx.rutaluvianos.identidad.application.port.salida.EmisorDeTokens;
import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Emite el JWT de acceso con HS256 (docs/70 §3.1, decisión 192).
 *
 * <p>Los claims son <strong>exactamente</strong> los del documento y ninguno más:</p>
 *
 * <pre>
 * iss  emisor configurado (rutaluvianos-identidad)
 * sub  id del usuario
 * sid  id de la sesión (permite revocar por sesión)
 * est  ACTIVO | PENDIENTE | SUSPENDIDO
 * rol  lista de roles aprobados (vacía hasta la entrega 7a)
 * iat  instante de emisión
 * exp  iat + rutaluvianos.jwt.acceso-ttl (15 min; 12 h en el perfil qa)
 * </pre>
 *
 * <p><strong>Nada de datos personales:</strong> ni correo, ni teléfono, ni nombre. Quien intercepte
 * el token (que viaja por HTTPS) obtiene un identificador opaco, no a la persona. Lo comprueba la
 * prueba {@code elJwtNoLlevaDatosPersonales}.</p>
 *
 * <p>Firmar es infraestructura: por eso vive aquí y no en el núcleo. El caso de uso solo pide
 * «emite el token de esta sesión» a través del puerto {@link EmisorDeTokens}.</p>
 */
@Component
public class EmisorDeTokensJwt implements EmisorDeTokens {

    /** Claim con el identificador de la sesión (docs/70 §3.1). */
    static final String CLAIM_SESION = "sid";

    /** Claim con el estado de la cuenta. */
    static final String CLAIM_ESTADO = "est";

    /** Claim con los roles aprobados; vacío hasta la entrega 7a. */
    static final String CLAIM_ROLES = "rol";

    private final JwtEncoder codificador;
    private final String emisor;
    private final Duration vigencia;

    public EmisorDeTokensJwt(JwtEncoder codificador,
            @Value("${rutaluvianos.jwt.emisor}") String emisor,
            @Value("${rutaluvianos.jwt.acceso-ttl}") Duration vigencia) {
        this.codificador = Objects.requireNonNull(codificador, "El codificador de JWT es obligatorio");
        this.emisor = Objects.requireNonNull(emisor, "El emisor del JWT es obligatorio");
        Objects.requireNonNull(vigencia, "La vigencia del acceso es obligatoria");
        if (vigencia.isZero() || vigencia.isNegative()) {
            throw new IllegalStateException(
                    "rutaluvianos.jwt.acceso-ttl tiene que ser mayor que cero: %s".formatted(vigencia));
        }
        this.vigencia = vigencia;
    }

    @Override
    public TokenDeAcceso emitir(SesionId sesionId, UsuarioId usuarioId, EstadoUsuario estado,
            Instant emitidoEn) {
        Objects.requireNonNull(sesionId, "La sesión del token es obligatoria");
        Objects.requireNonNull(usuarioId, "El usuario del token es obligatorio");
        Objects.requireNonNull(estado, "El estado del token es obligatorio");
        Objects.requireNonNull(emitidoEn, "El instante de emisión es obligatorio");

        Instant expira = emitidoEn.plus(vigencia);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(emisor)
                .subject(usuarioId.valor().toString())
                .claim(CLAIM_SESION, sesionId.valor().toString())
                .claim(CLAIM_ESTADO, estado.name())
                .claim(CLAIM_ROLES, List.of())
                .issuedAt(emitidoEn)
                .expiresAt(expira)
                .build();
        // HS256 explícito en la cabecera y typ=JWT como dice docs/70 §3.1: el decodificador rechaza
        // cualquier otro algoritmo.
        JwsHeader cabecera = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        String valor = codificador
                .encode(JwtEncoderParameters.from(cabecera, claims))
                .getTokenValue();
        return new TokenDeAcceso(valor, expira);
    }
}
