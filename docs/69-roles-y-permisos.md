# 69 — Roles y permisos: dónde viven y cómo se implementan (entrega 7a)

**Estado:** ✅ **implementado** (7a-1, 7a-2 y 7a-3; API 1.5.0 y 1.5.1, último commit `46339d1`) · **Entrega:** 7a · **Servicio:** `identidad`

> **La decisión 192 está cerrada:** se eligió **JWT + Spring Security**. Lo que en la versión anterior de este
> documento bloqueaba la entrega («¿token opaco o JWT?») ya no aplica. Lo que sí cambia con JWT está en §9 bis.

> **Respuesta corta a «¿es aquí en este micro?»: sí, en `identidad`.** Y la razón no es comodidad: es que la
> autorización se decide **en cada petición**, y la petición ya pasa por `identidad` para resolver el token.

---

## 0. Glosario — una palabra, un significado

La confusión de estos días vino de aquí: «perfil» se usaba para tres cosas. Queda así, y **no se cambia**:

| Palabra | Qué es | Cuántos | Dónde vive |
|---|---|---|---|
| **Cuenta** | cómo entras: correo + contraseña | **una** por persona | `usuario.correo`, `usuario.hash_contrasena` |
| **Perfil** | la persona: nombre, teléfono, foto, estado, nivel de confianza | **uno** por persona (`usuario`) | tabla `usuario` · `GET /v1/usuarios/yo` |
| **Rol** | qué **haces** en un **ámbito**: `dueno` del negocio X, `repartidor`, `cliente`, `admin` | **varios** por perfil | tabla `usuario_rol` |
| **Plantilla** | el **conjunto de permisos** de un rol, que el negocio copia y ajusta | varias por rol | `rol_plantilla` (7b) |
| **Acción** | la unidad mínima de permiso: `PEDIDO_VER`, `PRECIO_EDITAR` | ~40, cerrado | `enum Accion` |

> **Lo que esto significa en la práctica:** el `Perfil` que devuelve `ServicioConsultarPerfil` **sí trae los datos
> del usuario** — porque perfil **es** la persona. No hay nada que renombrar. Lo que nunca debe llamarse
> «perfil» es la lista de permisos: eso es **plantilla**, y lo que se ejerce en un negocio es un **rol**.

> **Consecuencia sobre `docs/03` §1**, que decía «un usuario puede tener varios perfiles: Comprador, Dueño,
> Repartidor»: esos no son perfiles, son **roles**. Se corrigió la redacción allí (§1) para que no vuelva a
> confundir.

---

## 1. Por qué los roles van en `identidad` y no en un servicio aparte

| Motivo | Detalle |
|---|---|
| **Se decide en el camino de cada petición** | El `FiltroDeToken` ya resuelve `sesión → usuario`. Si los roles vivieran en otro servicio, cada petición añadiría una llamada de red (o una caché que se queda vieja y da permisos de más) |
| **El dato es diminuto** | Unas pocas filas por persona (`usuario_rol`). No justifica un despliegue propio |
| **Es el mismo agregado lógico** | «Quién eres» y «qué puedes hacer» cambian juntos: al dar de baja a alguien se le quitan sus roles en la misma transacción |
| **Los negocios todavía no existen como servicio** | `negocio_id` se guarda como **referencia sin llave foránea** (UUID). Cuando exista el servicio `negocios`, nadie tiene que migrar nada: el vínculo ya es débil a propósito |

**Lo que NO va aquí:** el catálogo de negocios, sus datos fiscales, sus productos. `identidad` **no valida** que
el negocio exista; eso lo hace quien asigna el rol (llamando a `negocios` cuando exista). Se documenta como
**referencia suelta** y se anota la deuda.

**Y lo que se descarta:** un servicio `permisos` aparte. Con 6 tablas y ~40 acciones es un despliegue, una base y
una caché más para ahorrar cero; se reevaluaría si hubiera terceros o decenas de miles de negocios.

---

## 2. Lo que ya está decidido en los documentos (no se reinventa)

| Documento | Qué fija |
|---|---|
| `docs/43` §1 | Los **7 tipos de persona** y sus códigos de rol: `admin`, `operador`, `cobranza`, `soporte`, `dueno`, `encargado`, `empleado`, `repartidor`, `transportista`, `cliente` |
| `docs/43` §1 | **Una persona = un perfil**, con **varios roles en ámbitos distintos** (tú eres `admin` de la plataforma **y** `dueno` de tu negocio **y** `repartidor`) |
| `docs/43` §6 | La **matriz rol → acciones** (catálogo cerrado de ~40 acciones, no se inventan otras) |
| `docs/42` §2 | La jerarquía: **se ve hacia abajo, nunca al lado ni hacia arriba** |
| `docs/39` §4.3 | Las tablas: `usuario_rol` (`negocio_id NULL` = plataforma), `rol_plantilla`, `rol_plantilla_accion`, `permiso` |
| `docs/44` | Las plantillas configurables: las del sistema son **inmutables**, se duplican para personalizar |

