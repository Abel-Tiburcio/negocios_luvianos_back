# 51 — Cómo se decide el rol: recorrido del usuario paso a paso

> Pregunta del dueño (05-12-2026): *"sigo sin entender cómo una persona entra, se registra y solo da los
> datos normales… luego ¿quién va a decidir que es dueño, comprador, repartidor? ¿Cómo vamos a saberlo, o
> cómo el cliente va a saber?"*
>
> **Respuesta corta:** nadie decide por él y nosotros no lo adivinamos. **Todos entran como compradores**,
> y cuando alguien quiere vender o repartir **lo pide desde la app**; tú lo revisas y lo apruebas. El menú
> de cada quien se arma solo con lo que ya tiene aprobado.

---

## 1. El recorrido completo (una sola app)

```
                    ┌──────────────────────────┐
   Abre la app ───► │  Pantalla de entrada     │
                    │  [Entrar] [Crear cuenta] │
                    └────────────┬─────────────┘
                                 │
                    ┌────────────▼─────────────┐
                    │  CREAR CUENTA            │   ← 4 datos, nada más
                    │  nombre, apellidos,      │
                    │  teléfono, correo, clave │
                    └────────────┬─────────────┘
                                 │
                    ┌────────────▼─────────────┐
                    │  Verifica correo y       │
                    │  teléfono (códigos)      │
                    └────────────┬─────────────┘
                                 │
                    ┌────────────▼─────────────────────┐
                    │  "¿QUÉ QUIERES HACER?"           │   ← aquí se decide
                    │  ┌────────┐ ┌────────┐ ┌───────┐ │
                    │  │Comprar │ │ Vender │ │Repartir││
                    │  └────────┘ └────────┘ └───────┘ │
                    └──────┬──────────┬───────────┬────┘
                           │          │           │
                    (automático)  (solicitud)  (solicitud)
                           │          │           │
                    ┌──────▼───┐ ┌────▼─────┐ ┌───▼──────┐
                    │ Catálogo │ │ 3 pasos  │ │ INE +    │
                    │ + mis    │ │ del nego-│ │ licencia │
                    │ pedidos  │ │ cio      │ │ + vehículo│
                    └──────────┘ └────┬─────┘ └───┬──────┘
                                      │           │
                                 ┌────▼───────────▼────┐
                                 │  Solicitud PENDIENTE│
                                 │  (tú la revisas)    │
                                 └────┬───────────┬────┘
                                 aprobada      rechazada (con motivo)
                                      │           │
                            aparece "Mi negocio"  puede corregir
                            o "Repartir"          y reenviar
```

---

## 2. Paso por paso, con quién decide cada cosa

| # | Paso | Quién decide | Qué ve la persona |
|---|---|---|---|
| 1 | Abre la app | — | Catálogo público (puede ver sin cuenta) |
| 2 | Pulsa **Crear cuenta** | La persona | Formulario de 4 datos |
| 3 | Verifica correo y teléfono | La persona (con los códigos) | "Cuenta activa" |
| 4 | Entra por primera vez | — | Pantalla **"¿Qué quieres hacer?"** con 3 tarjetas |
| 5a | Elige **Comprar** | **Nadie más**: es automático | Catálogo completo, sus pedidos, sus datos |
| 5b | Elige **Vender** | La persona pide; **tú apruebas** | Formulario de 3 pasos → "Solicitud enviada" |
| 5c | Elige **Repartir** | La persona pide; **tú apruebas** | Formulario de datos y vehículo → "Solicitud enviada" |
| 6 | Tú revisas la solicitud | **Tú** (admin) | Ella ve "En revisión" y, si se rechaza, **el motivo** |
| 7 | Al aprobar | Tú | Le aparece **"Mi negocio"** o **"Repartir"** en el selector |

**Nadie "es" algo porque se registró.** Es comprador desde el minuto 1; vendedor y repartidor **cuando se
lo apruebas**.

---

## 3. "¿Y cómo va a saber el cliente qué puede hacer?"

