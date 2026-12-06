# 39 — Diseño de base de datos: `identidad` (empezamos por `usuario`)

> Fase 0.5 del roadmap (doc 13): **el diseño se aprueba antes de escribir código**. Este documento cubre el
> primer microservicio, **`identidad`**, y empieza por la tabla que todo lo demás usa: **`usuario`**.
>
> **Nota de restauración (05-12-2026):** este archivo había sido sobrescrito por error con una copia del doc
> 41 (lo detectaron los agentes revisor y corrector, y lo confirmé yo). Se reconstruyó desde la conversación
> incorporando todas las decisiones posteriores: teléfono y correo obligatorios, apellidos obligatorios,
> fecha de nacimiento opcional, modo de pruebas e índice único parcial.

---

## 1. Qué hace el microservicio `identidad` (y qué NO hace)

| Hace | NO hace |
|---|---|
| Registrar personas (clientes, dueños de negocio, repartidores, admin) | Guardar productos ni pedidos (`catalogo`, `pedidos`) |
| Login con correo o teléfono + contraseña, o **código por correo** | Guardar dinero del cliente (`pagos`) |
| Sesiones y cierre en todos los dispositivos | Decidir precios ni comisiones |
| Roles, plantillas y permisos (docs 43 y 44) | Guardar la foto del INE (solo el **resultado**, doc 11) |
| Verificación de identidad (KYC ligero) | Subir imágenes de productos |
| Consentimientos (términos y privacidad) | Facturar |
| Llaves de API de los negocios | — |

**Dato clave:** el **usuario es global**, no pertenece a un negocio. La misma persona puede ser **cliente,
dueño y repartidor** a la vez (doc 51) y **no se duplica la cuenta**.

---

## 2. Tabla `usuario` (la principal)

| Columna | Tipo | Qué guarda | Por qué existe | Regla |
|---|---|---|---|---|
| `id` | `uuid` | Identificador interno | Nunca se muestra | PK, generado en la app |
| `nombre` | `text` | Nombre de pila | Saludo, hoja de ruta, factura | 2–60 caracteres, no solo espacios ni números |
| `apellidos` | `text` | Apellidos | Factura y verificación | **Obligatorio desde el registro** (decisión 107) |
| `correo` | `citext` | Correo de la cuenta | Identificador alterno y canal del **código de entrega** (gratis) | **Obligatorio y único**, sin distinguir mayúsculas |
| `correo_pendiente` | `citext` | Correo nuevo sin confirmar | Cambiar correo sin perder el anterior | `NULL` si no hay cambio en curso |
| `correo_verificado_en` | `timestamptz` | Cuándo se verificó | Sin verificar no se puede comprar | `NULL` = no verificado |
| `telefono` | `text` | Celular en **E.164** (+52…) | Contacto del repartidor; sirve para entrar | **Obligatorio y único** (decisiones 100 y 102) |
| `telefono_verificado_en` | `timestamptz` | Cuándo se confirmó | Evita números falsos | Se confirma por **SMS** al registrarse |
| `contrasena_hash` | `text` | Hash **Argon2id** | Entrar con contraseña | Nunca en claro; nulo si solo usa código |
| `contrasena_actualizada_en` | `timestamptz` | Último cambio | Forzar cambio y cerrar sesiones | — |
| `estado` | `text` | `PENDIENTE`/`ACTIVO`/`SUSPENDIDO`/`BLOQUEADO`/`BAJA` | Gobernar quién opera | Ver §3 |
| `nivel_confianza` | `smallint` | 0 a 3 | Desbloquea efectivo contra entrega (doc 10) | Se **calcula**; no baja sin incidente auditado |
| `monto_comprado_total` | `numeric(12,2)` | Suma histórica | Criterio real de los niveles | Solo lo escribe el sistema |
| `pedidos_entregados` | `integer` | Pedidos completados | Segundo criterio de nivel | — |
| `calificacion_interna` | `numeric(3,2)` | Promedio 1–5 **interno** | Privilegios y asignaciones (doc 09 §13) | Nunca se muestra públicamente |
| `fecha_nacimiento` | `date` | Fecha de nacimiento | Bloquear venta a menores en categorías restringidas | **Opcional** (101); se pide al comprar alcohol/tabaco |
| `acepta_marketing` | `boolean` | Si aceptó promociones | Consentimiento separado | Por defecto `false` |
| `ultimo_acceso_en` | `timestamptz` | Último login exitoso | Detectar cuentas abandonadas | — |
| `bloqueado_en` / `bloqueo_motivo` | `timestamptz` / `text` | Cuándo y por qué se bloqueó | Auditoría de cambios de estado | Motivo obligatorio |
| `creado_en` / `actualizado_en` | `timestamptz` | Alta y último cambio | Auditoría | Trigger en `actualizado_en` |
| `baja_en` / `baja_motivo` | `timestamptz` / `text` | Cuándo y por qué se dio de baja | **No se borra la fila** | `NULL` = activo |