**Consecuencia:** lo que falta no es diseño, es **la ficha de la tabla, el catálogo en código y los endpoints**.

---

## 3. Alcance de la entrega 7a (lo que sí y lo que no)

| ✅ Entra en 7a | ⏳ Queda para 7b |
|---|---|
| Tabla `usuario_rol` (migración `V4`) | `rol_plantilla` y `rol_plantilla_accion` (roles personalizados) |
| Catálogo de **roles** y de **acciones** en código (enum) | Pantalla de plantillas y `permisos_extra[]` / `permisos_negados[]` |
| Reglas de asignación (quién puede dar qué rol) | Panel de administración |
| `puedeComprar` / `puedeVender` **reales** (cierra la decisión 139) | `acceso` (la llave del dueño) y auditoría de accesos |
| Endpoints para ver, asignar y revocar | Verificación de identidad (INE/RFC) |

**Por qué así:** sin `puedeVender` real no hay `catálogo` con dueño, y sin asignación de roles no hay forma de
nombrar a un encargado. Las plantillas personalizadas son una comodidad, no un bloqueo.

---

## 4. Ficha de la tabla `usuario_rol` (migración `V4__roles.sql`)

> **Nota de numeración:** `V1` anuncia en su cabecera que los roles llegan «en V2», pero `V2` se usó para el
> bloqueo optimista y `V3` para el refresco rotativo. Los roles son **`V4`**. El comentario de `V1` **no se
> toca**: cambiar un archivo de migración ya aplicado cambia su checksum y Flyway falla al arrancar
> («Migration checksum mismatch»). La corrección se anota aquí.

| Columna | Tipo | Regla |
|---|---|---|
| `id` | `uuid` | PK; lo genera la aplicación |
| `usuario_id` | `uuid` | **FK** → `usuario(id)` `ON DELETE RESTRICT` (no se borra un usuario con roles vivos: primero se da de baja) |
| `negocio_id` | `uuid` **NULL** | `NULL` = ámbito **plataforma**. **Sin FK**: el negocio vive en otro servicio |
| `rol` | `text` | Catálogo cerrado: `admin`, `operador`, `cobranza`, `soporte`, `dueno`, `encargado`, `empleado`, `repartidor`, `transportista`, `cliente`. **`CHECK` de lista** |
| `estado` | `text` | `ACTIVO` \| `SUSPENDIDO` \| `REVOCADO` (por defecto `ACTIVO`) |
| `desde` / `hasta` | `timestamptz` | `hasta` nulo = indefinido |
| `asignado_por` | `uuid` NULL | Quién lo dio (para auditoría) |
| `creado_en` / `actualizado_en` | `timestamptz` | |
| `version` | `bigint` | Bloqueo optimista (como las otras tablas) |

**Restricciones e índices**

| Nombre | Qué impide / acelera |
|---|---|
| `chk_usuario_rol_ambito` | Un rol **de negocio** exige `negocio_id`; un rol **de plataforma** (`admin`, `operador`, `cobranza`, `soporte`) exige `negocio_id IS NULL` |
| `chk_usuario_rol_rango` | `hasta` nulo o **posterior** a `desde` |
| `uq_usuario_rol_vigente` *(parcial)* | `(usuario_id, negocio_id, rol) WHERE estado = 'ACTIVO'` — nadie tiene el mismo rol dos veces en el mismo ámbito |
| `idx_usuario_rol_negocio` | Saber quién puede qué en un negocio (`docs/39` §4.3) |
| `idx_usuario_rol_usuario` | Cargar los roles en cada petición |

**Nota sobre `cliente`:** hoy comprar no exige rol (decisión: cualquier `ACTIVO` compra). El rol `cliente` existe
para cuando haya que distinguir «comprador con historial»; la tabla lo admite sin cambiar nada.

---

## 5. El catálogo en código (fijo, no editable desde el panel)

```java
// domain/rol/Rol.java
public enum Rol { ADMIN, OPERADOR, COBRANZA, SOPORTE, DUENO, ENCARGADO, EMPLEADO,
                  REPARTIDOR, TRANSPORTISTA, CLIENTE }
```

```java
// domain/rol/Accion.java  (las ~40 de docs/43 §6, en MAYÚSCULAS: pedido.ver → PEDIDO_VER)
public enum Accion { PEDIDO_VER, PEDIDO_PREPARAR, PEDIDO_COBRAR, PEDIDO_MOSTRADOR,
                     PRODUCTO_EDITAR, ARTICULO_STOCK, PRECIO_EDITAR, CLIENTE_VER, … }
```