Al entrar, la app **le muestra solo lo que puede hacer**. No hay que explicarle nada:

| Si la persona… | Al entrar ve | En el selector aparecen |
|---|---|---|
| Solo se registró | Catálogo | **Comprar** · y los botones *"Quiero vender"* / *"Quiero repartir"* |
| Pidió vender (en revisión) | Catálogo + aviso *"tu solicitud está en revisión"* | Comprar |
| Es dueño aprobado | Pantalla "¿Qué quieres hacer?" | **Comprar** · **Mi negocio** |
| Es dueño de 2 negocios | Igual, con selector de negocio | Comprar · Mi negocio (elige cuál) |
| Es repartidor aprobado | Sus entregas | **Comprar** · **Repartir** |
| Es dueño **y** repartidor | Las tres tarjetas | Comprar · Mi negocio · Repartir |

---

## 4. Por dentro: cómo el sistema sabe quién es quién

No se guarda "tipo de usuario" en ningún lado. Se guardan **roles**, y una persona puede tener varios:

```
usuario (la persona: nombre, teléfono, correo…)
   └── usuario_rol  (qué es y en qué ámbito)
         · rol = CLIENTE      · negocio_id = NULL   ← al registrarse
         · rol = DUENO        · negocio_id = "el-elegante"  ← al aprobar su negocio
         · rol = EMPLEADO     · negocio_id = "el-elegante"  ← cuando el dueño lo invita
         · rol = REPARTIDOR   · negocio_id = NULL   ← al aprobarle el reparto
```

**El menú y las pantallas se dibujan con esos roles.** Si no tiene el rol, la pantalla no aparece (y la API
también responde 403, no solo se esconde el botón).

---

## 5. Casos que seguro van a pasar (y cómo se resuelven)

| Situación | Qué pasa |
|---|---|
| Se registró para comprar y **meses después quiere vender** | Entra a "Quiero vender" cuando quiera; no crea otra cuenta |
| **Quiere ser repartidor y vender** | Puede: son dos solicitudes distintas y dos roles |
| El dueño lo **rechaza** | Ve el motivo y puede corregir y reenviar (no se borra nada) |
| El negocio lo atiende **un empleado** | El empleado **no se registra como empleado**: el dueño lo **invita** por correo o teléfono; el invitado acepta y queda ligado a ese negocio |
| Un empleado **se va** | El dueño le **revoca** el rol; su cuenta sigue existiendo como comprador |
| Un repartidor **deja de repartir** | Se le revoca el rol; sigue pudiendo comprar |
| Alguien entra **sin cuenta** | Puede ver el catálogo y llenar el carrito, pero **al pagar debe crear cuenta** (decisión 51) |

---

## 6. Pantalla "¿Qué quieres hacer?" (el dibujo)

```
┌──────────────────────────────────────────────────────────┐
│  Hola, Juan 👋                                           │
│                                                          │
│  ¿Qué quieres hacer hoy?                                 │
│                                                          │
│  ┌──────────────┐  ┌──────────────┐  ┌──────────────┐    │
│  │  🛒 Comprar  │  │ 🏪 Vender    │  │ 🛵 Repartir  │    │
│  │              │  │              │  │              │    │
│  │ Busca y pide │  │ Publica tus  │  │ Lleva pedidos│    │
│  │ a domicilio  │  │ productos    │  │ y gana       │    │
│  └──────────────┘  └──────────────┘  └──────────────┘    │
│                                                          │
│  (solo aparecen las tarjetas de lo que ya tienes         │
│   aprobado; las demás se ofrecen como solicitud)         │
└──────────────────────────────────────────────────────────┘
```

---

## 8. Tres guiones completos (pantalla por pantalla)

### 8.1 Un comprador cualquiera (María)

