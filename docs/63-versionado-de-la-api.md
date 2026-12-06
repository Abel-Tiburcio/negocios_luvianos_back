# 63 — Cómo versionar la API

> **Regla de oro:** una versión nueva **no se publica porque cambió el código**, se publica porque **cambió el
> contrato** y hay clientes que se romperían.

---

## 1. La versión va en la ruta: `/v1`

```
https://rutaluvianos.com/v1/usuarios
```

| Por qué en la ruta | Por qué no en una cabecera |
|---|---|
| Se ve en los registros y en un `curl` | Un `Accept: application/vnd.x.v2+json` no se ve al depurar |
| Se puede cachear y limitar por ruta en Nginx | Complica el caché y las reglas de la puerta |
| Es lo que entiende cualquiera | Solo lo entiende quien leyó la documentación |

**Solo hay una versión mayor en la ruta.** No se pone `v1.2.3`: la ruta dice "contrato 1".

---

## 2. Qué **no** necesita versión nueva (cambios compatibles)

| Cambio | ¿Rompe clientes? |
|---|---|
| Añadir un **campo nuevo** en la respuesta | No — un cliente que no lo conoce lo ignora |
| Añadir un **endpoint nuevo** | No |
| Añadir un **campo opcional** en la petición | No |
| Añadir un **nuevo valor** a un catálogo (p. ej. un `estado` nuevo) | No, **si** el cliente tiene un caso por defecto. Se avisa en el changelog |
| Añadir una **cabecera** nueva | No |
| **Mejorar** un mensaje de error (mismo `codigo`) | No — el cliente decide por `codigo`, no por el texto |
| Añadir un **campo a `detail`** del error | No |

> **Regla del cliente:** un cliente correcto **nunca** revienta por un campo desconocido. Si revienta, el cliente
> está mal escrito, no la API.

---

## 3. Qué **sí** obliga a `/v2` (cambios que rompen)

| Cambio | Por qué rompe |
|---|---|
| **Quitar** o **renombrar** un campo | El cliente lo busca y no está |
| **Cambiar el tipo** (`string` → `number`) | Se rompe el parseo |
| Volver **obligatorio** un campo que era opcional | Las peticiones viejas empiezan a dar 400 |
| Cambiar el **significado** de un campo | Peor que quitarlo: falla en silencio |
| Cambiar el **código de estado** de un caso | El cliente decide por el status |
| Cambiar el **`codigo`** de un error | Igual: es el contrato de errores |
| **Quitar un endpoint** | Manifiesto |
| Cambiar la **forma del error** (fuera de RFC 7807) | Afecta a todo |

### Ejemplo concreto de este proyecto

Renombrar `apellidos` → `apellidoPaterno` **no** se hace en `/v1`. Se hace así:

1. `/v1` **conserva** `apellidos` y **añade** `apellidoPaterno` (los dos, con el mismo valor).
2. Se avisa en el changelog: *"`apellidos` queda obsoleto; usa `apellidoPaterno`"*.
3. Cuando **ya no queden clientes** con la versión vieja (medido, no supuesto), se publica `/v2` sin `apellidos`.

---

## 4. Cómo se publica `/v2` (sin romper a nadie)

| Paso | Detalle |
|---|---|
| 1 | `/v2` **nace junto** a `/v1`; no se apaga nada el mismo día |
| 2 | `/v1` sigue funcionando **al menos 6 meses** desde el aviso |
| 3 | Las respuestas de `/v1` llevan las cabeceras **`Deprecation`** y **`Sunset`** (RFC 8594) con la fecha de apagado |
| 4 | Se avisa a los negocios y a la app (aviso en el panel y en el changelog) |
| 5 | Pasada la fecha, `/v1` responde **410 Gone** con un mensaje claro y un enlace a la guía |
| 6 | Se mide el uso real de `/v1` antes de apagarla: **no se apaga a ciegas** |

```
Sunset: Sat, 01 Aug 2026 00:00:00 GMT
Deprecation: true
Link: <https://rutaluvianos.com/docs/v2>; rel="successor-version"
```

---

## 5. Cómo se implementa en el código

| Capa | Regla |
|---|---|
| **Dominio** (`domain/`) | **No se versiona**: las reglas del negocio son las mismas para todas las versiones |
| **Casos de uso** (`application/`) | **No se versionan**: sirven a `/v1` y a `/v2` |
| **Adaptador REST** (`adapter/in/rest/`) | Aquí vive la versión: `v1/UsuarioControladorV1.java`, y luego `v2/UsuarioControladorV2.java` |
| **DTO** | **Uno por versión**. No se reutiliza el DTO de `/v1` en `/v2` (si se reutiliza, cualquier cambio en uno afecta al otro) |

```
adapter/in/rest/
├── v1/
│   ├── UsuarioControlador.java
│   └── dto/…
├── v2/
│   ├── UsuarioControlador.java
│   └── dto/…
└── ManejadorDeErrores.java     ← común a todas las versiones
```

