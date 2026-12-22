# 83 — Qué se espera de cada prueba: los 4 cambios pendientes de `identidad`

**Estado:** ✅ Q1 a Q7 contestadas (decisiones 253–259); pendiente de la aprobación final de la lista (22-12-2026) · **Base:** `dev` en `f1ee33e` · **Regla que aplica:** `AGENTS.md` 11.1 («antes de hacer pruebas, escribir **qué esperamos** de cada función»)

> **Para qué sirve.** Antes de programar, dejamos por escrito **qué debe pasar** en cada caso. Después se escriben las
> pruebas **desde esta lista** y no desde el código, para que una prueba no «apruebe» un error solo porque el código lo
> hace. Tú revisas esta lista; si algo no es lo que quieres, **se cambia aquí**, no después.
>
> **Es solo un documento.** No se programa ni se prueba nada hasta que lo apruebes. Las decisiones que cada cambio ya
> tiene están citadas; lo que **yo** propongo para cerrar huecos va marcado y termina en preguntas (§7).

---

## 0. Cómo leer las tablas

Cada fila es un caso: **Dado** (cómo está el sistema) → **Cuando** (qué pasa) → **Entonces** (qué se espera).

| Marca | Significa |
|---|---|
| ✅ | Lo dice un documento o una decisión (se cita) |
| 🟡 | Propuesta mía para cerrar un hueco; la confirmas en §7 |
| `[Caso de abuso]` | Un intento de saltarse la regla; la prueba **debe fallar al atacante** |

Las filas se numeran por cambio (`J` = JWT, `S` = segundo paso, `I` = invitación, `A` = primer admin, `U` = auditoría).

---

## 1. Lo que hay que resolver antes: la auditoría no existe

`AGENTS.md` pide que toda operación sensible se audite, y los 4 cambios lo son (crear un admin, dar un rol, activar un
segundo paso, cambiar de clave de firma). Pero **`identidad` hoy no tiene tabla de auditoría**: las 4 migraciones
(`V1` a `V4`) no la crean, y los documentos describen **dos diseños distintos**:

| Documento | Tabla | Qué guarda |
|---|---|---|
| `docs/39` §4.10 | `auditoria_acceso` | Quién entró, a qué, con qué permiso y si se negó. Retención 2 años, sin `UPDATE` ni `DELETE` |
| `docs/06` §4 | `auditoria` | Quién hizo qué, con el antes y el después del dato |

**Por eso agrego un quinto cambio, `U`,** que va **primero**: sin él, las pruebas de `S`, `I` y `A` que exigen «queda en
auditoría» no tienen dónde comprobarlo. Ver pregunta **Q1**.

| # | Dado | Cuando | Entonces |
|---|---|---|---|
| U1 | Cualquier operación sensible de las tres de abajo | Termina bien | Hay **una fila** en auditoría con quién, qué, sobre qué, cuándo y desde dónde ✅ |
| U2 | La misma operación | Es **rechazada** (sin permiso, código malo) | También queda fila, con `resultado = negado` ✅ (`docs/39` §4.10) |
| U3 | La tabla de auditoría | Alguien intenta `UPDATE` o `DELETE` | **Falla**, incluso para el usuario de la aplicación ✅ (`docs/39` §4.10) |
| U4 | Una fila de auditoría | Se escribe | **No contiene** contraseñas, tokens ni códigos, ni en claro ni a medias ✅ (`AGENTS.md`: nada sensible en logs) |
| U5 | Un fallo al escribir la auditoría | Se intenta la operación sensible | **La operación no se hace** (no se actúa sin dejar rastro) 🟡 Q2 |

---

## 2. Cambio J — JWT con RS256 (decisión 241)

**Qué cambia:** el acceso deja de firmarse con una clave secreta compartida (HS256) y pasa a firmarse con una **clave
privada** que solo tiene `identidad`; los demás servicios validan con la **clave pública**. Base: `docs/70` y `docs/71`.

