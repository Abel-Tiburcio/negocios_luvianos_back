# 70 — JWT + Spring Security: decisión, diseño y plan (cierra la 192)

> **Decisión del dueño (06-12-2026):** se usa **JWT + Spring Security**. Los 11 documentos que ya lo decían
> (00, 01, 03, 04, 10, 12, 13, 24, 27, 37, 43) quedan **confirmados**; lo que se corrige es el **código**, que se
> había implementado con token opaco.
>
> **Vigencias pedidas:** **producción 15 minutos** · **QA / pruebas 12 horas**.
>
> **Estado (21-12-2026):** ✅ **implementado.** 7b-1 (JWT + Spring Security) y 7b-2 (refresco rotativo, commit
> `2f99e21`) están en `main`; la 7b-3 (reconciliar documentos) se cerró el 21-12-2026.

---

## 0. Formato del claim `rol` (decisión 199)

`<código>:<negocioId>` en los roles de negocio (`encargado:8f14e45f-…`) y `<código>` en los de
plataforma (`admin`). El claim viaja **siempre**, aunque vaya vacío (`[]`); nunca lleva correo, nombre ni teléfono.

## 1. Lo que cambia (y lo que no)

| Pieza | Antes (opaco) | Ahora (JWT) |
|---|---|---|
| Token de acceso | 32 bytes aleatorios, hash en `sesion.token_hash` | **JWT firmado (RS256)**, no se guarda en la base |
| Vigencia del acceso | 12 h (30 días con «recordarme») | **15 min** en producción · **12 h** en QA |
| Token de refresco | *(no existía)* | **Opaco**, 32 bytes, hash en `sesion.token_hash` |
| Vigencia del refresco | — | **12 h** · **30 días** con «recordarme» (lo de hoy) |
| Cerrar sesión | borraba el token (hash) | **revoca el refresco** y mete el `sid` en la lista negra → **el acceso muere en el acto** (decisión 194) |
| Roles | se leen de la base en cada petición | **viajan en el claim** (cuando exista 7a) |
| Filtro | `FiltroDeToken` propio | **`oauth2ResourceServer().jwt()`** de Spring Security |
| CORS | `ConfiguracionCors` (MVC) | **`CorsConfigurationSource` declarado en la cadena de seguridad** |

**Lo que NO cambia:** el dominio (`Sesion` sigue siendo el registro del **refresco**), la tabla `sesion`, el
`FiltroDeTraza`, el manejo de errores RFC 7807 y la forma de los endpoints.

---

## 2. Las dos vigencias, por perfil (lo que pediste)

`application.yml` (base = producción):

```yaml
rutaluvianos:
  jwt:
    # Firma RS256 (decisión 241). Clave privada PKCS#8 RSA de 2048 bits o más: por archivo (recomendado)
    # o por variable de entorno. NUNCA en el repositorio. Si falta o es inválida, el servicio NO arranca.
    clave-privada-ruta: ${IDENTIDAD_JWT_CLAVE_PRIVADA_RUTA:}
    clave-privada: ${IDENTIDAD_JWT_CLAVE_PRIVADA:}
    emisor: ${IDENTIDAD_JWT_EMISOR:rutaluvianos-identidad}
    acceso-ttl: ${IDENTIDAD_JWT_ACCESO_TTL:PT15M}     # 15 minutos
    refresco-ttl: ${IDENTIDAD_JWT_REFRESCO_TTL:PT12H}
    refresco-recordarme-ttl: ${IDENTIDAD_JWT_REFRESCO_RECORDARME_TTL:P30D}
```

`application-qa.yml` (perfil `qa`, para la app y las pruebas manuales):

```yaml
rutaluvianos:
  jwt:
    acceso-ttl: PT12H        # 12 horas: comodidad para probar sin relogear
```

**Regla dura:** el perfil `qa` **nunca** se activa en producción. El arranque lo comprueba: si
`SPRING_PROFILES_ACTIVE` contiene `qa` y `ENTORNO=produccion`, **el servicio no arranca** (igual que hace hoy con
CORS `*`).

---

## 3. Los tokens, en detalle

### 3.0 Acceso intermedio y marca `amr` (cambio S, API 1.7.0)

Con el segundo paso (`docs/59` §3.10) hay **dos** JWT RS256 con el mismo `kid`:
| Token | Claims propios | Para qué sirve |
|---|---|---|
| **Intermedio** | `prp=segundo-paso`, `jti`; **sin** `sid`, `rol`, `est` ni `amr`; 10 min | Solo para configurar o completar el segundo paso. El decodificador principal lo rechaza y se **gasta** (`jti` a la lista negra) al completar con éxito |
| **Acceso completo** | `amr=["pwd","mfa","app"\|"correo"\|"recuperacion"]`, `rec`, `dsp` además de los de `3.1` | Todo lo demás; `mfa` en `amr` es lo que exigen las rutas de admin |

