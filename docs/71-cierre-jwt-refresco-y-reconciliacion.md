# 71 — Cierre de JWT: logout inmediato, refresco con rotación y reconciliación

> **Documento para revisar ANTES de escribir código.** Cubre el siguiente bloque: **7b-2** (refresco),
> **7b-3** (documentos) y la **decisión que falta** (logout inmediato).
>
> Estado al escribirlo: **421 pruebas verdes**, JWT emitiéndose con 15 min (prod) / 12 h (qa), 10/10 reglas de
> arquitectura. La revisión de 7b-1 está corriendo.

---

# PARTE 1 · Qué significa «logout inmediato»

## 1.1 El escenario, con nombres y apellidos

```
10:00:00  Ana entra desde un teléfono prestado. Recibe su JWT (vence a las 10:15).
10:01:00  Ana toca «Cerrar sesión».
          → El servidor revoca su REFRESCO. La fila de `sesion` queda con revocada_en.
10:02:00  El dueño del teléfono abre la app: encuentra el token guardado y lo manda.
          → Hoy: el servidor responde 200. El token sigue sirviendo hasta las 10:15.
          → Con logout inmediato: responde 401. Ese token ya no vale nada.
```

**«Inmediato» = que el 401 llegue en el mismo segundo del cierre, no cuando venza.**

## 1.2 Por qué hoy no es inmediato

Un JWT se valida **con la firma**, sin preguntar a nadie. Esa es su ventaja (0 consultas) y también su precio:
**el servidor no se entera** de que alguien cerró sesión. Para que se entere hay que guardar una lista de
«tokens/sesiones que ya no valen» y consultarla en cada petición… o sea, volver a preguntar.

## 1.3 Las tres formas de resolverlo (con su costo real)

| | **A · Aceptar ≤15 min** | **B · Lista negra en memoria** | **C · Denylist en la base** |
|---|---|---|---|
| Qué hace | nada | guarda el `sid` revocado en memoria, con vencimiento = el del token | consulta `sesion.revocada_en` en cada petición |
| Latencia por petición | 0 | ~0 (mapa en memoria) | **+1 consulta a la base siempre** |
| Sirve con **1** instancia | ✅ | ✅ | ✅ |
| Sirve con **varias** instancias | ✅ | ❌ (cada una tiene su mapa) → habría que compartirlo (Redis) | ✅ |
| Se pierde al reiniciar | — | Sí, pero el token vence en ≤15 min: el hueco es acotado | No |
| Código | 0 | 1 puerto + 1 implementación + 1 prueba | cambiar el filtro/JWT a mirar la base |
| Riesgo real | alguien usa el token hasta 15 min | ninguno relevante a esta escala | **mata la ventaja de JWT** |

## 1.4 Mi recomendación

**B**, y con una condición escrita: **cuando haya más de una instancia, la lista negra pasa a Redis** (o se
acepta el desfase). Es el punto medio: 401 inmediato, cero consultas extra, y el coste (una clase de 40 líneas)
es menor que el de explicarle a alguien que su sesión «ya cerró pero sigue abierta».

**Lo que NO recomiendo:** C. Convertiría el JWT en un token opaco con pasos extra.

## 1.5 La decisión, en una línea

> **DECIDIDO por el dueño (06-12-2026): opción B — logout inmediato.**
> El `sid` revocado se guarda en una lista en memoria con vencimiento igual al del token (15 min prod / 12 h qa);
> cero consultas extra por petición. Con más de una instancia, la lista pasa a **Redis** (deuda anotada).
> Se añade a 7b-2: puerto `SesionesRevocadas` + implementación en memoria + prueba de «cerrar sesión mata el acceso».

---

# PARTE 2 · Entrega 7b-2: refresco con rotación

## 2.1 Para qué hace falta el refresco

Con un acceso de **15 minutos**, sin refresco habría que escribir la contraseña **cada 15 minutos**. El refresco
es lo que permite «seguir dentro» sin volver a entrar: la app pide un acceso nuevo usando el refresco.

| | Acceso (JWT) | Refresco (opaco) |
|---|---|---|
| Dura | 15 min (qa: 12 h) | 12 h · **30 días** con «recordarme» |
| Dónde vive | en la memoria de la app | guardado en el dispositivo (almacenamiento seguro) |
| Se puede revocar | solo con lista negra (Parte 1) | ✅ **al instante** (es una fila) |

## 2.2 El endpoint

```
POST /v1/sesiones/refrescar
{ "tokenDeRefresco": "…" }

→ 200
{
  "token": "<JWT nuevo>",
  "expiraEn": "…",              // vencimiento del acceso nuevo
  "tokenDeRefresco": "<NUEVO>", // el anterior queda revocado
  "expiraRefresco": "…"
}
```

**Errores:**