| # | Dado | Cuando | Entonces |
|---|---|---|---|
| J1 | Un usuario con sesión | Inicia sesión | El token de acceso trae la cabecera **`alg = RS256`**, `typ = JWT` y un **`kid`** (identificador de la clave) ✅ |
| J2 | Un token RS256 válido | Llega a `GET /v1/usuarios/yo` | **200** y los mismos datos de siempre ✅ |
| J3 | Un token RS256 | Se lee su contenido | Sigue **sin** datos personales (sin nombre ni correo) y con `sid`, `exp` a **15 min** (12 h en `qa`) ✅ (`docs/70`) |
| J4 | `[Caso de abuso]` Un token firmado con **HS256** (el esquema viejo) | Llega a cualquier ruta protegida | **401 `SESION_INVALIDA`**, con el cuerpo de siempre ✅ |
| J5 | `[Caso de abuso]` Un token con **`alg = none`** | Llega a una ruta protegida | **401**; nunca se acepta un token sin firma ✅ |
| J6 | `[Caso de abuso]` Un token **RS256 firmado con otra clave** | Llega a una ruta protegida | **401** ✅ |
| J7 | `[Caso de abuso]` Un token que dice `alg = HS256` pero se firmó usando **la clave pública como secreto** (el ataque clásico de confusión) | Llega a una ruta protegida | **401**; el decodificador solo acepta RS256 ✅ |
| J8 | Un token válido al que se le cambia **una letra** del contenido | Llega a una ruta protegida | **401** ✅ |
| J9 | Un token vencido | Llega a una ruta protegida | **401** con el cuerpo de siempre ✅ (`JwtApiTest` ya lo prueba hoy) |
| J10 | El servicio arranca **sin clave privada** configurada | Arranca | **Falla al iniciar** con un mensaje claro; **no** genera una clave al vuelo 🟡 |
| J11 | La clave privada está en la configuración | Se escriben los registros (logs) al arrancar y al firmar | **Nunca aparece** la clave, ni el token entero ✅ (`AGENTS.md`) |
| J12 | `GET` a la dirección pública de claves (**JWKS**) 🟡 | Cualquier servicio la pide | Devuelve **solo la pública** y su `kid`; sin autenticación; nunca la privada |
| J13 | Hay una sesión abierta con un token **HS256** emitido antes del cambio | Se pone en marcha el cambio | Ese token **deja de valer** y la persona vuelve a iniciar sesión 🟡 Q3 |
| J14 | El refresco rotativo (`POST /v1/sesiones/refrescar`) | Se usa con un refresco válido | Devuelve un **nuevo acceso en RS256**; el refresco **no cambia** de naturaleza (sigue siendo un valor opaco y se guarda hasheado) ✅ (`docs/55`) |
| J15 | Los 520 `@Test` que ya existen en `identidad` | Se corre todo el conjunto | Siguen en verde, salvo los que prueban **explícitamente HS256** (deben actualizarse a RS256, no borrarse) ✅ |

---

## 3. Cambio S — Segundo paso del admin (decisión 231)

**Qué cambia:** el admin y el personal de plataforma (operador, soporte, cobranza) necesitan, **además de la contraseña**,
un segundo código. Pueden elegir **app autenticadora** (TOTP, lo normal) o **código por correo** (respaldo). Base:
decisiones 64, 135 y 231, `docs/52` §1, §2 y §6.

### 3.1 Quién lo necesita

| # | Dado | Cuando | Entonces |
|---|---|---|---|
| S1 | Un usuario con rol `admin`, `operador`, `soporte` o `cobranza` | Inicia sesión con la contraseña correcta | **No recibe el acceso todavía:** el sistema pide el segundo paso ✅ (decisión 64) |
| S2 | Un usuario con solo rol de cliente, `dueno`, `encargado`, `empleado` o `repartidor` | Inicia sesión | Entra **sin** segundo paso (no cambia nada para ellos) ✅ |
| S3 | `[Caso de abuso]` Un admin con la contraseña correcta | Intenta usar un recurso **sin** completar el segundo paso | **401/403**; el acceso intermedio no sirve para nada más que completar el paso ✅ |
| S4 | Un admin sin segundo paso configurado todavía | Inicia sesión por primera vez | **Solo puede configurarlo** (no ver nada más) ✅ (`docs/52` §2 paso 7) |

### 3.2 Con app autenticadora (TOTP)