La lista negra de `jti` y de `sid` sigue **en memoria** (deuda de `docs/71` §5: Redis con más de una instancia).

### 3.1 Acceso (JWT)

```
Header:  { "alg": "RS256", "typ": "JWT", "kid": "<huella RFC 7638 de la clave pública>" }
Claims:  {
  "iss": "rutaluvianos-identidad",
  "sub": "<usuarioId>",
  "sid": "<sesionId>",                  // permite revocar por sesión
  "est": "ACTIVO|PENDIENTE|SUSPENDIDO",
  "rol": ["dueno:8f14e45f-ceea-467f-8f14-4c1f0a1b2c3d", "admin"],
  "iat": 1767214050,
  "exp": 1767214950                     // iat + 15 min (o 12 h en qa)
}
```

**Qué NO lleva:** correo, teléfono, nombre, ni nada que identifique a la persona. Si alguien intercepta el token
(que viaja por HTTPS), no obtiene datos personales: obtiene un identificador opaco.

### 3.2 Refresco (opaco)

32 bytes `SecureRandom` en base64url; **en la base solo su `SHA-256`** (la tabla `sesion` que ya existe). El
refresco **no** es un JWT a propósito: tiene que poder revocarse en el acto, y eso es exactamente para lo que sirve
una fila.

### 3.3 Renovar

```
POST /v1/sesiones/refrescar   { "tokenDeRefresco": "…" }
→ 200 { "token": "<nuevo JWT>", "expiraEn": "…", "tokenDeRefresco": "<rotado>" }
```

- El refresco **se rota** en cada uso (el viejo queda revocado). Si llega un refresco ya rotado → **401** y se
  revoca la familia completa (señal de robo).
- Si el refresco venció o está revocado → **401** `SESION_INVALIDA`.

---

## 4. Spring Security: la cadena

```java
@Bean
SecurityFilterChain cadena(HttpSecurity http, CorsConfigurationSource cors) throws Exception {
    return http
        .cors(c -> c.configurationSource(cors))          // ← CORS DENTRO de la cadena
        .csrf(csrf -> csrf.disable())                    // API sin cookies: no aplica
        .sessionManagement(s -> s.sessionCreationPolicy(STATELESS))
        .authorizeHttpRequests(auth -> auth
            .requestMatchers(POST, "/v1/usuarios", "/v1/codigos",
                             "/v1/usuarios/correo/verificacion",
                             "/v1/usuarios/telefono/verificacion",
                             "/v1/sesiones", "/v1/sesiones/refrescar").permitAll()
            .requestMatchers(GET, "/actuador/salud").permitAll()
            .anyRequest().authenticated())               // /v1/usuarios/yo, DELETE sesión…
        .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(conversor())))
        .exceptionHandling(e -> e
            .authenticationEntryPoint(puntoDeEntrada401())   // mismo RFC 7807
            .accessDeniedHandler(manejador403()))
        .build();
}
```

**Puntos delicados (los que rompen si se hacen mal):**

| Punto | Por qué |
|---|---|
| CORS **dentro** de la cadena | **Corrección (revisión 7b-1):** en este stack el preflight funciona también desde MVC, así que la razón no es «si no, da 401» —**eso era falso**—. La razón real es **una sola fuente de verdad**: el `CorsConfigurationSource` se declara en la cadena para que el filtro de seguridad y el manejo de CORS no diverjan (y para que el día que se añada `@PreAuthorize` el preflight siga resolviéndose antes de la autorización). Y la prueba debe ser un **candado de verdad** (ver §8) |
| `csrf.disable()` | API sin cookies; dejarlo activo exige un token CSRF en cada `POST` |
| `STATELESS` | sin sesión de servlet: el estado va en el JWT |
| El `401` y el `403` **los escribe el mismo manejador** | si no, Spring devuelve su HTML/cuerpo y rompe el contrato RFC 7807 |
| `FiltroDeTraza` **antes** de la cadena | la traza tiene que existir también en los 401 |

---

## 5. Contrato de la API (compatible, MINOR → `1.3.0`)

```json
// POST /v1/sesiones  → 200
{
  "token": "<JWT>",                       // el mismo campo de hoy, ahora es un JWT
  "expiraEn": "2026-12-06T21:15:00Z",     // vencimiento del ACCESO (15 min)
  "tokenDeRefresco": "<opaco>",           // NUEVO
  "expiraRefresco": "2026-12-07T09:00:00Z",// NUEVO
  "estado": "ACTIVO", "puedeComprar": true, "puedeVender": false, "motivoSuspension": null
}
```

