# 58 — Guía de registro, paso a paso (clic por clic)

> **Este documento es el "hazlo tú"**. `docs/57` dice **qué** contratar y **cuánto cuesta**; aquí dice
> **en qué página, qué botón y qué escribir**.
>
> **Tiempo total: ~3.5 horas** repartidas, más las esperas de verificación.
> **Gasto del primer día: ~$240 MXN** (solo el dominio).
>
> Precios y requisitos verificados el **05-12-2026**.

---

## 0. Antes de empezar: ten esto a mano

| Cosa | Para qué | ¿Ya lo tienes? |
|---|---|---|
| **RFC** (y contraseña del SAT) | Mercado Pago, facturación | ☐ |
| **INE** vigente | Verificación de la pasarela | ☐ |
| **Comprobante de domicilio** (luz, agua, predial) | Verificación de la pasarela | ☐ |
| **CLABE** de tu cuenta bancaria | Que Mercado Pago te deposite | ☐ |
| **Tarjeta** (débito o crédito) | Dominio y servicios de pago | ☐ |
| **Un correo dedicado** para el proyecto (nuevo) | Registrarte en todos lados | ☐ |
| **Tu teléfono** | Verificaciones por SMS | ☐ |
| Un **gestor de contraseñas** | No repetir contraseñas | ☐ |

### ⚠️ Regla número uno

**No uses tu correo personal para nada de esto.** Crea uno nuevo (por ejemplo `abel.rutaluvianos@gmail.com`) y
regístrate en **todos** los servicios con ese. Si algún día tienes que transferir el negocio, entregas ese
correo y ya. Con tu correo personal, entregas tu vida.

### Datos que vas a escribir mil veces (cópialos aquí)

```
Nombre del proyecto      : Ruta Luvianos
Sitio web                : https://rutaluvianos.com
Giro / industria         : Comercio electrónico / marketplace local
País                     : México
Ciudad / municipio       : Luvianos, Estado de México
Teléfono de contacto     : (tu número con lada +52)
Correo de soporte        : soporte@rutaluvianos.com   ← se crea en el paso 3
Correo de facturación    : (el nuevo dedicado)
RFC                      : (el tuyo)
```

---

## 1. Dominio y DNS — **Cloudflare** (15 min, ~$220 MXN/año)

**Por qué Cloudflare:** vende los dominios **al costo** (sin ganancia escondida) e incluye DNS, candado de
seguridad (SSL) y protección contra ataques gratis.

**Página:** https://dash.cloudflare.com/sign-up

1. Crea la cuenta con el **correo dedicado** y una contraseña fuerte.
2. Verifica el correo (te llega un enlace).
3. En el panel, busca **"Domain Registration" → "Register Domains"**.
4. Escribe `rutaluvianos` y elige **`.com`**.
5. Paga con tarjeta. **Activa la renovación automática** (si se vence, pierdes el dominio).
6. Cuando termine, el dominio aparece con **"Active"**.

### Lo que tienes que hacer después (importante)

- **Activa el candado de transferencia** (transfer lock) en la configuración del dominio.
- **Activa 2FA** en tu cuenta de Cloudflare. Si alguien entra a tu Cloudflare, se lleva tu dominio.

### Qué me mandas

> **No me mandes tu contraseña.** Crea un **API Token** con permiso **solo de DNS**:
> Mi perfil → API Tokens → Create Token → plantilla "Edit zone DNS" → limita a `rutaluvianos.com` → copia el token.

---

## 2. Correo automático (códigos de 6 dígitos) — **Resend** (20 min, gratis)

**Página:** https://resend.com/signup

1. Regístrate con el correo dedicado (o con GitHub, es más rápido).
2. En el panel: **Domains → Add Domain**.
3. Escribe `rutaluvianos.com` y elige la región **US East** (la más cercana con buen precio).
4. Resend te muestra **3 registros DNS** (uno `MX`/`TXT` y dos `TXT` para SPF y DKIM). **No los pierdas de
   vista**: yo los pongo en Cloudflare, o los pones tú copiando y pegando.