| # | Dado | Cuando | Entonces |
|---|---|---|---|
| S5 | Un admin configurando el segundo paso | Pide activar la app | Recibe un **secreto** (para el QR) y **8 códigos de recuperación**, **una sola vez** ✅ (`docs/52` §2) |
| S6 | El secreto TOTP | Se guarda | **Cifrado**; en la base **no** está en claro 🟡 |
| S7 | El mismo admin | Escribe el **código actual** de su app | El segundo paso queda activo y recibe su acceso ✅ |
| S8 | Un código de la app **de hace 30 s** | Se escribe | Se acepta solo dentro de una **ventana corta** (el actual y uno anterior/siguiente), no más 🟡 |
| S9 | `[Caso de abuso]` Un código que **ya se usó** | Se vuelve a escribir | **Rechazado** (no se reutiliza dentro de su ventana) ✅ |
| S10 | `[Caso de abuso]` Un código de **6 dígitos incorrecto** | Se escribe | **Rechazado** con el mensaje genérico de siempre; **cuenta como intento** ✅ |
| S11 | `[Caso de abuso]` Varios intentos seguidos **incorrectos** | Se alcanza el límite | La cuenta queda **bloqueada un rato** y se avisa por correo 🟡 Q4 |

### 3.3 Códigos de recuperación

| # | Dado | Cuando | Entonces |
|---|---|---|---|
| S12 | Un admin que **perdió su celular** | Escribe uno de sus 8 códigos de recuperación | Entra, y **ese código queda gastado** ✅ (`docs/52` §6) |
| S13 | `[Caso de abuso]` Un código de recuperación **ya gastado** | Se vuelve a usar | **Rechazado** ✅ |
| S14 | Los 8 códigos | Se guardan | Solo su **hash**; nunca en claro ✅ |
| S15 | Se gastaron los 8 | El admin intenta entrar con el celular perdido | **No puede entrar por la web**; solo el comando del servidor lo recupera ✅ (`docs/52` §6) |

### 3.4 Con código por correo (respaldo)

| # | Dado | Cuando | Entonces |
|---|---|---|---|
| S16 | Un admin que **eligió el correo** como segundo paso (decisión 231) | Inicia sesión | Recibe un **código de 6 dígitos por correo**; entra al escribirlo ✅ |
| S17 | Ese código | Se usa o pasan **10 minutos** | **Deja de valer** (un solo uso) ✅ decisión 256 (antes decía 15) |
| S18 | `[Caso de abuso]` Un código pedido **para otro usuario** | Se escribe en la sesión de este | **Rechazado** (el código está atado a quien lo pidió) ✅ |
| S19 | Pedir un código de nuevo | Se pide antes de **60 s** | **Rechazado por límite** ✅ (`docs/75` §4.0: 60 s entre reenvíos) |
| S20 | La respuesta cuando el usuario **existe y cuando no** | Se pide el segundo paso | **Idéntica** en los dos casos (no se revela si la cuenta existe) ✅ (`docs/75`) |

### 3.5 Sesión y cierre

| # | Dado | Cuando | Entonces |
|---|---|---|---|
| S21 | Un admin que completó el segundo paso | Se le emite el acceso | El token **lleva la marca de que pasó el segundo paso** (`amr`) 🟡 |
| S22 | Un acceso **sin** esa marca | Entra a una ruta de admin (`M1` a `M13`, `docs/79`) | **403** ✅ |
| S23 | Un admin al que se le **quita el rol** (`DELETE /v1/roles/{id}`) | Pasa | Sus sesiones **se cierran en el acto**, como hoy ✅ (decisión 204) |
| S24 | Cualquier paso del segundo paso | Ocurre (activar, usar un código de recuperación, fallar, bloquear) | Queda en **auditoría** ✅ (`U1`, `U2`) |

---

## 4. Cambio I — Invitación de empleados y de personal de plataforma (decisiones 218 y 250)

**Qué cambia:** hoy solo se puede dar un rol a **una cuenta que ya existe**. Se agrega la **invitación**: el dueño (o el
admin) pone un correo, a la persona le llega un enlace y **ella define su propia contraseña**. Base: `docs/41` §2.3,
`docs/43` (acciones 10 y 13), `docs/52` §5, `docs/77` N12.

### 4.1 Crear la invitación