- Se **mantiene** `token` (hoy es una cadena; mañana es un JWT con la misma forma de uso: `Authorization: Bearer …`).
  Un cliente que lo trate como opaco **sigue funcionando** → por eso es MINOR y no `/v2`.
- Se añaden `tokenDeRefresco` y `expiraRefresco`.

---

## 6. Reconciliación de documentos (lo que había quedado desalineado)

| Documento | Antes | Ahora |
|---|---|---|
| 00, 01, 03, 04, 10, 12, 13, 24, 27, 37, 43 | «JWT + Spring Security» | ✅ **correctos tal cual** |
| `docs/55` (sesiones) | token opaco 12 h / 30 d | **acceso 15 min (QA 12 h) + refresco 12 h / 30 d** |
| `docs/61` (comparación con tortillerías) | «Ni JWT ni Spring Security» | **corregido**: «token opaco **entonces**; después se adoptó JWT (decisión 192)» |
| `docs/69` (roles) | «los roles se leen de la base» | **los roles viajan en el claim**; y revocar es **inmediato** gracias a la lista negra (decisión 197), no ≤15 min |
| `docs/14` decisión 192 | ABIERTA | ✅ **CERRADA: JWT + Spring Security** |

---

## 7. Plan por entregas

| Entrega | Qué | Verde si |
|---|---|---|
| **7b-1** | Dependencias (`spring-boot-starter-oauth2-resource-server`, `spring-security`), `application.yml` con TTL por perfil, `JwtEncoder`/`JwtDecoder` HS256, `POST /v1/sesiones` emite JWT + refresco, `SecurityFilterChain` con CORS/401/403 RFC 7807, `FiltroDeToken` retirado | 406 + nuevas, sonda en vivo |
| **7b-2** | `POST /v1/sesiones/refrescar` con rotación y detección de reuso | pruebas de rotación |
| **7b-3** | Reconciliar `docs/55` y `61`; CHANGELOG 1.3.0; `docs/59` | ✅ hecho el 21-12-2026 (también `67`, `69` y `72`) |
| **7a** | Roles (ya con el claim `rol`) | ✅ hecho: `puedeVender` real (decisión 200) |

---

## 8. Pruebas obligatorias de 7b-1

| Prueba | Qué comprueba |
|---|---|
| `elTokenEsUnJwt` | Tres partes separadas por puntos, `alg=RS256` y `kid` en la cabecera |
| `elJwtNoLlevaDatosPersonales` | Sin correo, teléfono ni nombre en el cuerpo del token |
| `elJwtVenceEnQuinceMinutos` | `exp - iat = 900 s` con el perfil por defecto |
| `conPerfilQaVenceEnDoceHoras` | `exp - iat = 43 200 s` con `qa` |
| `elRefrescoNoEsUnJwtYSeGuardaHasheado` | 43 caracteres; en la base solo el SHA-256 |
| `unJwtVencidoEs401ConElCuerpoDeSiempre` | RFC 7807, `SESION_INVALIDA` |
| `unJwtConFirmaCambiadaEs401` | Se altera un carácter de la firma |
| `elPreflightSigueDando200ConOrigenPermitido` | Que el preflight responde 200 **con** cabeceras **y que un origen NO permitido da 403** (un 200 solo no prueba nada: se cumple con y sin `cors()` en la cadena — revisión 7b-1) |
| `unaRutaProtegidaSinTokenEs401` | `/v1/usuarios/yo` sin cabecera |
| `elQaNoArrancaEnProduccion` | `qa` + `ENTORNO=produccion` → falla el arranque |
| `elLogoutRevocaElRefresco` | tras `DELETE`, `refrescar` da 401 |

---

## 9. Deudas que abre esta decisión

| Deuda | Cuándo |
|---|---|
| ~~Revocar un acceso antes de que venza~~ | **RESUELTO**: el dueño aprobó el logout inmediato (**decisión 194**): lista negra por `sid` en memoria, con vencimiento igual al del token. Con **más de una instancia** pasa a Redis |
| Rotación de la clave de firma (dos claves activas) | cuando haya despliegue con reinicios sin cortar sesiones |
| ~~`HS256` vs `RS256`~~ | **RESUELTO (decisión 241, API 1.6.0):** RS256; solo `identidad` guarda la privada y la pública sale en `/.well-known/jwks.json`. Al pasar se cerraron todas las sesiones (decisión 255, migración V6) |
| Los roles del claim tardan ≤15 min en cambiar | se mitiga con acceso de 15 min; se documenta en `docs/69` |