5. Espera a que el estado cambie a **Verified** (de 5 minutos a 1 hora).
6. En **API Keys → Create API Key**: nombre `rutaluvianos-produccion`, permiso **Sending access**, dominio
   `rutaluvianos.com`.

### Por qué esto es clave

Sin esto, el sistema **no puede mandar el código de verificación** y nadie puede activar su cuenta. Es el
servicio más importante después del dominio.

### Qué me mandas

La **API Key** (empieza con `re_`). Es de solo envío, así que el riesgo es bajo. Guárdala también en tu gestor.

### Prueba sin gastar

En modo prueba Resend **solo manda a tu propio correo**, pero sirve para verificar que todo funciona.

---

## 3. Buzón para atender clientes — **Zoho Mail** (20 min, gratis)

**Página:** https://www.zoho.com/mail/zohomail-pricing.html → botón **"Sign up for free"**

1. Elige el plan **Forever Free** (hasta **5 usuarios**, 5 GB cada uno, **sin tarjeta**).
2. Escribe tu dominio `rutaluvianos.com`.
3. Crea el usuario **`soporte`** (queda `soporte@rutaluvianos.com`).
4. Zoho te da **registros MX** para el correo. **Ojo:** son distintos a los de Resend y van en el **mismo**
   dominio; se pueden tener los dos (MX para el buzón, TXT para SPF/DKIM).
5. Verifica el dominio y espera la propagación (hasta 2 horas).

### Lo que tienes que saber

- El plan gratis **no tiene IMAP/POP**: se usa desde el navegador o la app de Zoho. Para lo que necesitas,
  alcanza.
- Crea también `no-responder@` si quieres separar los avisos del buzón humano.

---

## 4. Cobrar — **Mercado Pago** (1 h + espera de 1 a 5 días)

### 4.1 Abrir la cuenta

**Página:** https://www.mercadopago.com.mx → **"Crear cuenta"**

1. Elige **"Persona física"** (con actividad empresarial, si ya facturas).
2. Llena: correo dedicado, contraseña, teléfono.
3. Verificación de identidad: **INE** (foto por ambos lados) y **selfie**.
4. Datos fiscales: **RFC** y régimen fiscal.
5. **Cuenta bancaria** (CLABE) a donde te depositen.

**La verificación tarda entre 1 y 5 días hábiles.** No dejes esto para el día que quieras cobrar.

### 4.2 Sacar las credenciales de **prueba** (esto es lo que yo necesito primero)

**Página:** https://www.mercadopago.com.mx/developers/panel/app

1. Entra con tu cuenta de Mercado Pago.
2. **"Crear aplicación"**: nombre `Ruta Luvianos`, producto **"Pagos online"**.
3. En la aplicación, ve a **"Credenciales de prueba"**.
4. Copia: **Public Key** y **Access Token** (el de prueba, no el de producción).
5. En **"Usuarios de prueba"** crea dos: uno comprador y uno vendedor. Con eso se prueba todo **sin cobrar
   nada**.

### Qué me mandas

- **Access Token de PRUEBA** (empieza con `TEST-`).
- Cuando ya quieras cobrar de verdad: el **Access Token de producción** (empieza con `APP_USR-`). Ese sí es
  dinero real: lo tratamos con más cuidado.

### Lo que hay que decidir contigo

La comisión depende de **cuándo quieres el dinero**: al instante **3.49 %**, a 7 días **3.19 %**, a 30 días
**2.95 %**. Todas **+ $4.00 por venta**. Como el dinero de los productos **no es tuyo** (hay que pagarle al
negocio en el corte), cobrar al instante y pagar después es lo más sano — pero decidimos con números cuando
haya volumen.

---

## 5. Facturar — **CSD del SAT + PAC** (30 min + trámite)

### 5.1 Lo que necesitas primero: la **e.firma**