| # | Dado | Cuando | Entonces |
|---|---|---|---|
| I1 | Un `dueno` del negocio X | Invita a `ana@…` como `empleado` de X | **201** y se envía el correo con el enlace ✅ |
| I2 | `[Caso de abuso]` Un `empleado` o `encargado` de X | Intenta invitar | **403 `SIN_PERMISO_PARA_ASIGNAR`** ✅ (misma regla de `RolControlador`) |
| I3 | `[Caso de abuso]` El `dueno` de X | Intenta invitar a alguien **al negocio Y** (de otro dueño) | **403**; no se puede invitar a un negocio ajeno ✅ (`AGENTS.md` regla 4) |
| I4 | `[Caso de abuso]` El `dueno` | Intenta invitar con el rol **`admin`** o un rol de plataforma | **Rechazado**: **400 `AMBITO_INVALIDO`** por la ruta del negocio (se revisa el ámbito antes que los permisos, igual que `POST /v1/roles`) y **403** por la ruta de plataforma; el techo del dueño es el de su negocio ✅ (`docs/43` acción 10) |
| I5 | `[Caso de abuso]` El `dueno` | Invita a alguien con **más permisos** de los que él tiene | **403** ✅ (`docs/43` acción 10) |
| I6 | Un `admin` | Invita a `operador`, `soporte` o `cobranza` | **201** ✅ (`docs/43` acción 13) |
| I7 | Un `admin` | Invita a otro **`admin`** | **403**: en el MVP hay un solo admin ✅ (decisión 234) |
| I8 | El correo ya tiene una **invitación pendiente** al mismo rol y negocio | Se invita de nuevo | La anterior **queda anulada** y se manda una nueva (no se duplican) 🟡 |
| I9 | Se invita | La respuesta | **Igual** exista o no una cuenta con ese correo (no se revela quién tiene cuenta) ✅ |

### 4.2 El enlace

| # | Dado | Cuando | Entonces |
|---|---|---|---|
| I10 | El enlace | Se genera | Lleva un **valor aleatorio largo**; en la base **solo se guarda su hash** ✅ |
| I11 | El enlace | Se usa **una vez** | Queda **gastado**; no se puede reutilizar ✅ |
| I12 | `[Caso de abuso]` El enlace | Pasa su **vigencia** | **Rechazado** con el mensaje genérico 🟡 Q5 |
| I13 | `[Caso de abuso]` Un enlace **inventado** o con una letra cambiada | Se usa | **Rechazado** con el **mismo** mensaje que el vencido (no se distingue) ✅ |
| I14 | `[Caso de abuso]` El `dueno` | **Anula** la invitación antes de que se acepte | El enlace **deja de valer** ✅ |
| I15 | El enlace | Aparece en logs, auditoría o respuestas | **Nunca** el valor completo ✅ (`AGENTS.md`) |

### 4.3 Aceptar

| # | Dado | Cuando | Entonces |
|---|---|---|---|
| I16 | Un enlace válido de una persona **sin cuenta** | Pone nombre, apellidos y su contraseña (mínimo 10) | Se **crea la cuenta** y recibe el rol en ese negocio; la cuenta nace **con el correo ya verificado** (el enlace llegó a ese correo) 🟡 |
| I17 | La contraseña | Se escribe | Se valida como en el registro (mínimo 10, reglas de `docs/59`); **el dueño nunca la ve** ✅ |
| I18 | Un enlace válido de una persona **que ya tiene cuenta** | Abre el enlace | Tiene que **iniciar sesión** y aceptar; el rol **no se da solo** 🟡 Q6 |
| I19 | `[Caso de abuso]` Un enlace de **`ana@…`** | Lo abre alguien que inició sesión como **otra persona** | **Rechazado**: el enlace es para ese correo y no para quien lo tiene ✅ |
| I20 | Una invitación a **personal de plataforma** | Se acepta | La persona **debe activar el segundo paso** antes de usar nada ✅ (`docs/52` §5, cambio S) |
| I21 | Una cuenta recién creada por invitación | Se completa | El rol queda en `usuario_rol` con **su `negocio_id`** y el efecto es el de `POST /v1/roles` ✅ |
| I22 | Aceptar | Ocurre | Queda en **auditoría** quién invitó, a quién, con qué rol y cuándo se aceptó ✅ (`U1`) |