### Ejemplo con datos de Luvianos

| `id` | `nombre` | `apellidos` | `correo` | `telefono` | `estado` | `nivel` |
|---|---|---|---|---|---|---|
| `a1f0…` | María | López Ramírez | `maria.lopez@correo.com` | `+527891234567` | `ACTIVO` | 1 |
| `b72c…` | Juan | Pérez | `abarrotes.elelegante@correo.com` | `+527891112233` | `ACTIVO` | 0 |

---

## 3. Estados del usuario (y quién los cambia)

```
PENDIENTE ──(verifica correo + teléfono)──► ACTIVO ──(incidente comprobado)──► SUSPENDIDO
                                              │                                   │
                                              │                                   └──(apelación)──► ACTIVO
                                              ├──(fraude / orden judicial)──► BLOQUEADO
PENDIENTE ──(cuenta fraudulenta)──► BLOQUEADO
ACTIVO · SUSPENDIDO · PENDIENTE ──(pide baja)──► BAJA   (terminal: anonimiza)
BLOQUEADO ──(baja forzada por el admin)──► BAJA
```

| Estado | Puede entrar | Puede comprar | Puede vender |
|---|---|---|---|
| `PENDIENTE` | Solo a verificar | ❌ | ❌ |
| `ACTIVO` | ✅ | ✅ | ✅ (si tiene rol) |
| `SUSPENDIDO` | ✅ (ve motivo y apelación) | ❌ | ❌ |
| `BLOQUEADO` | ❌ | ❌ | ❌ |
| `BAJA` | ❌ | ❌ | ❌ (anonimizada) |

**Nunca un bloqueo silencioso** (doc 10): siempre hay motivo y forma de apelar.

### 3 bis. Índice único de teléfono: **tiene que ser parcial**

Al dar de baja, el teléfono se anonimiza con un **marcador reservado**: `+520****0000` (forma nacional `0000000000`).
Si el índice único
fuera total, **el segundo usuario dado de baja fallaría** al guardar el mismo marcador.

```sql
CREATE UNIQUE INDEX uq_usuario_telefono_activo
  ON identidad.usuario (telefono)
  WHERE estado <> 'BAJA';
```

1. El índice único **excluye** a los dados de baja.
2. El marcador está **reservado**: el registro normal **rechaza** `+520****0000` y `0000000000` (y variantes con +52, guiones
   o espacios).
3. La búsqueda por teléfono en soporte **ignora** las cuentas dadas de baja.
4. Si algún día se anonimiza el correo, aplica la misma regla.

---

## 4. Las demás tablas del servicio `identidad`

### 4.1 `sesion` — dónde está conectada la persona