**Si nunca la has sacado:** hay que ir **en persona** a una oficina del SAT con INE, CURP y comprobante de
domicilio. Se saca cita en https://citas.sat.gob.mx. **Este es el único trámite presencial de toda la lista.**

**Página de información:** https://www.sat.gob.mx → "Trámites" → "Obtén tu certificado de e.firma"

### 5.2 El **CSD** (certificado de sello digital)

Con la e.firma ya puedes sacar el CSD **en línea**, desde el portal del SAT. Es el que firma las facturas.

**Página:** https://www.sat.gob.mx → "Certificado de sello digital"

### 5.3 El PAC (quien timbra las facturas)

| Opción | Costo aproximado | Nota |
|---|---|---|
| **Facturama** | ~$200–300 MXN/mes | El más conocido y con pruebas gratis |
| **SW Sapien** | ~$250 MXN/mes | Muy usado por desarrolladores |
| **Finkok** | ~$300 MXN/mes | Otro clásico |

**No es urgente para arrancar:** las primeras semanas se puede facturar a mano. Pero sí antes de tener volumen.

---

## 6. Mapas — **MapTiler** (10 min, gratis)

**Página:** https://cloud.maptiler.com/account/join/

1. Regístrate con el correo dedicado.
2. En **"API Keys"** copia la clave que te dan (o crea una nueva llamada `rutaluvianos`).
3. Plan **Free**: **5,000 sesiones de mapa al mes**. Para Luvianos sobra por mucho.

### Qué me mandas

La **API Key** de MapTiler.

---

## 7. Fotos de los artículos — **Cloudflare R2** (10 min, gratis)

**Ya tienes cuenta de Cloudflare** (la del paso 1), así que aquí no te registras de nuevo.

1. Entra a https://dash.cloudflare.com → menú **R2**.
2. **"Create bucket"**: nombre `rutaluvianos-imagenes`, ubicación automática.
3. En **"Manage R2 API Tokens" → Create API Token**: permiso **Object Read & Write**, solo ese bucket.
4. Copia: **Access Key ID**, **Secret Access Key** y el **endpoint** (algo como
   `https://<id>.r2.cloudflarestorage.com`).

**Gratis: 10 GB** (unas 80,000 fotos optimizadas) y **sin costo por descarga**.

### Qué me mandas

Las tres cosas del punto 4. La *Secret Access Key* es la más sensible de todas: guárdala bien.

---

## 8. Saber si el sitio se cae — **UptimeRobot** (5 min, gratis)

**Página:** https://uptimerobot.com/signUp

1. Regístrate con el correo dedicado.
2. **"Add New Monitor"**: tipo **HTTP(s)**, URL `https://rutaluvianos.com`, cada **5 minutos**.
3. En alertas, pon tu correo y **tu teléfono**.

Con esto te enteras **antes** que el cliente de que algo se cayó.

---

## 9. Mensajes rápidos — **WhatsApp Business** (1 h + 2 a 5 días de espera)

**Esto es lo que más tarda de todo.** Si lo quieres desde el día uno, empieza hoy.

**Página:** https://business.facebook.com → **"Crear cuenta"**

1. Crea la cuenta de empresa (nombre `Ruta Luvianos`, tu RFC).
2. **Verificación del negocio**: te piden comprobante de domicilio y, a veces, RFC. Tarda **2 a 5 días**.
3. En https://developers.facebook.com crea una **App** de tipo "Business".
4. Agrega el producto **WhatsApp** y registra un **número dedicado**.

### ⚠️ Cosas que tronan el trámite

| Error común | Qué pasa |
|---|---|
| Usar un número que ya tiene WhatsApp normal | **No se puede**; necesita un número sin WhatsApp o hay que borrarle la cuenta |
| Usar un número de casa | Meta pide que sea un número **de la empresa**; un chip nuevo de prepago funciona |
| No verificar el negocio | Solo puedes hablar con 5 números de prueba |

**Tip:** compra un chip nuevo (~$150) y úsalo **solo** para esto.

---

## 10. Resumen: qué me tienes que entregar y cuándo