### 4.4 Después de aceptar

| # | Dado | Cuando | Entonces |
|---|---|---|---|
| I23 | Un `empleado` de X (decisión 222) | Compra en X | **Se permite**, pero su calificación a X **no cuenta** (esto se prueba en `pedidos`, no aquí; aquí solo se comprueba que el rol `empleado` de X **se puede consultar** para esa regla) ✅ |
| I24 | Un empleado al que el dueño le **quita el rol** | Pasa | Sus sesiones se cierran en el acto ✅ (decisión 204) |
| I25 | La misma persona | Es `empleado` de X y además se registra como **cliente** | Usa **la misma cuenta**, sin registrarse otra vez ✅ (decisión 218) |

---

## 5. Cambio A — Script del primer admin (decisión 135)

**Qué cambia:** hoy **no hay forma de crear al primer admin**, porque no existe `infra/scripts/`. Se crea el comando
`crear-admin.sh`, que se corre **una sola vez** en el servidor. Base: `docs/52` §1 y §2.

| # | Dado | Cuando | Entonces |
|---|---|---|---|
| A1 | Un sistema **sin ningún admin** | Se corre `crear-admin.sh` y se dan correo, nombre, apellidos y teléfono | Se crea **un usuario con rol `admin`**, estado `ACTIVO` y `requiere2FA = true` ✅ (`docs/52` §2) |
| A2 | La cuenta creada | Se muestra la contraseña | Es **temporal**, se muestra **una sola vez** y no se guarda en ningún lado ✅ |
| A3 | `[Caso de abuso]` **Ya existe** un admin | Se corre otra vez | **Se niega** con un mensaje claro y **no cambia nada** ✅ (`docs/52` §2) |
| A4 | `[Caso de abuso]` Dos corridas **al mismo tiempo** | Pasa en una base sin admin | **Solo se crea uno**; la otra se niega (no hay carrera) 🟡 |
| A5 | Un correo ya usado por una cuenta que **no** es admin | Se corre el script | Se niega y no se convierte esa cuenta en admin sin decirlo 🟡 Q7 |
| A6 | La contraseña temporal | Se escribe en logs, historial de la terminal o auditoría | **No aparece** en ningún lado ✅ |
| A7 | El admin recién creado | Inicia sesión por primera vez | **Debe cambiar la contraseña, activar el segundo paso y guardar los 8 códigos** antes de ver nada ✅ (`docs/52` §2 paso 7; cambio S). La contraseña temporal solo sirve para cambiarse: **cambio P** (`docs/85` T1 a T10) ✅ |
| A8 | El script | Se llama desde una petición **HTTP** | **No se puede**: no existe ruta que cree admins desde fuera ✅ (decisión 135: «no hay registro público de admin») |
| A9 | El script | Termina | Queda **auditoría** «se creó el primer admin» con quién lo corrió y desde dónde ✅ (`U1`) |
| A10 | El script | Se corre sin la configuración de la base | **Falla con un mensaje claro** y no crea nada a medias |
| A11 | El script | Se corre en un **entorno `prod`** | Pide una **confirmación escrita** antes de crear 🟡 |

---

## 6. Orden en que se construye y se prueba

| Orden | Cambio | Por qué en ese orden |
|---|---|---|
| 1 | **U** (auditoría) | Los demás la necesitan para comprobar «queda en auditoría» |
| 2 | **J** (RS256) | Es independiente y cambia lo que firma; mientras más tarde, más servicios lo usan |
| 3 | **S** (segundo paso) | Lo necesitan el admin y el personal de plataforma |
| 4 | **A** (primer admin) | Crea al admin, que ya exige S |
| 5 | **I** (invitación) | Usa S (para el personal de plataforma) y la auditoría |

**Cada cambio** pasa por la regla de `AGENTS.md`: un agente lo desarrolla, **otro lo revisa**, y el hook
`dev-y-revisor.py` bloquea cualquier commit de `services/` sin la revisión aprobada.

---

## 7. Preguntas para el dueño