**El error es común**, porque el formato RFC 7807 y los `codigo` son parte del contrato de todas las versiones.

---

## 6. Lo que **no** se versiona

| Cosa | Por qué |
|---|---|
| La **base de datos** con `/v1`, `/v2` | Se versiona con **Flyway** (`V1`, `V2`…), que es otra cosa: cambios de esquema |
| Los **eventos de dominio** | Son internos; se versiona el *esquema del evento* aparte si algún día se publica |
| Las **rutas internas** entre servicios | Se acuerdan entre servicios; no son contrato público |
| El **`type` de los errores** (`https://rutaluvianos.com/errores/…`) | Son URLs estables: no se cambian aunque cambie la versión |

---

## 7. Versión de la **app** (no confundir con la de la API)

Una app móvil **no se puede actualizar a la fuerza**. Por eso la API recibe la versión del cliente:

| Cabecera | Ejemplo | Para qué |
|---|---|---|
| `X-App-Version` | `2.3.1` | Saber qué app está llamando |
| `X-App-Plataforma` | `android` / `ios` / `web` | Métricas y mensajes distintos |

**Política:** la API soporta las **2 versiones anteriores** de la app. Una app más vieja recibe:

```
426 Upgrade Required
{"codigo":"ACTUALIZA_LA_APP","detail":"Actualiza la aplicación para seguir usando el servicio"}
```

Y nunca se rompe una app que sí está en el rango soportado.

---

## 8. Versionado de la base de datos (Flyway) — no es lo mismo

| | API (`/v1`) | Base (`V1`, `V2`) |
|---|---|---|
| Qué cuenta | El contrato con los clientes | El esquema físico |
| Cambia cuando | Cambia lo que el cliente ve | Cambia una tabla, columna o índice |
| Se puede deshacer | Sí: se apaga la ruta | **No**: hacia adelante, con otra migración |
| Regla del repo | Ver §3 | `V1` **no** se toca si ya está en producción (decisión 147) |

**Las dos pueden ir a distinta velocidad:** se puede tener `/v1` durante años con la base en `V9`.

---

## 9. Changelog obligatorio

Cada cambio que ve el cliente se anota en `CHANGELOG.md`:

```markdown
## [API 1.4.0] — 2026-12-20
### Añadido
- `POST /v1/usuarios/telefono/verificacion` (nuevo endpoint)
- Campo `motivoSuspension` en `GET /v1/usuarios/yo`

### Cambiado
- El mensaje de `CODIGO_INVALIDO` ahora sugiere pedir otro código (mismo `codigo`)

### Obsoleto
- `apellidos` en `POST /v1/usuarios` → usar `apellidoPaterno` (se quita en `/v2`)
```

| Regla | Detalle |
|---|---|
| Se numera `MAYOR.MENOR.PARCHE` | MAYOR = `/v2`; MENOR = campo o endpoint nuevo; PARCHE = corrección compatible |
| Se anota **antes** de publicar | Si no está en el changelog, no se publicó |
| Sin secretos ni datos internos | Solo lo que ve el cliente |

---

## 10. Pruebas de contrato por versión

| Regla | Por qué |
|---|---|
| Cada versión tiene **su** suite de contrato | Si `/v2` rompe `/v1`, la suite de `/v1` lo detecta |
| Las pruebas **no** se comparten entre versiones | Una prueba compartida "se adapta" y deja de vigilar |
| Antes de apagar `/v1`, su suite sigue verde | Un cliente viejo merece que su contrato siga cumpliéndose hasta el final |

---

## 11. Checklist antes de publicar una versión

```
☐ ¿Cambió algo que el cliente ve?         → si no, es PARCHE, no hace falta versión nueva
☐ ¿Rompe a un cliente existente?           → si sí, es /v2 (no se hace en /v1)
☐ ¿Está anotado en CHANGELOG.md?           → sin esto no se publica
☐ ¿Las pruebas de contrato de TODAS las   → si una falla, no se publica
   versiones vivas están verdes?
☐ ¿La documentación (docs/59) está al día? → el documento manda
☐ ¿Se avisó a los negocios de lo obsoleto? → 6 meses antes del apagado
☐ ¿La app soporta la versión nueva?        → probar con la app real, no con curl
```

---

## 12. Lo que ya está decidido en este proyecto

| Decisión | Contenido |
|---|---|
| Ruta `/v1` | Todas las rutas nacen con `/v1` (`docs/59` §1) |
| Formato de error RFC 7807 | Igual en todas las versiones; los `codigo` son estables |
| El dominio **no** se versiona | Las reglas sirven a todas las versiones |
| Un DTO por versión | No se reutilizan entre `/v1` y `/v2` |
| Migraciones hacia adelante | `V1` no se toca si ya está en producción (decisión 147) |
