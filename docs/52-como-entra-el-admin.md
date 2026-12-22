# 52 — Cómo entra el dueño de la plataforma (admin) y cómo se crea el primer admin

> Pregunta del dueño (05-12-2026): *"como yo seré el dueño, ¿cómo le vamos a hacer para usarla como dueño?
> ¿Me tengo que registrar?"*
>
> **Respuesta corta:** **no** te registras como cualquier persona. El admin **no tiene registro público**:
> se crea **una sola vez** con un comando en el servidor, y de ahí en adelante tú creas a los demás desde
> el panel. Y para entrar usas **otra dirección** (`admin.`) con **2 pasos obligatorio**.

---

## 1. Las tres reglas del admin

| # | Regla | Por qué |
|---|---|---|
| 1 | **No existe registro público de admin** | Si existiera, cualquiera podría intentar hacerse admin |
| 2 | El **primer** admin se crea con un **comando en el servidor**, una sola vez | No depende del panel (que todavía no tiene admin) |
| 3 | Todo admin entra por `admin.rutaluvianos.com` con **2 pasos obligatorio** | Es la cuenta con más poder; no puede quedar con una sola contraseña |

---

## 2. Cómo se crea el primer admin (una sola vez, el día del despliegue)

```
1. Se instala el sistema (todavía sin usuarios).
2. El dueño (tú) entra al servidor por Tailscale.
3. Ejecuta:   ./infra/scripts/crear-admin.sh
4. El script pregunta:  correo · nombre · apellidos · teléfono
5. Genera una contraseña temporal y la muestra UNA sola vez.
6. La cuenta queda con:
      · rol  = ADMIN (plataforma)
      · estado = ACTIVO
      · requiere2FA = true
7. En su primer inicio de sesión, el sistema OBLIGA a:
      · cambiar la contraseña
      · escanear el QR del autenticador (2 pasos)
      · guardar 8 códigos de recuperación
8. Todo queda en `auditoria`: "se creó el primer admin".
```

**El script se niega a correr si ya existe un admin.** Así nadie crea un segundo "primer admin" por error.

> **Estado (22-12-2026):** el script existe: `infra/scripts/crear-admin.sh` (guía en `infra/README.md`). Con el único admin REVOCADO permite crear otro; la contraseña temporal aún no se obliga a cambiar (falta el endpoint de cambiar contraseña): ver `docs/83` §9.

---

## 3. Cómo entras tú a usarla (tres contextos, una sola persona)

Como una persona puede tener varios roles, tú tendrás **una cuenta** con tres roles, pero **cada contexto
abre cosas distintas**:

| Contexto | Cómo entras | Qué ves | Qué NO ves |
|---|---|---|---|
| **Admin** | `admin.rutaluvianos.com` + 2 pasos | Nodos, negocios, planes, auditoría, accesos, precios | El contenido de un negocio **sin código del dueño** |
| **Mi negocio** | `rutaluvianos.com` → modo *Mi negocio* | **Tu** tienda: pedidos, catálogo, dinero (2 números) | Nada de plataforma: ni otros negocios, ni márgenes |
| **Comprar** | `rutaluvianos.com` → modo *Comprar* | Catálogo como cualquier cliente | Nada de admin ni de tu negocio |

**Regla:** los contextos **no se suman**. Estar en modo admin **no** te da acceso a datos sensibles de un
negocio, y estar en modo "Mi negocio" **no** te deja ver otros negocios.

---

## 4. Y tu propio negocio (el del dueño de la plataforma)

Tienes dos caminos, y los dos son válidos:

| Opción | Cómo se hace | Nota |
|---|---|---|
| **A. Usar tu misma cuenta** | Con tu cuenta (que ya es admin), pulsas *"Quiero vender"* y llenas los 3 pasos | Tu solicitud queda **auto-aprobada** por ser admin, pero **se registra como autoaprobación** en la auditoría |
| **B. Crear una cuenta aparte** | Registras otro correo (por ejemplo `minegocio@…`) como cualquier negocio y **tú la apruebas** | Más ordenado: separa tu vida personal de la del negocio |

### Mi recomendación: **B (cuenta aparte)** — con una condición