**Contestadas el 22-12-2026 (aceptó todas las recomendaciones):** Q1 → decisión 253 (una sola tabla de auditoría) · Q2 → 254 (se cancela si falla la auditoría) · Q3 → 255 (se cierran todas las sesiones) · Q4 → 256 (5 intentos, bloqueo de 15 min, código de correo de 10 min) · Q5 → 257 (enlace de 48 h) · Q6 → 258 (iniciar sesión y aceptar) · Q7 → 259 (el script se niega).

Sin preguntas abiertas.

---

## 8. Qué sigue

1. Revisas la lista completa (Q1 a Q7 ya son decisiones 253 a 259).
2. Cuando apruebes `docs/83`, se empieza por **U** (auditoría) y después **J**, **S**, **A** e **I**, con un agente que
   desarrolla y otro que revisa cada uno.
3. ~~No se escribe código hasta que esta lista esté aprobada~~ → aprobada el 22-12-2026; **U, J y S ya están hechos y revisados** (ver §9).

---

## 9. Lo construido y lo que se decidió sobre la marcha (22-12-2026)

**Hecho y revisado (un agente desarrolla, otro revisa, el coordinador verifica):**

| Cambio | Qué quedó | Commit local | Pruebas |
|---|---|---|---|
| **U** auditoría | Tabla única inmutable (V5), `OperacionAuditada` | `35065d2` | 584 |
| **J** RS256 | Firma RS256 con `kid`, JWKS, cierre de sesiones (V6), API 1.6.0 | `1478a4d` | 617 |
| **S** segundo paso | App autenticadora o correo, recuperación, bloqueo, `amr`, V7, API 1.7.0 | `c24d02e` | 709 |
| **A** primer admin | `infra/scripts/crear-admin.sh` + comando de la aplicación (`--rutaluvianos.comando=crear-admin`, sin puerto), candado en la base, auditoría `CREAR_PRIMER_ADMIN`, sin migración, API 1.7.1 | ver `git log` | 779 (1 saltada: `shellcheck`) |

**Decisiones de diseño que tomó el equipo al construir S** (no estaban en tu lista; están en el código y el revisor las aprobó, pero son **tuyas**: si alguna no te gusta, se cambia):

| # | Qué se decidió | Por qué |
|---|---|---|
| D-S1 | **Un solo método por persona** (app **o** correo), sin dar el correo como respaldo de quien eligió la app | Dos métodos duplican la forma de entrar; con el correo de respaldo, quien robe el correo salta la app |
| D-S2 | **Con el segundo paso ya activo no se reconfigura con solo la contraseña** (409) | Si se pudiera, quien robe la contraseña registraría su propia app. Recuperarse exige los códigos de recuperación o el comando del servidor, que **aún no existe** |
| D-S3 | `/v1/admin/**` exige `mfa` **siempre**; en las demás rutas solo si el token trae un rol de plataforma; y asignar o quitar roles lo exige según los roles **en la base** | El revisor probó que mirar solo el token deja un hueco de 15 min |
| D-S4 | Dar un rol de plataforma **cierra las sesiones vivas** de esa persona | Igual que al quitarlo (decisión 204) |
| D-S5 | El acceso intermedio **se gasta** al completar el paso (lista negra en memoria) | No reutilizable; con varias instancias pasa a Redis (`docs/71` §5) |
| D-S6 | Topes de código por correo: **3 por hora y 10 por día**, configurables | `docs/54` §6.9.3 |