| Caso | HTTP | `codigo` |
|---|---|---|
| Refresco inexistente, vencido o revocado | **401** | `SESION_INVALIDA` |
| Refresco **ya rotado** (se usó una vez) | **401** | `SESION_INVALIDA` **y se revoca toda la cadena** |
| Cuerpo vacío o mal formado | **400** | `PETICION_INVALIDA` |
| Cuenta bloqueada o de baja | **403 / 401** | `CUENTA_BLOQUEADA` / `SESION_INVALIDA` |

## 2.3 Rotación: por qué el refresco cambia cada vez

Cada uso del refresco **quema el que se usó y entrega uno nuevo**. Así, si alguien copió el refresco:

```
Ana refresca   → R1 sigue válido, se emite R2 (R1 queda reemplazado)
Ladrón usa R1  → ya está reemplazado  → 401  →  ⚠️ se revoca TODA la familia (R2 incluido)
Ana refresca   → 401 (su R2 también murió)  → debe volver a entrar
```

**El efecto:** el ladrón no gana nada y **Ana se entera** (le piden la contraseña). A eso se le llama
*detección de reuso* y es lo que hace segura la rotación.

## 2.4 La migración `V3__refresco_rotativo.sql`

| Columna nueva en `sesion` | Tipo | Para qué |
|---|---|---|
| `familia` | `uuid NOT NULL` | Identifica la cadena de refrescos que nacieron del mismo login |
| `reemplazada_por` | `uuid NULL` | A qué refresco sustituyó este (si no es nulo, ya se usó) |

- `familia` se rellena en el alta; al rotar, el nuevo hereda la familia.
- `reemplazada_por IS NOT NULL` = «ya se usó» → si vuelve a llegar, es **reuso**.
- Índice `idx_sesion_familia` para revocar la cadena de golpe.

**Y un detalle que se olvida siempre:** al revocar por reuso se escribe **una sola transacción** (el refresco
nuevo no debe quedar vivo si falla la revocación de la familia).

## 2.5 Pruebas obligatorias

| Prueba | Qué comprueba |
|---|---|
| `elRefrescoEntregaUnAccesoNuevo` | 200, JWT válido, `exp-iat` = 15 min |
| `elRefrescoSeRotaEnCadaUso` | el nuevo refresco es distinto y el viejo queda `reemplazada_por` |
| `unRefrescoYaUsadoEs401` | reuso → 401 |
| `elReusoRevocaLaFamilia` | tras el reuso, el refresco nuevo **también** da 401 |
| `unRefrescoVencidoEs401` | con reloj adelantado |
| `unRefrescoRevocadoPorLogoutEs401` | tras `DELETE /v1/sesiones/actual` |
| `refrescarNoCambiaElDispositivoNiLaIp` | se conserva la fila original |
| `elRefrescoNoSeGuardaEnClaro` | en la base solo el SHA-256; 0 filas con el valor |
| `elAccesoNuevoNoLlevaPII` | claims sin correo/teléfono/nombre |

## 2.6 Lo que esta entrega **no** hace (a propósito)

- **No** renueva por inactividad (no hay «sesión deslizante»): el refresco vence a las 12 h o 30 días, se use o no.
- **No** limita el número de dispositivos por persona (se puede añadir después; hoy cada login = una familia).
- **No** avisa por correo cuando hay reuso (cuando exista Resend).

---

# PARTE 3 · Entrega 7b-3: reconciliar documentos

Los documentos quedaron desalineados por la ida y vuelta del token opaco. Esto se corrige **en la misma tanda**:

| Documento | Qué cambia |
|---|---|
| `docs/55` (sesiones) | «12 h / 30 días» pasa a: **acceso 15 min** (qa 12 h) + **refresco 12 h / 30 días**; se añade rotación |
| `docs/59` (API) | §3.5 con `tokenDeRefresco`/`expiraRefresco`; **nuevo §3.6 bis**: `POST /v1/sesiones/refrescar`; §4 (seguridad) menciona Spring Security y CORS en la cadena |
| `docs/61` | «Ni JWT ni Spring Security» → «**entonces** token opaco; **desde la 192**, JWT + Spring Security» |
| `docs/67` (árbol) | donde dice `FiltroDeToken` → `ConfiguracionDeSeguridad` + `IdentidadDelToken` |
| `docs/69` (roles) | los roles **viajan en el claim**; revocar tarda ≤15 min (o 0 con la opción B de la Parte 1) |
| `docs/70` | se marca como **implementado** (7b-1) y se actualiza el estado |
| `CHANGELOG.md` | **API 1.3.0**: `token` ahora es JWT, `tokenDeRefresco`, `expiraRefresco`, `POST /v1/sesiones/refrescar` |
| `docs/auditoria-arquitectura.md` | 421 pruebas |

---

# PARTE 4 · Después: 7a (roles), en una página

Para que veas el camino completo, sin entrar en detalle todavía:

| Qué | Cómo |
|---|---|
| Tabla `usuario_rol` | migración `V4`, con `negocio_id NULL` = plataforma y referencia sin FK |
| Roles y acciones | **enum en código** (el compilador los verifica) |
| Quién puede asignar | el `dueno` de ese negocio o `admin`; **nadie a sí mismo**; el `dueno` no da roles de plataforma |
| En el token | claim `rol: ["dueno:la-salida", …]` → por eso el acceso dura 15 min |
| `puedeVender` | **real** (cierra la decisión 139) |
| Revocar un rol | efecto en ≤15 min (o inmediato con la opción B) |

---

# PARTE 5 · Riesgos y deudas que este bloque deja

| Deuda | Motivo | Cuándo |
|---|---|---|
| Lista negra en memoria no sirve con varias instancias | cada proceso tiene su mapa | al pasar a 2+ instancias (Redis) |
| Rotación de la clave de firma | hoy una sola clave | al desplegar con reinicios sin cortar sesiones |
| `HS256` (secreto compartido) | el gateway necesitaría el secreto para validar | **Resuelto (decisión 241, API 1.6.0):** ya es `RS256`; antes de construir `catalogo` |
| Sin límite de dispositivos por persona | cada login crea una familia | cuando haya panel de seguridad de la cuenta |
| Sin aviso de reuso por correo | falta Resend | con la cuenta de correo |

---

## Lo que necesito de ti para arrancar

1. ~~La decisión de la Parte 1~~ → **B aprobada** (logout inmediato).
2. **Visto bueno a este documento** (o lo que quieras cambiar del alcance).

---

## Cierre de 7b-2 (lo que cambió al implementarlo)

La entrega salió con **3 vueltas de revisión**. Las dos primeras encontraron cosas reales; la
tercera solo confirmó. Se anota para que no se repita.

### H1 — `Authorization: bearer` en minúsculas no cerraba la sesión

El primer arreglo del cierre comparaba con `startsWith("Bearer ")`. Un cliente que mandaba
`bearer` recibía **204 sin revocar**: creía haber cerrado y el token seguía vivo. El esquema del
Bearer **no distingue mayúsculas** (RFC 6750 §2.1); ahora se compara con `regionMatches(true, …)`.

> Es una regresión clásica: el `DefaultBearerTokenResolver` de Spring ya lo hacía bien y al
> escribir el nuestro se perdió ese detalle.

### H2 — Nada impedía volver a un decodificador permisivo

El decodificador que se usa **solo** para cerrar sesión verifica la **firma** pero ignora el
vencimiento y la lista negra (para que cerrar dos veces dé 204). Si alguien lo cambia por uno que
no verifique la firma, se podrían revocar sesiones ajenas con un JWT inventado — y la suite seguía
verde. Ahora hay prueba: firma alterada en un carácter → **204 y 0 filas revocadas**.

### H3 — `revocarFamilia` podía revocar todas las sesiones

Sin una prueba con **dos familias**, un `WHERE` mal escrito que revocara la tabla entera pasaba los
12 tests de refresco. Ahora hay prueba: el reuso en una familia deja **viva y usable** la otra.

### H4 — Cerrar con el refresco ya vencido daba 401

`CerrarSesion` dejaba escapar `SesionVencida`. En producción es alcanzable: un acceso emitido a las
11:50 vive hasta las 12:05, pero su fila de refresco vence a las 12:00; cerrar a las 12:01 daba
**401** en vez de 204. Ahora captura `SesionVencida`, mete el `sid` en la lista negra y responde
**204**. Por eso `docs/55` §6 («una vencida avisa») queda superado por la decisión 194.

### La prueba que no probaba nada

La primera prueba HTTP de H4 hacía `UPDATE … WHERE token_hash = <hash del ACCESO>`. En `sesion`
solo se guarda el hash del **refresco**, así que el `UPDATE` afectaba **0 filas** y la prueba daba
verde aunque se quitara el arreglo. La versión buena toma el `tokenDeRefresco`, mueve también
`creado_en` (si no, la fila es imposible y sale `SesionInvalida`) y **exige que el `UPDATE` toque 1
fila**:

```java
assertEquals(1, jdbc.update("""
        UPDATE identidad.sesion
           SET creado_en = now() - interval '13 hours',
               expira_en = now() - interval '1 hour'
         WHERE token_hash = ?""", huella(refresco)));
```

> **Regla que se queda:** una prueba que prepara el escenario con un `UPDATE` tiene que comprobar
> que el `UPDATE` tocó la fila. Si no, prueba el caso vacío.

### Deuda que sigue abierta

La lista negra **solo** caduca al consultar y barre al escribir; en un proceso de vida larga el mapa
se mantiene acotado, pero **no** hay medición con heap. Con más de una instancia, Redis.
