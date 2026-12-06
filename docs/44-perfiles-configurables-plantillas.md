# 44 — Perfiles configurables: plantillas, copias y ajustes por persona

> Planteamiento del dueño (05-12-2026): *"que sean configurables, porque si un negocio dice: quiero que mi
> empleado solo pueda hacer X cosas, o que haga X cosas más, ¿cómo lo haríamos? Deberían existir perfiles
> por default por negocio y por empleado de la plataforma, y que yo como dueño, si quiero que un empleado
> haga algo más, pueda **hacer una copia del perfil que tiene y anexarle más permisos**, pero que eso **no
> afecte el perfil de los demás**."*

---

## 1. La idea en una frase

Hay **plantillas de permisos** (perfiles default) y **asignaciones por persona**. Si alguien necesita algo
distinto, **no se toca la plantilla**: se le dejan **ajustes propios** a esa persona (o se crea una copia
de la plantilla para un grupo nuevo de gente).

## 2. Las tres formas de dar permisos (de más general a más particular)

| # | Forma | A quién afecta | Cuándo usarla |
|---|---|---|---|
| 1 | **Plantilla del sistema** (`rol_plantilla` con `es_sistema = true`) | A todos los que la tengan asignada | Los perfiles default que ya definimos |
| 2 | **Plantilla propia del negocio** (copia de una del sistema) | A todos los asignados a **esa copia** | "Aquí los cajeros también cobran" → se crea "Cajero El Elegante" y se asigna a 3 personas |
| 3 | **Ajuste individual** (`permisos_extra` / `permisos_negados` en la asignación) | **Solo a esa persona** | "Juan además edita precios, pero no cancela" |

```
permisos efectivos = (plantilla ∪ extras) − negados
                     ↑ filtrado siempre por el TECHO del que otorga
```

## 3. Los perfiles por default (los que vienen de fábrica)

### 3.1 Por **negocio**

> ⚠️ **Corrección del 05-12-2026: los repartidores son de la PLATAFORMA, no de un negocio.** El negocio
> no contrata ni administra repartidores; solo pide que se recoja su pedido. Por eso **no existe** el
> perfil "repartidor del negocio".

| Plantilla | Para quién | Acciones |
|---|---|---|
| **Dueño del negocio** | El que contrata el plan | Todas las del negocio (pedidos, catálogo, operación, clientes, personal, dinero) |
| **Encargado** | Quien abre y cierra | `pedido.*` + `producto.editar` + `articulo.stock` + `precio.editar` + `cliente.ver` |
| **Cajero / mostrador** | Quien atiende | `pedido.ver` · `pedido.preparar` · `pedido.cobrar` · `pedido.mostrador` |
| **Solo consulta** | Contador o familiar | `reporte.dinero` y `liquidacion.ver` (solo lectura) |

### 3.2 Por **plataforma**

| Plantilla | Para quién | Acciones |
|---|---|---|
| **Admin** | Tú y quien autorices | Todo, con **🔑** para datos sensibles |
| **Operador** | Soporte técnico de nodos | `nodo.ver` · `soporte.responder` · `acceso.canjear` |
| **Cobranza** | Quien persigue pagos | `reporte.dinero` · `negocio.suspender` (impago) · `acceso.orden_autoridad` |
| **Soporte** | Atención a usuarios | `soporte.responder` · `negocio.ver` (metadatos) |
| **Repartidor de plataforma** | Quien reparte para la plataforma | Las 5 de reparto |

### 3.3 Por **comprador**

| Plantilla | Acciones |
|---|---|
| **Cliente** | `perfil.editar` · `direccion.gestionar` · `pedido.crear` · `pedido.cancelar_propio` · `calificar` · `arco.ejercer` |

## 3 bis. REGLA DE ORO: lo que se personaliza **nunca** modifica lo compartido

Confirmado por el dueño el 05-12-2026: *"debemos poder configurar perfiles a nuestra manera, pero que no
vaya a modificar el perfil que se usa"*.