```
1. Entra a rutaluvianos.com             → ve el catálogo SIN cuenta (puede curiosear)
2. Pulsa "Crear cuenta"                → nombre, apellidos, teléfono, correo, contraseña
3. Recibe liga en el correo            → la abre → correo verificado
4. Recibe SMS con código               → lo escribe → teléfono verificado
5. Entra por primera vez               → pantalla "¿Qué quieres hacer?"
6. Pulsa "Comprar"                     → listo. Busca, pide, paga.
```

**En ningún momento se le pregunta "¿eres cliente o negocio?"** La app solo le ofrece las tarjetas.

Si algún día quiere vender, toca **"Quiero vender"** y sigue el guion 8.2 (sin crear otra cuenta).

---

### 8.2 El dueño de la plataforma como **dueño de su negocio** (Abel)

Elegiste la opción **B: cuenta aparte** para el negocio. Se hace así, en dos ratos:

```
PRIMERA PARTE — con tu cuenta de NEGOCIO (segundo celular)

1. Entra a rutaluvianos.com → "Crear cuenta"
      correo:     minegocio@…        (distinto al del admin)
      teléfono:   tu segundo celular (porque un teléfono = una cuenta)
      nombre y apellidos tuyos
2. Verifica correo y teléfono
3. Entra → pantalla "¿Qué quieres hacer?" → pulsa "Vender"
4. Paso 1 de 3:  nombre comercial, giro/categorías, teléfono del local
5. Paso 2 de 3:  domicilio del local en el mapa, horario, zonas de entrega
6. Paso 3 de 3:  elegir plan (Básico $170, o Gratis para probar)
7. "Enviar solicitud" → queda PENDIENTE
      (la CLABE se pide después, antes del primer pago)

SEGUNDA PARTE — con tu cuenta de ADMIN

8. Entra a admin.rutaluvianos.com (2 pasos)
9. "Solicitudes de negocio" → aparece tu negocio → revisas → APROBAR
10. Vuelves a la cuenta de negocio → ahora ves "Mi negocio" en el selector
11. Subes productos y ya puedes recibir pedidos
```

> **Por qué tantos pasos si eres el dueño:** porque tu negocio tiene que comportarse **igual que cualquier
> otro inquilino**. Si te saltas la aprobación, el día que falle en un negocio real no vas a saber por qué.

---

### 8.3 Un repartidor (Pedro)

```
1. Entra a rutaluvianos.com → "Crear cuenta" (correo y celular propios)
2. Verifica correo y teléfono
3. Pantalla "¿Qué quieres hacer?" → pulsa "Repartir"
4. Llena: INE, licencia de conducir, tipo de vehículo, placas, capacidad (kg),
   CLABE para su pago, contacto de emergencia, foto del vehículo (opcional)
5. "Enviar solicitud" → queda PENDIENTE
6. Tú (admin) la revisas → APROBAR
7. Le aparece "Repartir" en el selector y empieza a recibir entregas asignadas
```

---

### 8.4 Tabla de "quién hace qué" en esos guiones

| Paso | Lo hace |
|---|---|
| Registrarse | La persona |
| Verificar correo y teléfono | La persona |
| **Decidir qué quiere hacer** | **La persona** (eliges tarjeta) |
| Llenar los datos del negocio o del reparto | La persona |
| **Aprobar negocio o repartidor** | **Tú (admin)** |
| Invitar empleados | **El dueño del negocio** |
| Revocar accesos | El dueño del negocio o tú |

## 7. Lo que esto deja claro

| Duda | Respuesta |
|---|---|
| ¿Quién decide si soy dueño? | **Tú**, después de que la persona lo pida desde la app |
| ¿Quién decide si soy repartidor? | **Tú** |
| ¿Quién decide si soy comprador? | **Nadie**: es automático al registrarse |
| ¿Quién decide si soy empleado de un negocio? | **El dueño de ese negocio**, invitándolo |
| ¿El cliente tiene que entender roles? | **No**: solo ve las tarjetas de lo que puede hacer |
| ¿Puedo ser varias cosas? | **Sí**, con una sola cuenta y un selector de modo |

**Estado: ✅ CERRADO** (visto bueno final pendiente).