**Riesgos conocidos y aceptados (el revisor los anotó; no bloquean):**
- Quien tiene primero la contraseña de una cuenta de plataforma sin segundo paso lo configura él. **Cambio A:** el script avisa en pantalla que se complete el segundo paso de inmediato, pero **el caso A7 (cambio forzoso de la contraseña temporal) no se pudo cumplir**: no existe en `identidad` ningún endpoint de cambiar o recuperar contraseña. Propuesta: columna `contrasena_temporal`, endpoint de cambio protegido por el token intermedio y login que lo exija; va dentro de «Recuperar contraseña» (`docs/75` P5). Mientras tanto, quien vea primero la contraseña mostrada puede quedarse con el admin: **riesgo que el dueño debe aceptar**.
- **Cambio I (invitaciones, API 1.8.0, V8):** 919 pruebas, revisor independiente en 2 rondas (40 mutaciones propias; 31 detectadas en la primera, las 4 sobrevivientes reales se cerraron en la segunda: reinvitar tras vencer, reinvitar a otro rol/negocio, el enviador de desarrollo y el inflado de la auditoría). Decisiones del equipo **por confirmar**: (1) la ruta de plataforma es `POST /v1/plataforma/personal/invitaciones` (no `/v1/admin/...`, porque `a8_noHayRutaQueCreeAdmins` prohíbe rutas de escritura bajo «admin» y se prefirió no debilitar ese guardián; el segundo paso lo exige el caso de uso); (2) el dueño invita solo `encargado` y `empleado`, el admin solo `operador`, `soporte` y `cobranza`; (3) al aceptar sin cuenta se pide teléfono y la cuenta nace PENDIENTE con el correo verificado y el teléfono sin confirmar (no puede aceptar una segunda invitación con sesión hasta confirmarlo); (4) no se audita el rechazo de un enlace que ni existe, para que un anónimo no infle la auditoría inmutable (decisión del coordinador); (5) se revalida al invitador al aceptar; (6) el sistema de correo es un puerto sin proveedor real. **Riesgos aceptados:** el servicio no tiene límite de tasa (un dueño puede mandar muchas invitaciones y un anónimo puede probar enlaces sin freno; hay que poner topes por dueño y por IP **antes de conectar el correo real**); quien registró antes ese correo sin verificarlo bloquea la aceptación (solo denegación, no da acceso); `i13_sinDiferenciaDeTiempo` solo detecta diferencias gruesas; `DELETE /v1/invitaciones/{id}` con un id inexistente responde 204 a cualquier autenticado.
- **Cambio A, decisiones del equipo (por confirmar):** «ya existe admin» cuenta solo ACTIVO y SUSPENDIDO, así que con el único admin REVOCADO el script permite crear otro (camino de recuperación mientras no exista `recuperar-admin.sh`); la contraseña solo se muestra con terminal; en todos los entornos se pide «si» y en producción la frase `CREAR ADMIN EN PRODUCCION`; los rechazos dejan fila `NEGADO` en la auditoría; el comando exige las claves JWT y del segundo paso aunque no firme; el `.env` del script no interpreta comillas y se rechaza si es escribible por otros; no hay `recuperar-admin.sh`; la versión 1.7.1 es parche sin cambio de contrato HTTP (puede rotularse «sin cambio de API»). No se pudo verificar: `shellcheck`, una terminal real (TTY), el JAR en producción.
- Con la contraseña de un admin que usa correo, se pueden agotar sus 3 códigos por hora y 10 por día (negación de servicio contra esa persona). Quien ya tiene la contraseña ya está dentro de lo comprometido.
- `GET /v1/negocios/{id}/roles` solo lee la base y no exige `mfa` (solo lectura); se puede cerrar al construir las pantallas de admin.
- Diferencia de ~2 ms en el login de una cuenta inexistente (preexistente, dentro del ruido por red).
- El cifrado del secreto TOTP no tiene rotación de clave (solo el prefijo `v1.`); perder la clave obliga a reconfigurar las apps.
- El aviso de bloqueo y el código por correo **no se entregan todavía**: no hay proveedor de correo (Resend). Hasta entonces el método correo no se puede completar a mano en desarrollo.
- **Cambio P (contraseña y límite de tasa, API 1.9.0, V9):** 1015 pruebas, revisor independiente en 2 rondas (48 mutaciones propias; sobrevivieron 10 y de ellas se pidieron pruebas: IP real en los tres controladores —el hallazgo mayor—, tope de 5 intentos del código, empate de tiempo con cuenta inexistente, cierre de sesiones del cambio forzoso, vencimiento a 10 min, rutas con `;jsessionid`). **Quedan sin hacer, para decidir:** (1) 10 intentos por hora por correo pueden impedir que una víctima recupere su cuenta; (2) unos 8 ms de diferencia de tiempo entre cuenta real e inexistente en restablecer; (3) el tope por IP cuenta la dirección IPv6 completa, un bloque /64 lo evade; (4) el tope de 30 por minuto es uno solo para todas las rutas públicas (NAT); (5) un admin creado antes de V9 no queda obligado a cambiar su contraseña temporal; (6) un código de 6 dígitos tiene riesgo residual estándar, uno de 8 lo bajaría 100 veces.