```java
// domain/rol/PermisosPorRol.java  — la matriz de docs/43 §6, traducida a código
private static final Map<Rol, Set<Accion>> PERMISOS = Map.of(
        DUENO,        EnumSet.allOf(Accion.class),          // todas las del negocio
        ENCARGADO,    EnumSet.of(PEDIDO_VER, PEDIDO_PREPARAR, …, PRECIO_EDITAR, CLIENTE_VER),
        EMPLEADO,     EnumSet.of(PEDIDO_VER, PEDIDO_PREPARAR, PEDIDO_COBRAR, PEDIDO_MOSTRADOR),
        REPARTIDOR,   EnumSet.of(ENTREGA_VER_ASIGNADAS, …),
        …);
```

**Por qué en código y no en tabla:** el compilador verifica los nombres; una acción inventada **no compila**. La
tabla `permiso` del doc 39 se sustituye por este enum (se anota el cambio).

---

## 6. Reglas de negocio (las que van al dominio, con prueba)

| # | Regla | Error si se rompe |
|---|---|---|
| 1 | **Nadie se asigna un rol a sí mismo** para escalar | `NoPuedesAsignarteEseRol` |
| 2 | **Solo el `dueno`** de ese negocio (o `admin`) puede dar roles **de ese negocio** | `SinPermisoParaAsignar` |
| 3 | El **`dueno` no puede** dar `admin`, `operador`, `cobranza` ni `soporte` (roles de plataforma) | `SinPermisoParaAsignar` |
| 4 | **No se puede dar un rol a quien no está `ACTIVO`** | `UsuarioNoActivo` |
| 5 | **No se puede dar un rol de negocio sin `negocio_id`**, ni uno de plataforma con él | `AmbitoInvalido` |
| 6 | **No hay dos roles `ACTIVO` iguales** en el mismo ámbito | `RolYaAsignado` (y en la base, `uq_usuario_rol_vigente`) |
| 7 | **Revocar** deja `estado = REVOCADO` y `hasta`; no borra la fila (auditoría) | — |
| 8 | Al dar de **baja** a una persona, sus roles pasan a `REVOCADO` y **sus sesiones vivas entran en la lista negra** (decisión 204), todo **en la misma transacción** | — |

**La jerarquía no se implementa como «nivel numérico»:** se implementa como **conjunto de acciones por rol**. Un
`encargado` no ve los datos del `dueno` porque su conjunto **no incluye** esas acciones, no porque su número sea
menor. (Es más simple y no se puede «subir de nivel» con un `+1`.)

---

## 7. Endpoints (entrega 7a)

| Método y ruta | Quién | Qué hace |
|---|---|---|
| `GET /v1/usuarios/yo/roles` | el propio usuario | Sus roles vigentes y en qué ámbito; alimenta `puedeVender` |
| `POST /v1/roles` | `dueno` del negocio o `admin` | `{correo, rol, negocioId?}` → **201** |
| `DELETE /v1/roles/{id}` | `dueno` del negocio o `admin` | **204**, deja `REVOCADO` |
| `GET /v1/negocios/{negocioId}/roles` | `dueno` de ese negocio o `admin` | Lista de quién tiene qué |

Y el cambio de contrato (compatible):

```json
// POST /v1/sesiones y GET /v1/usuarios/yo  →  "puedeVender": true
// porque ya existe una fila ACTIVA con rol de negocio
```

---

## 8. Pruebas obligatorias de 7a

| Prueba | Qué comprueba |
|---|---|
| `elDuenoPuedeAsignarEncargado` | Camino bueno: 201 y fila `ACTIVO` |
| `unEmpleadoNoPuedeAsignarRoles` | 403 |
| `nadieSeAsignaUnRolASiMismo` | 409 |
| `elDuenoNoPuedeDarRolDePlataforma` | 403 |
| `unRolDeNegocioSinNegocioIdEsInvalido` | 400 |
| `noSePuedeAsignarDosVecesElMismoRol` | 409 **y** el índice parcial muerde en la base |
| `puedeVenderEsTrueConRolDeNegocio` | Cierra la decisión 139 |
| `puedeVenderEsFalseSinRol` | El de hoy sigue valiendo |
| `revocarDejaDeDarPermiso` | Tras `DELETE`, `puedeVender` vuelve a `false` |
| `darDeBajaRevocaLosRoles` | En la misma transacción |
| `elTokenLlevaLosRoles` | Con JWT los roles **sí** viajan en el claim `rol` (decisión 192), con su ámbito |
| `revocarUnRolMataLaSesionEnElActo` | Al revocar un rol se meten los `sid` vivos de ese usuario en la lista negra (194) → la siguiente petición es **401**: el rol no sobrevive hasta que venza el token |

---

## 9. Plan de la entrega 7a (en este orden)

