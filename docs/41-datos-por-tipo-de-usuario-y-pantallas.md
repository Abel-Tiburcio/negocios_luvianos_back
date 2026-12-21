# 41 — Qué datos pide cada tipo de usuario y cómo se piden en pantalla

> Pedido del dueño (04-12-2026): *"¿qué datos le vamos a poder pedir a cada usuario? Por eso primero
> necesito el documento… no sé si en el front falta la interfaz del usuario para el login, por ejemplo,
> pero ¿cómo le vamos a hacer? Es que a cada usuario le vamos a pedir cosas diferentes, ¿no?"*
>
> **Respuesta corta:** sí, a cada rol se le piden cosas distintas — pero **no al registrarse**. Se pide
> una **cuenta base** (igual para todos) y después, **solo si la persona pide ese rol**, se le piden los
> datos de ese rol. Así una sola app sirve para todos.

---

## 1. La regla que resuelve el problema

```
PASO 1 (una vez, para todos):   cuenta base  →  4 datos
PASO 2 (opcional, por rol):     solicitud de negocio / de repartidor  →  datos de ese rol
PASO 3 (cuando toca):           datos del pedido (dirección) o del vehículo
```

| Capa | Qué es | Cuándo se pide | Se puede usar la cuenta sin esto |
|---|---|---|---|
| **Cuenta base** | Nombre, teléfono, correo, contraseña | Al registrarse | No: sin esto no hay cuenta |
| **Rol** | Comprador (automático), negocio, repartidor | Cuando la persona lo **solicita** | Sí: sigue comprando normal |
| **Datos de operación** | Dirección de entrega, vehículo, horarios | Al usar esa función | Sí |

**Por qué así:** si al registrarse pidiéramos INE, licencia y RFC, nadie se registra para comprar un
refresco. Y si no los pidiéramos nunca, cualquiera podría vender o repartir sin verificación.

## 2. Datos por tipo de usuario (la tabla que necesitas)

### 2.1 Comprador (cliente)

| Dato | ¿Obligatorio? | Cuándo se pide | Quién lo verifica | Dónde se guarda |
|---|---|---|---|---|
| Nombre **y apellidos** | ✅ | Registro | — | `identidad.usuario` |
| Teléfono (+52, confirmado por SMS) | ✅ | Registro | Código SMS | `identidad.usuario` |
| Correo (verificado) | ✅ | Registro | Liga por correo | `identidad.usuario` |
| Contraseña (mín. 10) o código por correo | ✅ | Registro | — | `identidad.usuario` (hash) |
| Aceptar términos y privacidad | ✅ | Registro | — | `identidad.consentimiento` |
| **Dirección de entrega** | ✅ (al comprar) | En el primer pedido | El negocio/repartidor | `identidad.direccion` |
| Referencias de la casa ("entre calles", "fachada azul") | Recomendado | Al comprar | — | `identidad.direccion` |
| Foto de fachada | Opcional (da descuento) | Al comprar | — | `identidad.direccion` |
| Fecha de nacimiento | Solo en categorías restringidas | Al comprar alcohol/tabaco | — | `identidad.usuario` |
| **INE / CURP / RFC** | ❌ **Nunca** | — | — | — |
| Datos de tarjeta | ❌ **Nunca** (los tiene la pasarela) | — | — | — |

### 2.2 Negocio (dueño)

Se piden **después** de pulsar "Quiero vender", y **tú los apruebas** antes de que aparezca en el catálogo.