| # | Servicio | Qué me mandas | ¿Cuándo? |
|---|---|---|---|
| 1 | Cloudflare (DNS) | **API Token solo-DNS** | Al comprar el dominio |
| 2 | Resend | **API Key** (`re_…`) | En cuanto verifiques el dominio |
| 3 | Zoho Mail | Nada (solo dime que ya está `soporte@`) | Cuando esté |
| 4 | Mercado Pago | **Access Token de PRUEBA** (`TEST-…`) | En cuanto crees la aplicación |
| 5 | Mercado Pago | Access Token de **producción** (`APP_USR-…`) | Cuando quieras cobrar de verdad |
| 6 | SAT / PAC | Nada todavía | Antes de facturar |
| 7 | MapTiler | **API Key** | Cuando quieras |
| 8 | Cloudflare R2 | **Access Key**, **Secret**, **endpoint** | Cuando quieras subir fotos |
| 9 | UptimeRobot | Nada | Cuando el sitio tenga dirección |
| 10 | WhatsApp | Que la verificación esté aprobada | Para los avisos |

**Cómo me los pasas:** uno por uno, diciéndome **qué es** y **hasta cuándo** lo vas a dejar activo. Yo no los
escribo en ningún documento ni en el código: van al archivo de configuración secreto del servidor.

---

## 11. Lo que **no** hay que hacer

| ❌ No hagas esto | Por qué |
|---|---|
| Usar tu correo personal | Queda atado a tu vida, no al negocio |
| Repetir la misma contraseña | Si se filtra una, se filtran todas |
| Mandarme contraseñas por chat | Quedan escritas para siempre. Solo **API keys**, y con el mínimo permiso |
| Poner el dominio y el servidor a nombre de un tercero | Si un día se pelean, el dominio es de él |
| Dejar el dominio sin renovación automática | El día que se venza, cualquiera lo compra |
| Cobrar en producción antes de probar en modo prueba | Un error de cobro es un cliente enojado y un reembolso |
| Facturar sin CSD | El SAT rechaza el timbrado y el cliente se queda sin factura |

---

## 12. Orden recomendado para hoy

| Paso | Tiempo | Por qué primero |
|---|---|---|
| **1. Dominio en Cloudflare** | 15 min | Desbloquea el correo y todo lo demás |
| **2. Resend + registros DNS** | 20 min | Sin esto nadie puede activar su cuenta |
| **3. Correo dedicado** (si no lo tienes) | 10 min | Para registrarte en lo demás |
| **4. Mercado Pago (cuenta + credenciales de prueba)** | 1 h | Lo más lento de verificar |
| **5. WhatsApp Business (arrancar el trámite)** | 20 min | Tarda 2–5 días: entre antes, mejor |

Los demás (MapTiler, R2, UptimeRobot) son de 10 minutos y se pueden hacer cualquier día.

---

## 13. Checklist final

```
DOMINIO Y CORREO
☐ Cuenta de Cloudflare creada con correo dedicado
☐ rutaluvianos.com registrado y activo
☐ 2FA activado en Cloudflare
☐ Candado de transferencia activado
☐ API Token solo-DNS creado y entregado
☐ Dominio verificado en Resend
☐ API Key de Resend entregada
☐ Buzón soporte@rutaluvianos.com funcionando

COBRAR
☐ Cuenta de Mercado Pago verificada (INE + RFC + CLABE)
☐ Aplicación creada en el panel de developers
☐ Credenciales de PRUEBA entregadas
☐ Usuarios de prueba creados (comprador y vendedor)

FACTURAR
☐ e.firma obtenida
☐ CSD tramitado en el SAT
☐ PAC contratado

RESTO
☐ API Key de MapTiler entregada
☐ Bucket de R2 creado y credenciales entregadas
☐ UptimeRobot vigilando el dominio

MENSAJES
☐ Cuenta de empresa en Meta creada
☐ Verificación de negocio aprobada
☐ Número dedicado registrado
```
