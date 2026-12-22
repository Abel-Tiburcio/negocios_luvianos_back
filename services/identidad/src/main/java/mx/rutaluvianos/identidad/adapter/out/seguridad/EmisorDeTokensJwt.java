package mx.rutaluvianos.identidad.adapter.out.seguridad;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

import com.nimbusds.jose.jwk.JWKSet;

import mx.rutaluvianos.identidad.application.dto.TokenDeAcceso;
import mx.rutaluvianos.identidad.application.port.salida.EmisorDeTokens;
import mx.rutaluvianos.identidad.application.soporte.MarcaDeSegundoPaso;
import mx.rutaluvianos.identidad.domain.estado.EstadoUsuario;
import mx.rutaluvianos.identidad.domain.estado.ViaDelSegundoPaso;
import mx.rutaluvianos.identidad.domain.modelo.AsignacionDeRol;
import mx.rutaluvianos.identidad.domain.valor.SesionId;
import mx.rutaluvianos.identidad.domain.valor.UsuarioId;

/**
 * Emite el JWT de acceso firmado con RS256 (docs/70 §3.1, decisiones 192 y 241).
 *
 * <p>Los claims son <strong>exactamente</strong> los del documento y ninguno más:</p>
 *
 * <pre>
 * iss  emisor configurado (rutaluvianos-identidad)
 * sub  id del usuario
 * sid  id de la sesión (permite revocar por sesión)
 * est  ACTIVO | PENDIENTE | SUSPENDIDO
 * rol  roles vigentes con su ámbito: dueno:&lt;negocioId&gt;, encargado:&lt;negocioId&gt;, repartidor…
 * iat  instante de emisión
 * exp  iat + rutaluvianos.jwt.acceso-ttl (15 min; 12 h en el perfil qa)
 * amr  SOLO si la sesión pasó el segundo paso (docs/83 S21): ["pwd", "mfa", "app"|"correo"|"recuperacion"]
 * </pre>
 *
 * <p><strong>El acceso intermedio</strong> ({@link #emitirIntermedio}) es otro token, de un solo propósito:
 * lleva {@code prp=segundo-paso} y NO lleva {@code sid}, {@code rol} ni {@code est}. Ninguna ruta lo acepta
 * salvo las del segundo paso (docs/83 S3).</p>
 *
 * <p><strong>El claim {@code rol} (entrega 7a, docs/69 §8):</strong> cada asignación vigente viaja como
 * {@code <rol>:<negocioId>}; los roles que no son de negocio —repartidor, transportista, cliente, admin—
 * viajan como {@code <rol>} a secas. El documento de ejemplo escribe {@code dueno:la-salida}; aquí se
 * usa el <strong>UUID</strong> del negocio porque es el único identificador que existe en esta entrega
 * (docs/69 §1: el negocio todavía no es un servicio). Cuando lo sea, el formato del claim no cambia:
 * cambia lo que signifique el segundo tramo.</p>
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

    /** Claim con los roles vigentes, con su ámbito (docs/69 §8: {@code elTokenLlevaLosRoles}). */
    static final String CLAIM_ROLES = "rol";

    /** Claim con el propósito del acceso intermedio: lo que distingue ese token de un acceso completo. */
    public static final String CLAIM_PROPOSITO = "prp";
    public static final String PROPOSITO_SEGUNDO_PASO = "segundo-paso";
    /** Propósito del acceso intermedio que sale de la contraseña temporal (decisión 270, docs/85 T1 a T4). */
    public static final String PROPOSITO_CAMBIO_DE_CONTRASENA = "cambio-contrasena";
    public static final String CLAIM_RECORDARME = "rec";
    public static final String CLAIM_DISPOSITIVO = "dsp";

    private final JwtEncoder codificador;
    private final String kid;
    private final String emisor;
    private final Duration vigencia;
    private final Duration vigenciaIntermedio;

    public EmisorDeTokensJwt(JwtEncoder codificador, JWKSet clavesPublicas,
            @Value("${rutaluvianos.jwt.emisor}") String emisor,
            @Value("${rutaluvianos.jwt.acceso-ttl}") Duration vigencia,
            @Value("${rutaluvianos.segundo-paso.acceso-intermedio-ttl}") Duration vigenciaIntermedio) {
        this.codificador = Objects.requireNonNull(codificador, "El codificador de JWT es obligatorio");
        Objects.requireNonNull(clavesPublicas, "El conjunto de claves de firma es obligatorio");
        if (clavesPublicas.getKeys().size() != 1 || clavesPublicas.getKeys().getFirst().getKeyID() == null) {
            throw new IllegalStateException("La firma del JWT necesita exactamente una clave con kid");
        }
        this.kid = clavesPublicas.getKeys().getFirst().getKeyID();
        this.emisor = Objects.requireNonNull(emisor, "El emisor del JWT es obligatorio");
        Objects.requireNonNull(vigencia, "La vigencia del acceso es obligatoria");
        if (vigencia.isZero() || vigencia.isNegative()) {
            throw new IllegalStateException(
                    "rutaluvianos.jwt.acceso-ttl tiene que ser mayor que cero: %s".formatted(vigencia));
        }
        this.vigencia = vigencia;
        Objects.requireNonNull(vigenciaIntermedio, "La vigencia del acceso intermedio es obligatoria");
        if (vigenciaIntermedio.isZero() || vigenciaIntermedio.isNegative()) {
            throw new IllegalStateException(
                    "rutaluvianos.segundo-paso.acceso-intermedio-ttl tiene que ser mayor que cero: %s"
                            .formatted(vigenciaIntermedio));
        }
        this.vigenciaIntermedio = vigenciaIntermedio;
    }

    @Override
    public TokenDeAcceso emitir(SesionId sesionId, UsuarioId usuarioId, EstadoUsuario estado,
            List<AsignacionDeRol> rolesVigentes, Instant emitidoEn) {
        Objects.requireNonNull(sesionId, "La sesión del token es obligatoria");
        Objects.requireNonNull(usuarioId, "El usuario del token es obligatorio");
        Objects.requireNonNull(estado, "El estado del token es obligatorio");
        Objects.requireNonNull(emitidoEn, "El instante de emisión es obligatorio");
        return firmar(clavesDeAcceso(sesionId, usuarioId, estado, rolesVigentes, emitidoEn).build(),
                emitidoEn.plus(vigencia));
    }

    @Override
    public TokenDeAcceso emitirConSegundoPaso(SesionId sesionId, UsuarioId usuarioId,
            EstadoUsuario estado, List<AsignacionDeRol> rolesVigentes, Instant emitidoEn,
            ViaDelSegundoPaso via) {
        Objects.requireNonNull(sesionId, "La sesión del token es obligatoria");
        Objects.requireNonNull(usuarioId, "El usuario del token es obligatorio");
        Objects.requireNonNull(estado, "El estado del token es obligatorio");
        Objects.requireNonNull(emitidoEn, "El instante de emisión es obligatorio");
        Objects.requireNonNull(via, "Con qué se pasó el segundo paso es obligatorio");
        // La marca solo se pone aquí: no hay otro camino que la escriba (docs/83 S21).
        JwtClaimsSet.Builder claims = clavesDeAcceso(sesionId, usuarioId, estado, rolesVigentes, emitidoEn)
                .claim(MarcaDeSegundoPaso.CLAIM, MarcaDeSegundoPaso.valores(via));
        return firmar(claims.build(), emitidoEn.plus(vigencia));
    }

    @Override
    public TokenDeAcceso emitirIntermedio(UsuarioId usuarioId, boolean recordarme, String dispositivo,
            Instant emitidoEn) {
        Objects.requireNonNull(usuarioId, "El usuario del token es obligatorio");
        Objects.requireNonNull(emitidoEn, "El instante de emisión es obligatorio");
        Instant expira = emitidoEn.plus(vigenciaIntermedio);
        // Sin sid, sin est y sin rol: no es una sesión y no concede nada fuera del segundo paso.
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(emisor)
                .subject(usuarioId.valor().toString())
                .id(UUID.randomUUID().toString())
                .claim(CLAIM_PROPOSITO, PROPOSITO_SEGUNDO_PASO)
                .claim(CLAIM_RECORDARME, recordarme)
                .issuedAt(emitidoEn)
                .expiresAt(expira);
        if (dispositivo != null && !dispositivo.isBlank()) {
            claims.claim(CLAIM_DISPOSITIVO, dispositivo.trim());
        }
        return firmar(claims.build(), expira);
    }

    /**
     * El acceso intermedio del cambio de contraseña: mismo molde que el del segundo paso (sin {@code sid},
     * {@code est} ni {@code rol}; con {@code jti} para gastarlo) pero con otro {@code prp}, así que cada
     * uno solo lo acepta su propia cadena de seguridad.
     */
    @Override
    public TokenDeAcceso emitirIntermedioDeCambioDeContrasena(UsuarioId usuarioId, Instant emitidoEn) {
        Objects.requireNonNull(usuarioId, "El usuario del token es obligatorio");
        Objects.requireNonNull(emitidoEn, "El instante de emisión es obligatorio");
        Instant expira = emitidoEn.plus(vigenciaIntermedio);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(emisor)
                .subject(usuarioId.valor().toString())
                .id(UUID.randomUUID().toString())
                .claim(CLAIM_PROPOSITO, PROPOSITO_CAMBIO_DE_CONTRASENA)
                .issuedAt(emitidoEn)
                .expiresAt(expira)
                .build();
        return firmar(claims, expira);
    }

    private JwtClaimsSet.Builder clavesDeAcceso(SesionId sesionId, UsuarioId usuarioId,
            EstadoUsuario estado, List<AsignacionDeRol> rolesVigentes, Instant emitidoEn) {
        return JwtClaimsSet.builder()
                .issuer(emisor)
                .subject(usuarioId.valor().toString())
                .claim(CLAIM_SESION, sesionId.valor().toString())
                .claim(CLAIM_ESTADO, estado.name())
                .claim(CLAIM_ROLES, reclamosDeRoles(rolesVigentes, emitidoEn))
                .issuedAt(emitidoEn)
                .expiresAt(emitidoEn.plus(vigencia));
    }

    private TokenDeAcceso firmar(JwtClaimsSet claims, Instant expira) {
        // RS256 explícito, typ=JWT (docs/70 §3.1) y el kid de la clave que firma (docs/83 J1): el
        // decodificador rechaza cualquier otro algoritmo y cualquier kid que no conozca.
        JwsHeader cabecera = JwsHeader.with(SignatureAlgorithm.RS256).type("JWT").keyId(kid).build();
        String valor = codificador
                .encode(JwtEncoderParameters.from(cabecera, claims))
                .getTokenValue();
        return new TokenDeAcceso(valor, expira);
    }

    /**
     * El claim {@code rol}: una entrada por asignación que en este instante concede permisos.
     *
     * <p>Se vuelve a comprobar la vigencia porque el puerto recibe asignaciones y no un filtro ya
     * hecho: un rol vencido no puede viajar en un token como si valiera hasta su {@code exp}. Ordenado
     * y sin repetidos para que dos emisiones de la misma persona den el mismo claim y una prueba pueda
     * compararlo sin depender del orden de la base.</p>
     */
    private static List<String> reclamosDeRoles(List<AsignacionDeRol> roles, Instant ahora) {
        if (roles == null || roles.isEmpty()) {
            return List.of();
        }
        return roles.stream()
                .filter(asignacion -> asignacion.estaVigente(ahora))
                .map(EmisorDeTokensJwt::reclamoDe)
                .distinct()
                .sorted()
                .toList();
    }

    /** {@code dueno:<negocioId>} si el rol es de negocio; {@code repartidor} si no tiene ámbito. */
    private static String reclamoDe(AsignacionDeRol asignacion) {
        String codigo = asignacion.rol().codigo();
        return asignacion.negocioId()
                .map(negocio -> "%s:%s".formatted(codigo, negocio))
                .orElse(codigo);
    }
}