| Columna | Tipo | Qué guarda | Regla |
|---|---|---|---|
| `id` | `uuid` | Identificador de la sesión | PK |
| `usuario_id` | `uuid` | De quién es | FK → `usuario` (al borrar, se borran sus sesiones) |
| `token_hash` | `text` | Hash del token | Nunca se guarda el token en claro |
| `dispositivo` | `text` | "Chrome en Android" | Para reconocer sus sesiones |
| `ip` | `inet` | IP de origen | Solo seguridad, nunca publicidad |
| `creado_en` / `expira_en` | `timestamptz` | Vigencia | 12 h; 30 días con "recordarme" |
| `revocada_en` | `timestamptz` | Si se cerró | Al cambiar contraseña se revocan todas |

### 4.1 bis `intento_login` — para frenar la fuerza bruta

| Columna | Tipo | Regla |
|---|---|---|
| `id` | `uuid` | PK |
| `correo` | `citext` | Tal como lo escribió la persona (puede no existir cuenta) |
| `ip` | `inet` | Origen |
| `exito` | `boolean` | Si entró o no |
| `creado_en` | `timestamptz` | Ventanas de 15 min y 1 h |

**No es auditoría:** se borra sola a las **24 h**. Se cuenta **por correo + IP** para que nadie pueda
bloquear la cuenta de otra persona a propósito (`docs/55` §3).

### 4.2 `codigo_acceso` — el código de 6 dígitos

| Columna | Tipo | Qué guarda | Regla |
|---|---|---|---|
| `id` | `uuid` | — | PK |
| `usuario_id` | `uuid` | A quién pertenece | FK |
| `tipo` | `text` | `LOGIN`/`VERIFICAR_CORREO`/`VERIFICAR_TELEFONO`/`RECUPERAR`/`AUTORIZAR_ACCESO` | Cada uno con su vigencia |
| `hash` | `text` | Hash del código | **Nunca** se guarda el código |
| `expira_en` | `timestamptz` | Vida | Login 10 min; verificación 24 h; recuperar 30 min |
| `usado_en` | `timestamptz` | Cuándo se usó | Un código **no** se usa dos veces |
| `intentos` | `smallint` | Fallos | 5 fallos lo invalidan |

### 4.3 Roles y permisos (detalle en docs 43 y 44)

| Tabla | Qué guarda | Regla |
|---|---|---|
| `rol_plantilla` | Plantillas del sistema (`es_sistema`) y copias del negocio | Las del sistema son **inmutables** (doc 44 §3 bis) |
| `rol_plantilla_accion` | Acciones de cada plantilla | Catálogo cerrado de 40 acciones (doc 43 §6) |
| `usuario_rol` | Qué rol tiene cada usuario y **en qué ámbito** | `negocio_id NULL` = plataforma; admite `permisos_extra[]` y `permisos_negados[]` |
| `permiso` | Catálogo de las 40 acciones | Fijo en código, no editable desde el panel |

### 4.4 `verificacion_identidad` (KYC ligero)

`id` · `usuario_id` · `tipo` (`INE|CURP|RFC|LICENCIA|COMPROBANTE_DOMICILIO`) · `resultado`
(`APROBADO|RECHAZADO|PENDIENTE`) · `revisado_por` · `revisado_en`

**Privacidad:** **no** se guarda la foto del INE; solo resultado, fecha y quién revisó (doc 11 §1 bis).

### 4.5 `direccion` — direcciones del cliente (máx. 5, una principal)

`id` · `usuario_id` · `alias` · `calle` · `numero` · **`entre_calles`** · **`referencia`** · `colonia_id` ·
`cp` · `lat` · `lng` · `foto_fachada_url` (da el descuento $50 → $35, decisión 48) · `es_principal` ·
`creado_en`

### 4.6 `consentimiento` — términos y privacidad

`id` · `usuario_id` · `documento` (`TERMINOS|PRIVACIDAD|MARKETING`) · `version` · `aceptado_en` · `ip` ·
`user_agent` — **prueba legal** (doc 11 §3).

### 4.7 `api_key` — negocio propio e integradores