| Dato | ¿Obligatorio? | Para qué | Quién lo verifica | Dónde se guarda |
|---|---|---|---|---|
| Nombre comercial | ✅ | Se muestra al cliente | — | `catalogo.negocio` (o `negocio`) |
| Nombre del dueño y apellidos | ✅ | Contrato y factura | — | `identidad.usuario` |
| **Domicilio del local** (calle, número, colonia, CP, coordenadas) | ✅ | Punto de recolección y mapa | Tú | `negocio.sucursal` |
| Teléfono del local | ✅ | Contacto de pedidos | — | `negocio.sucursal` |
| **Horario de atención** | ✅ | Saber cuándo hay pedidos | — | `negocio.horario` |
| **Zonas a las que entrega / desde dónde** | ✅ | Cotizar envío | — | `envios.zona_negocio` |
| Categorías que vende | ✅ | Clasificación | — | `catalogo.negocio_categoria` |
| Logo / foto de fachada | Recomendado | Confianza | — | MinIO |
| **INE del dueño + CURP** | ⏳ **Pospuesto** (decisión P1) | Verificar identidad | Tú (manual) | `identidad.verificacion_identidad` (solo resultado) |
| **RFC + constancia fiscal** | ⏳ Solo si va a facturar | CFDI | Tú / contador | `pagos.datos_fiscales` |
| Cuenta bancaria (CLABE) para liquidación | ✅ **obligatoria antes del primer pago** (no para aprobar) | Depositarle sus ventas | Tú | `pagos.cuenta_bancaria` (cifrada) |
| Plan contratado | ✅ | Límites y cobro | — | `pagos.suscripcion` |
| Contrato de intermediación aceptado | ✅ | Legal | — | `identidad.consentimiento` |

### 2.3 Empleado de negocio (no es dueño)

| Dato | ¿Obligatorio? | Quién lo crea |
|---|---|---|
| Nombre y **correo** | ✅ | **El dueño del negocio** lo invita; al empleado le llega un enlace y **él define su contraseña** (decisión 218) |
| Rol y permisos (con techo: sin dinero ni permisos de plataforma) | ✅ | El dueño |
| Contraseña | ✅ (la define al aceptar) | El empleado |

### 2.4 Repartidor

| Dato | ¿Obligatorio? | Para qué | Quién lo verifica | Dónde se guarda |
|---|---|---|---|---|
| Nombre completo | ✅ | Hoja de ruta | — | `identidad.usuario` |
| Teléfono (SMS) y correo | ✅ | Contacto | Código | `identidad.usuario` |
| **INE** (número + resultado) | ✅ | Confianza y trazabilidad | **Tú** (manual en MVP) | `identidad.verificacion_identidad` |
| **Licencia de conducir vigente** | ✅ | Legal para moto/auto | Tú | `envios.vehiculo` (resultado) |
| **Vehículo**: tipo, placas, capacidad (kg) | ✅ | Cotizar y no sobrecargar | Tú | `envios.vehiculo` |
| Foto del vehículo | Recomendado (**no obligatorio** en el MVP) | Identificación | Tú | MinIO |
| **CLABE** para su pago | ✅ | Pagarle sus viajes | Tú | `pagos.cuenta_bancaria` |
| Contacto de emergencia | Recomendado | Seguridad | — | `identidad.usuario` |
| Carta responsiva firmada | ⏳ Pendiente con abogado | Daños | — | `identidad.consentimiento` |

### 2.5 Transportista de fletes (fase 2)

Los mismos datos que el repartidor, más: **capacidad del vehículo (kg/volumen)**, tipo (auto,
camioneta, camión), y `[VERIFICAR]` póliza de seguro para cargas grandes.

### 2.6 Admin (tú y quien tú autorices)

| Dato | ¿Obligatorio? | Quién lo crea |
|---|---|---|
| Nombre y correo | ✅ | **Solo tú**, desde el panel (no hay registro público) |
| Contraseña + **2 pasos** | ✅ **Obligatorio siempre** | Al crearlo |
| Nivel de permiso (soporte / dinero / plataforma) | ✅ | Tú |

## 3. Las pantallas del front (las que faltaban en el mapa)

Estas son las pantallas del **servicio de identidad**. Son las mismas para todos los roles; cambian los
campos según lo que la persona esté haciendo.

### 3.1 Pantallas públicas (sin sesión)

| # | Pantalla | Qué muestra | Qué datos pide |
|---|---|---|---|
| P1 | **Entrar** | Correo + contraseña · "¿olvidaste tu contraseña?" *(decisiones 205 y 207: en el MVP solo correo; entrar con teléfono o con código queda para después)* | Correo + contraseña |
| P2 | **Crear cuenta** | Formulario corto | Nombre, teléfono, correo, contraseña |
| P3 | **Verificar correo** | "Te mandamos un código de 6 dígitos" + botón reenviar *(decisión 210)* | Código |
| P4 | **Verificar teléfono** | 6 casillas para el código SMS | Código |
| P5 | **Recuperar contraseña** | Correo o teléfono | Identificador |
| P6 | **Aceptar términos** | Resumen + versión + enlace al documento completo | Aceptar (se guarda versión, fecha, IP) |