| Objeto | ¿Se puede editar? | Cómo se personaliza entonces |
|---|---|---|
| **Plantilla del sistema** (`es_sistema = true`) | ❌ **Nunca**. Es de solo lectura para todos los negocios | Se **duplica** y se edita la copia |
| **Plantilla del negocio** (copia) | ✅ Solo la edita el dueño de **ese** negocio | Afecta solo a quien la tenga asignada |
| **Asignación de una persona** | ✅ Extras y negados solo para esa persona | No toca la plantilla ni a los demás |

**Si el sistema actualiza una plantilla de fábrica** (por ejemplo, mañana agrega una acción nueva), las
**copias del negocio NO se actualizan solas**: se marcan como "hay una versión nueva disponible" y el dueño
decide si la adopta (y entonces ve qué cambia antes de aceptar).

## 4. Ejemplo real: "Juan debe poder editar precios, pero no cobrar"

```
1. El dueño entra a  Mi negocio → Personal → Juan
2. Ve que Juan tiene la plantilla  Cajero  (heredada)
3. Marca dos ajustes SOLO para Juan:
      ☑ permiso extra:  precio.editar
      ☒ permiso negado: pedido.cobrar
4. Guarda. El sistema recalcula los permisos de Juan, no de los demás.
```

| Persona | Plantilla | Extras | Negados | **Efectivo** |
|---|---|---|---|---|
| Juan | Cajero | `precio.editar` | `pedido.cobrar` | ver · preparar · mostrador · **precio.editar** |
| María | Cajero | — | — | ver · preparar · **cobrar** · mostrador |
| Luis | Cajero | — | — | ver · preparar · **cobrar** · mostrador |

**María y Luis no se enteran.** La plantilla "Cajero" sigue igual.

## 5. Ejemplo real: "mis 3 cajeros del turnado de la tarde también cancelan"

Eso **no** es un ajuste individual: es una **copia de plantilla**.

```
1. El dueño va a  Personal → Perfiles → "Cajero" → Duplicar
2. La copia se llama "Cajero de tarde" (suya, no del sistema)
3. Le agrega  pedido.cancelar
4. Asigna "Cajero de tarde" a esas 3 personas
```

A partir de ahí, si cambia "Cajero de tarde", cambia para esas 3 — y "Cajero" (la del sistema) no se toca.

## 6. El modelo de datos

```
rol_plantilla (
  id, codigo, nombre, ambito (NEGOCIO|PLATAFORMA|CLIENTE|REPARTO),
  es_sistema (bool), negocio_id (NULL si es del sistema),
  creado_de (id de la plantilla que se copió, NULL si nació así),
  activa, creado_por, creado_en, actualizado_en
)

rol_plantilla_accion (
  plantilla_id, accion          -- catálogo de 40 (doc 43 §6)
)

usuario_rol (
  id, usuario_id, plantilla_id, negocio_id (NULL en plataforma),
  permisos_extra   text[],      -- acciones que se suman SOLO a esta persona
  permisos_negados text[],      -- acciones que se quitan SOLO a esta persona
  motivo,                       -- por qué se le dio (obligatorio si hay extras)
  desde, hasta,                 -- hasta = NULL si es permanente
  otorgado_por, creado_en
)
```

## 7. Reglas (las que evitan que esto se vuelva un caos)