**Recomiendo B**, por cuatro razones concretas:

| Razón | Por qué importa |
|---|---|
| 1. Tu negocio es un **inquilino** como cualquier otro | Si se prueba con el mismo perfil que el admin, deja de verse como un cliente real y el **aislamiento no se prueba de verdad** |
| 2. Algún día lo atenderá **otra persona** (encargado) | No puedes darle el acceso de **admin de la plataforma** a quien atiende el mostrador |
| 3. La cuenta de admin es la más sensible | Debe usarse **solo** para la plataforma, no para vender tortillas… digo, refrescos |
| 4. La auditoría queda limpia | No aparece "el admin aprobó su propio negocio" |

**La condición:** como **un teléfono = una cuenta** (decisión 100), la cuenta del negocio necesita **su
propio número**. Opciones:

| Si… | Entonces |
|---|---|
| Tienes un **segundo número** (o el del local, o uno de prepago) | Usa **B** desde el día 1 |
| Solo tienes **un número** | Empieza con **A** (autoaprobación auditada) y separa cuando tengas el segundo número |

> **Detalle pendiente que anoto aquí:** `[POR DEFINIR]` si para cuentas de negocio el teléfono obligatorio
> puede ser **el teléfono del local** (fijo o del dueño) en vez de un celular personal. Es lo lógico, pero
> hay que decidirlo antes de escribir el registro.

---

## 5. Cómo creas a tu equipo de plataforma

```
Admin → Personal de plataforma → "Invitar"
   · correo
   · rol: operador | soporte | cobranza
   · acciones concretas (si quieres ajustar)
        ↓
Le llega una invitación por correo
        ↓
Acepta, define su contraseña y **activa 2 pasos**
        ↓
Entra por admin.rutaluvianos.com y solo ve lo de su rol
```

| Rol que le des | Podrá | No podrá |
|---|---|---|
| `operador` | Ver nodos, logs, canjear código, reiniciar servicios | Dinero, planes, datos personales |
| `soporte` | Atender reclamos, ver un pedido **con código** | Dinero, nodos, configuración |
| `cobranza` | Facturas, suscripciones, suspender por impago | Pedidos, clientes, configuración |

---

## 6. Recuperación si pierdes el acceso de admin

| Situación | Qué se hace |
|---|---|
| Olvidaste la contraseña | Recuperación normal por correo + 2 pasos |
| Perdiste el teléfono del autenticador | **Códigos de recuperación** (8, guardados fuera del teléfono) |
| Perdiste códigos y teléfono | **Comando en el servidor**: `./infra/scripts/recuperar-admin.sh` con acceso por Tailscale; queda auditado y avisa por correo |
| Se comprometió la cuenta | `emergency.sh` (nivel 5: aislar), rotar contraseña y 2 pasos, revisar auditoría |

**Ninguna de estas rutas funciona desde internet**: todas exigen acceso al servidor por Tailscale.

---

## 7. Checklist para el día que se cree el primer admin

- [ ] El servidor ya tiene HTTPS y el dominio apuntando
- [ ] Existe `infra/scripts/crear-admin.sh` y se probó en QA
- [ ] El correo del admin es **uno real y tuyo** (no un correo temporal)
- [ ] Tienes la app de autenticador lista en el teléfono
- [ ] Guardaste los 8 códigos de recuperación **fuera del teléfono**
- [ ] Se verificó que `POST /registro` **no** permite crear admin
- [ ] Quedó registrado en la auditoría el alta del primer admin

## 8. Lo que hay que confirmar

| # | Pregunta | Mi propuesta |
|---|---|---|
| 1 | ¿Tu admin usa la **misma cuenta** que tu negocio o una aparte? | La misma al inicio, con autoaprobación auditada |
| 2 | ¿Cuántos admins puede haber? | Sin límite, pero **todos con 2 pasos** |
| 3 | ¿Un admin puede quitarse a sí mismo el rol? | No: lo quita otro admin |
| 4 | ¿El nombre del correo del admin se publica en algún lado? | **Nunca** |

**Estado: ✅ CERRADO** (visto bueno final pendiente).