### 3.2 Pantallas con sesión

| # | Pantalla | Qué muestra | Para qué rol |
|---|---|---|---|
| S1 | **¿Qué quieres hacer?** | 3 tarjetas: Comprar · Vender · Repartir (solo las que aplican) | Todos |
| S2 | **Mi cuenta** | Nombre, teléfono, correo, contraseña, direcciones | Todos |
| S3 | **Seguridad** | Sesiones abiertas, "cerrar en todos los dispositivos", 2 pasos (opcional) | Todos |
| S4 | **Mis direcciones** | Lista, cuál es la principal, foto de fachada | Comprador |
| S5 | **Quiero vender — paso 1** | Datos del negocio (nombre, giro, categorías) | Solicitud de negocio |
| S6 | **Quiero vender — paso 2** | Domicilio del local en el mapa, horario, zonas | Solicitud de negocio |
| S7 | **Quiero vender — paso 3** | Plan a contratar. La **CLABE** se pide después, la primera vez que se le vaya a depositar | Solicitud de negocio |
| S8 | **Solicitud enviada** | "Estamos revisando tus datos" + qué falta | Negocio pendiente |
| S9 | **Quiero repartir** | INE, licencia, vehículo, CLABE | Solicitud de repartidor |
| S10 | **Mi estado de verificación** | Aprobado / pendiente / rechazado con motivo | Negocio y repartidor |
| S11 | **Dar de baja mi cuenta** | Motivo + advertencia de qué se borra y qué se conserva (legal) | Todos |
| S12 | **Mis datos (ARCO)** | Descargar mis datos, corregirlos, oponerme | Todos |

### 3.3 Cómo se ve la más importante (P2 — crear cuenta)

```
┌──────────────────────────────────────┐
│  Crear cuenta                        │
│                                      │
│  Nombre        [________________]    │
│  Apellidos     [________________]    │
│  Teléfono      [__ __ __ __ __ __]   │  ← obligatorio; se confirma al final (decisión 206)
│  Correo        [________________]    │  ← obligatorio, se confirma por código
│  Contraseña    [________________] 👁 │  ← mínimo 10
│                                      │
│  ☐ Acepto los términos y el aviso    │
│    de privacidad (ver)               │
│                                      │
│         [ Crear mi cuenta ]          │
│                                      │
│  ¿Solo quieres ver? Puedes entrar    │
│  con tu teléfono y un código.        │
└──────────────────────────────────────┘
```

**Nada de negocio, INE, licencia ni RFC en esta pantalla.** Eso viene después, y solo si lo pide.

## 4. Cómo lo maneja el sistema por dentro

| Regla | Detalle |
|---|---|
| Un solo formulario de registro | El mismo endpoint para todos: `POST /registro` |
| El rol **no** se elige al registrarse | Todos nacen como comprador |
| Los roles se **solicitan** | `POST /solicitudes/negocio` y `POST /solicitudes/repartidor` |
| Cada solicitud tiene estado | `PENDIENTE` → `APROBADA` / `RECHAZADA` (con motivo) |
| Mientras está pendiente | La cuenta funciona como comprador; si es negocio, **su tienda no aparece** |
| Los campos por rol se validan en el back | No se confía en que el front los mande bien |

## 5. Lo que hay que decidir (para no seguir suponiendo)

| # | Pregunta | Mi propuesta |
|---|---|---|
| 1 | ¿El registro pide teléfono **y** correo (los dos)? | Sí, ya decidido (102) |
| 2 | ¿Pedimos **apellidos** al cliente? | ✅ **DECIDIDO: sí**, obligatorios desde el registro |
| 3 | ¿La **CLABE** se pide al aprobar el negocio o antes del primer pago? | ✅ **DECIDIDO: antes del primer pago** (no frena la aprobación ni el alta de productos) |
| 4 | ¿El repartidor necesita **foto del vehículo**? | ✅ **DECIDIDO: recomendada, no obligatoria** |
| 5 | ¿Cuántos pasos para "Quiero vender"? | 3 (§3.2); se puede guardar a medias |
| 6 | ¿El cliente puede tener **varias direcciones**? | ✅ **DECIDIDO: hasta 5**, una principal |

**Estado: 🟡 ABIERTO** — espera tu revisión de los datos por rol (§2) y las 6 preguntas (§5).