`id` · `negocio_id` · `nombre` · `prefijo` (8 caracteres visibles) · `hash` (se muestra **una sola vez**) ·
`scopes[]` · `creada_en` · `ultima_usada_en` · `revocada_en`

### 4.8 `codigo_acceso_negocio` (la llave del dueño, doc 47 §3)

`id` · `negocio_id` · `hash` (SHA-256) · `alcance[]` (`pedidos|clientes|dinero|configuracion|inventario`) ·
`usos_maximos` · `usos_realizados` · `vence_en` · `revocado` · `generado_por` · `creado_en` · `usado_por[]`

### 4.9 `orden_autoridad` (camino B: policía, fiscalía, juez)

`id` · `negocio_id` · `autoridad` · `folio` · `documento_url` · `vigencia_desde` · `vigencia_hasta` ·
`registrado_por` · `creado_en`

### 4.10 `auditoria_acceso` (solo escribe el servidor)

`id` · `usuario_id` (o `NULL` si falló el login) · `accion` · `objeto` · `negocio_id?` ·
`permiso_usado{tipo,ref}?` · `resultado` (`ok|negado`) · `origen` (`web|android|ios|sistema`) · `ip` ·
`user_agent` · `creado_en`. **Retención 2 años. Sin UPDATE ni DELETE.**

---

## 5. Reglas que el diseño obliga a cumplir

1. **Un correo = una cuenta** y **un teléfono = una cuenta activa** (100 y 102).
2. **Nadie se borra de verdad**: `estado = BAJA` + anonimización; se conservan los registros fiscales 5 años.
3. **La contraseña nunca en claro**; el admin **jamás** puede verla (solo forzar cambio).
4. **Nombre, apellidos, teléfono y correo obligatorios desde el registro** (102 y 107).
5. **Fecha de nacimiento opcional**; se pide al comprar en categorías restringidas (101).
6. **El código de acceso caduca** y solo sirve una vez.
7. **Cambiar contraseña cierra todas las sesiones.**
8. **El usuario es global**; el aislamiento aplica a los datos del negocio, no a la persona.
9. **La calificación interna** solo la ve el admin con llave (doc 09 §13).
10. **Ningún precio ni umbral en el código**: van en `configuracion` (doc 48).

---

## 6. Índices (y por qué cada uno)

| Índice | Para qué consulta |
|---|---|
| `uq_usuario_correo` | Login y evitar duplicados |
| `uq_usuario_telefono_activo` **(parcial, §3 bis)** | Buscar por teléfono sin chocar con los dados de baja |
| `idx_usuario_estado` | Listar pendientes de verificación |
| `idx_sesion_usuario` | "Cerrar sesión en todos los dispositivos" |
| `idx_codigo_usuario_tipo` | Validar el código vigente |
| `idx_usuario_rol_negocio` | Saber quién puede qué en un negocio |
| `idx_auditoria_usuario_fecha` | Revisar accesos de una cuenta |

---

## 7. Las 5 preguntas del diseño: cómo quedaron

| # | Pregunta | Decisión |
|---|---|---|
| 1 | ¿Teléfono obligatorio desde el registro? | ✅ **Sí**, confirmado por SMS (100) |
| 2 | ¿Se pide fecha de nacimiento? | ✅ **Opcional**; solo en categorías restringidas (101) |
| 3 | ¿Se puede cambiar el correo? | ✅ **Sí**, verificando el nuevo y avisando al anterior |
| 4 | ¿Intentos antes de bloquear? | ✅ **5 → 15 min; 10 → 1 h + captcha** (105) |
| 5 | ¿Repartidor y admin se registran igual? | ✅ **Repartidor sí** (se aprueba); **admin no** (script, doc 52) |

---

## 8. Cierre

**Estado: ✅ CERRADO** — ficha de la tabla aprobada por el dueño el 05-12-2026 ("39 revisado, lo veo bien"),
**restaurada** el mismo día tras detectarse que el archivo había sido sobrescrito con el doc 41.