| # | Regla | Por qué |
|---|---|---|
| 1 | **Nadie da lo que no tiene** (techo del otorgante) | Un encargado no puede crear un permiso mayor al suyo |
| 2 | **Un negocio nunca toca acciones de plataforma** (`plataforma.*`, `nodo.*`, `auditoria.ver`) | El techo de negocio está en el doc 43 §3 |
| 3 | **La plantilla `admin` no se puede copiar ni editar** | Si se pudiera, cualquiera se haría admin |
| 4 | **Todo ajuste individual lleva motivo** | "Por qué Juan tiene esto" tiene respuesta |
| 5 | **Todo cambio queda en auditoría**: quién, a quién, qué se agregó/quitó, cuándo | Control y reversibilidad |
| 6 | **Los ajustes pueden ser temporales** (`hasta`) | "Solo este fin de semana" y se quita solo |
| 7 | **Quitar un permiso gana sobre agregarlo** | Si una acción está en extras y en negados, **manda negados** |
| 8 | **Al cambiar de plantilla se pierden los ajustes** | Se avisa antes: "Juan tiene 2 ajustes propios, ¿los conservo?" |
| 9 | **El cliente no tiene plantillas personalizables** | Su rol es único y cerrado |
| 9 bis | **El dueño administra a su personal, pero NO ve sus datos sensibles** | Puede ver nombre, rol, permisos, estado y último acceso; **no** correo personal, compras como cliente, INE, sesiones ni calificación interna |
| 9 ter | **Los repartidores no pertenecen a ningún negocio** | Son de la plataforma; el negocio nunca los administra |
| 10 | **Los permisos se calculan en el servidor en cada petición** (no en el token) | Si se revoca, el efecto es inmediato (≤ 1 h por el token, 0 en la API) |

## 8. Cómo se ve la pantalla (para el negocio)

```
Mi negocio → Personal → Juan Pérez
─────────────────────────────────────────────────────────
Perfil base:  [ Cajero ▾ ]        (heredado del sistema)

Acciones                                Heredado   Solo Juan
pedido.ver                                  ☑           —
pedido.preparar                             ☑           —
pedido.cobrar                               ☑           ☒  ← quitado
pedido.mostrador                            ☑           —
precio.editar                               ☐           ☑  ← agregado
reporte.dinero                        (no disponible para tu nivel)

Motivo de los ajustes: [ turnado de la tarde________________ ]
                                     [ Guardar solo para Juan ]
─────────────────────────────────────────────────────────
```

- **Gris** = el techo del negocio no permite darla (no se puede marcar).
- **"Solo Juan"** es lo que no afecta a nadie más.
- Si el dueño quiere que aplique a varios: botón **"Duplicar perfil"** y asignarlo al grupo.

## 9. Lo que hay que confirmar contigo

| # | Pregunta | Mi propuesta |
|---|---|---|
| 1 | ¿Los perfiles default del §3 son los correctos para negocio y plataforma? | Ahora son **4 + 5 + 1** (se quitó "repartidor del negocio") |
| 2 | ¿Los ajustes individuales pueden **quitar** permisos, no solo agregar? | Sí (regla 7) |
| 3 | ¿Un ajuste puede ser **temporal** (con fecha de fin)? | Sí |
| 4 | ¿El negocio puede **crear sus propias plantillas** duplicando una del sistema? | Sí, y solo él las ve |
| 5 | ¿Cuántas plantillas propias puede crear un negocio? | Hasta **5** |

**Estado: 🟡 ABIERTO** — espera confirmación del §9.

---

## 10. Las 4 formas de personalizar (resumen para el dueño del negocio)

| Quiero que… | Cómo se hace | ¿A quién afecta? |
|---|---|---|
| Mi cajero **también** cobre | Ajuste **individual**: marcar `pedido.cobrar` en "Solo Juan" | Solo Juan |
| Mis **3 cajeros de la tarde** cancelen | **Duplicar** la plantilla Cajero → "Cajero tarde" + `pedido.cancelar` | A esos 3 |
| Toda la plantilla **Cajero** del sistema tenga otra cosa | **No se puede**: es del sistema. Se duplica y se personaliza la copia | A los que yo asigne |
| Solo por **este fin de semana** | Ajuste individual **con fecha de fin** (`hasta`) | Solo esa persona y se quita solo |

**Nada de esto toca lo que usan otros negocios ni otros empleados.** Cada negocio vive en su propia copia.

**Estado: ✅ CERRADO** (visto bueno final pendiente).