| Paso | Qué | Verde si |
|---|---|---|
| 1 | Este documento (hecho) | — |
| 2 | `domain/rol/` + pruebas de dominio | 406 + nuevas |
| 3 | Migración `V4__roles.sql` + pruebas de base (CHECK, índice parcial, FK) | PostgreSQL real |
| 4 | `RepositorioRolesJpa` + mapeador | pruebas de integración |
| 5 | Casos de uso (`AsignarRol`, `RevocarRol`, `ConsultarRoles`, `DarDeBajaUsuario`) — **interfaz primero** (173) | ✅ **hecho (7a-2)** |
| 6 | Endpoints + `puedeVender` real | ✅ **hecho (7a-2)**: 201/204/200 y `puedeVender` por `RepositorioRoles` |
| 7 | Revisión, sello, commit | ✅ **hecho**: 542 pruebas, 0 saltadas, 5 mutaciones muerden |

---

## 9 bis. Con JWT, ¿qué pasa cuando se quita un rol? (la duda que bloqueaba la entrega)

Con JWT el claim `rol` se congela al emitir el token. Si al `encargado` se le revoca el rol, su token seguiría
diciendo `ENCARGADO` hasta que venza: **15 minutos** en producción, **12 horas** en `qa`.

| Opción | Efecto | Se elige |
|---|---|---|
| A) Aceptar la ventana (15 min) | Simple; el ex-empleado puede seguir cobrando 15 min | ❌ |
| B) **Lista negra de `sid`** (decisión 194, ya construida) | Al revocar/ cambiar un rol se buscan las sesiones vivas de ese usuario y se meten en la lista negra → **efecto inmediato** | ✅ |
| C) Token de 1 minuto | Mata la ventana pero multiplica los refrescos | ❌ |

**B ya existe** (se construyó en 7b-2 para el logout inmediato):

```
RevocarRol.ejecutar(...)
  1. usuario_rol.estado = REVOCADO, hasta = ahora      (en la transacción)
  2. sesionesVivas = sesion WHERE usuario_id = ? AND revocada_en IS NULL
  3. por cada una: sesionesRevocadas.revocar(sid, ahora + vigenciaDelAcceso)
```

**Deuda:** la lista negra es en memoria; con más de una instancia hace falta **Redis** (ya anotada en 194).

---

## 10. Deudas que esta entrega **abre** (se anotan, no se esconden)

| Deuda | Cuándo se paga |
|---|---|
| `negocio_id` sin FK: se puede dar rol en un negocio inexistente | al existir el servicio `negocios` (7c) |
| El catálogo `permiso` pasa de tabla a `enum` | ya, en esta entrega (se sustituye el doc 39) |
| `rol_plantilla` y permisos extra/negados | 7b |
| La llave del dueño (`acceso`) y su auditoría | 7b |
| Los 4 endpoints no llevan paginación | cuando haya >100 roles por negocio |
| La lista negra que hace inmediata la revocación es **en memoria** | con la 2.ª instancia (Redis), igual que 194 |
| `puedeVender` se calcula por petición con una consulta a `usuario_rol` | si aparece como cuello de botella, caché por `sid` |

---

## 11. Cómo quedó (7a cerrada, decisión 200)

| Pieza | Dónde |
|---|---|
| Reglas 1–3 (identidad y permiso) | `domain/politica/ReglasDeAsignacionDeRoles` |
| Reglas 4–6 (activo, ámbito, duplicado) | `application/caso/AsignarRol` + `AsignacionDeRol.exigirAmbito`/`exigirQueNoChoqueCon` |
| Regla 7 + lista negra | `application/caso/RevocarRol` (una sola `Transaccion`) |
| Regla 8 (baja revoca roles) | `application/caso/DarDeBajaUsuario` |
| Sesiones vivas de una persona | puerto `application/port/salida/SesionesVivas` → `RepositorioSesionesVivasJpa` (`revocada_en IS NULL AND expira_en > ahora`) |
| Endpoints | `adapter/in/rest/RolControlador` (`/v1/usuarios/yo/roles`, `/v1/roles`, `/v1/roles/{id}`, `/v1/negocios/{negocioId}/roles`) |
| `puedeVender` | `PermisosPorRol.hayRolDeNegocioVigente` ← usado por `IniciarSesion`, `ServicioRefrescarSesion` y `ServicioConsultarPerfil` |

**Códigos HTTP nuevos:** `SIN_PERMISO_PARA_ASIGNAR` 403 · `SIN_PERMISO` 403 · `NO_PUEDES_ASIGNARTE_ESE_ROL` 409 ·
`ROL_YA_ASIGNADO` 409 · `USUARIO_NO_ENCONTRADO` 404 · `AMBITO_INVALIDO` 400 · `ROL_INVALIDO` 400.
