# 57 — Cuentas y conexiones: qué falta para estar en línea

> **Para qué sirve este documento:** pasar de "funciona en mi máquina" a "funciona con clientes de verdad".
> Cada servicio dice **qué es**, **dónde se contrata**, **cuánto cuesta**, **qué te van a pedir** y **si bloquea
> algo del código**.
>
> **Estado:** 📝 listo para empezar. Precios verificados el **05-12-2026** (siempre hay que confirmarlos en el
> checkout: cambian y algunos dependen del tipo de cambio).

> **¿Buscas el paso a paso con páginas y botones?** Está en **`docs/58-guia-de-registro-paso-a-paso.md`**.
> Este documento explica **qué** y **cuánto**; el 58 explica **dónde se hace clic**.

---

## 1. La regla de oro: separa lo que solo puedes hacer tú

| Solo tú (porque piden tu identidad) | Puedo hacer yo (con que me des acceso) |
|---|---|
| Registrarte con tu RFC, INE o cuenta bancaria | Crear el proyecto, configurar DNS, verificar el dominio |
| Aceptar los términos y condiciones de cada servicio | Generar y probar las API keys |
| Autorizar cobros con tarjeta | Conectar el código con cada API |
| Trámite del CSD ante el SAT | Configurar SPF/DKIM/DMARC del correo |
| Verificación de identidad de la pasarela de pagos | Levantar y asegurar el servidor |
| Comprar el dominio y pagarlo | Configurar los webhooks y probarlos |

**Nada de esto se puede automatizar por ti**: son verificaciones legales. Pero son pocas y se hacen **una vez**.

---

## 2. Fase 0 — Lo que ya está listo (no cuesta)

| Cosa | Estado |
|---|---|
| Cuenta de GitHub (tu repo) | ✅ ya la tienes |
| Docker en tu Mac para desarrollo | ✅ ya instalado |
| Java 21 + Maven wrapper | ✅ ya en el repo |
| Base de datos PostgreSQL local | ✅ ya corriendo |

---

## 3. Fase 1 — Dominio, DNS y correo (esto desbloquea todo lo demás)

| Servicio | Para qué | Dónde | Costo verificado | Qué te piden |
|---|---|---|---|---|
| **Dominio `rutaluvianos.com`** | Tu dirección en internet | **Cloudflare Registrar** (vende al costo, sin margen) | **~$11.17 USD/año** ≈ $220 MXN | Cuenta + tarjeta. Se puede registrar ahí mismo |
| **DNS + SSL + CDN** | Que el sitio cargue rápido y con candado | Cloudflare (incluido con el dominio) | **$0** | Nada extra |
| **Buzón `soporte@rutaluvianos.com`** | Contestar a clientes y negocios | **Zoho Mail** (el más barato) o Google Workspace | Zoho ≈ **$1 USD/usuario/mes**; Google ≈ **$7 USD/mes** | El dominio ya registrado |
| **Correo transaccional** (códigos, avisos automáticos) | Mandar el código de 6 dígitos y los avisos | **Resend** | **Gratis hasta 100 correos/día**; de ahí ~$20 USD/mes | Dominio verificado (te dan 3 registros DNS que yo configuro) |

**Ojo con la diferencia:** el **buzón** (`soporte@`) es para que una persona lea y conteste. El **transaccional**
es para que el sistema mande códigos automáticos. Son dos servicios distintos y no conviene usar el mismo.

**Credenciales que me tienes que pasar cuando existan:** API key de Resend (empieza con `re_`), y acceso de DNS
(o me das un token de Cloudflare con permiso solo de DNS, mejor que tu contraseña).

---

## 4. Fase 2 — Cobrar (esto es lo que convierte el proyecto en negocio)

| Servicio | Para qué | Dónde | Costo verificado | Qué te piden |
|---|---|---|---|---|
| **Mercado Pago** | Cobrar con tarjeta, SPEI y OXXO | mercadopago.com.mx | **2.95 % a 3.79 % + $4.00 por venta** según cuándo quieras el dinero (30 días = más barato) | RFC, identificación, cuenta bancaria, comprobante de domicilio |
| **Facturación CFDI** (PAC) | Timbrado de facturas | **Facturama** / SW Sapien / Finkok | Desde ~$200–500 MXN/mes | **RFC + contraseña del SAT (CIEC) + CSD** |

### Lo que tienes que saber de la pasarela

- **El dinero de los productos no es tuyo.** Del cobro sale: lo del negocio, tu comisión y el envío. La pasarela
  te deposita todo y tú le pagas al negocio en el corte → necesitas llevar esa cuenta **muy clara** (ya está en
  `docs/09`).
- **Empieza con Mercado Pago.** Es la más fácil de abrir en México y la que la gente del pueblo ya conoce
  (OXXO y transferencia). Stripe y Conekta se pueden añadir después; no bloquean nada.
- **La verificación tarda entre 1 y 5 días hábiles.** No lo dejes para el día que quieras cobrar.

### Lo que tienes que saber de la facturación

- Necesitas el **CSD** (certificado de sello digital), que se tramita en el portal del SAT con tu contraseña.
  Si nunca lo has sacado, es un trámite de ~30 minutos en línea.
- **No es urgente para arrancar**: puedes vender y facturar manualmente las primeras semanas. Pero sí es
  obligatorio antes de tener volumen.

---

## 5. Fase 3 — Mapas, imágenes y vigilancia

| Servicio | Para qué | Dónde | Costo verificado | Qué te piden |
|---|---|---|---|---|
| **MapTiler** (mapas) | El mapa de Luvianos y las rutas | maptiler.com | **Gratis: 5,000 sesiones/mes** (más que suficiente para el arranque) | Cuenta + correo |
| **Cloudflare R2** (imágenes) | Guardar las fotos de los artículos | Cloudflare | **Gratis: 10 GB**; después $0.015 USD/GB. **Sin costo por descarga** | La misma cuenta de Cloudflare |
| **UptimeRobot** | Avisarte si el sitio se cae | uptimerobot.com | **Gratis** (hasta 50 monitores, cada 5 min) | Nada |
| **GitHub Actions** | Compilar y probar automáticamente | GitHub | Gratis en repos públicos; ~2,000 min/mes en privados | Ya tienes cuenta |

**Sobre las imágenes:** 10 GB gratis dan para **~80,000 fotos** optimizadas (a ~120 KB cada una). No es una
preocupación para el año uno.

---

## 6. Fase 4 — Mensajes al cliente (aquí está la decisión de dinero)

Esto es lo que hay que pensar bien, porque **cada mensaje cuesta**:

| Canal | Costo verificado | Cuándo conviene |
|---|---|---|
| **Correo** (Resend) | Gratis hasta 100/día | **Siempre primero**: códigos y avisos |
| **WhatsApp Business (Meta)** | Conversaciones de servicio **gratis** dentro de 24 h; plantillas de pago (~$0.01–0.04 USD) | Cuando el cliente ya escribió o pidió |
| **SMS (Twilio México)** | **$0.1819 USD por mensaje** ≈ **$3.57 MXN** | **Solo si no hay otra opción** |

### ⚠️ Corrección importante de un supuesto viejo

En `docs/07` se estimó el SMS en $300/mes. Con el precio real (**$3.57 MXN por mensaje**) eso son **84 mensajes
al mes**: se agota con 3 negocios. **El SMS no puede ser el canal principal.**

**Recomendación:** correo para todo lo automático, **WhatsApp** para lo que necesite respuesta rápida, y SMS
reservado para quien no tenga WhatsApp (y cobrado aparte si se abusa).

**Qué te piden para WhatsApp:** cuenta de Facebook Business, un número de teléfono dedicado (puede ser un chip
nuevo, ~$150) y verificación del negocio (2–5 días). **Esto es lo que más tarda de todo el documento** — si
quieres WhatsApp desde el día uno, empieza este trámite esta semana.

---

## 7. Orden exacto que te recomiendo (y por qué)

| # | Paso | Tiempo | Desbloquea |
|---|---|---|---|
| 1 | Comprar `rutaluvianos.com` en Cloudflare | 15 min | Todo (correo, pagos, web) |
| 2 | Crear cuenta en Resend y verificar el dominio | 30 min | Los códigos de verificación del registro |
| 3 | Abrir buzón `soporte@` en Zoho | 30 min | Atención a clientes |
| 4 | Abrir Mercado Pago con RFC y datos | 1 h + 1–5 días de espera | Cobrar de verdad |
| 5 | Trámite del CSD en el SAT | 30 min | Facturar |
| 6 | Cuenta en MapTiler y en Cloudflare R2 | 20 min | Mapas e imágenes |
| 7 | **Empezar el trámite de WhatsApp Business** | 1 h + 2–5 días | Avisos rápidos sin pagar SMS |
| 8 | UptimeRobot apuntando al dominio | 10 min | Saber si se cae |

**Total de tu tiempo: unas 4 horas repartidas**, más las esperas de verificación.

---

## 8. Costos reales de arranque

| Concepto | Mes 1 | Mensual después |
|---|---|---|
| Dominio (pago anual) | $220 MXN | ~$18 MXN |
| Correo transaccional | $0 (gratis hasta 100/día) | $0 → ~$400 si crece |
| Buzón `soporte@` | ~$20 MXN | ~$20 MXN |
| Mapas, imágenes, monitoreo | $0 | $0 |
| Pasarela | $0 fijo (solo comisión por venta) | % de lo que vendas |
| **Total para arrancar** | **≈ $240 MXN** | **≈ $40 MXN + comisiones** |

**Comparado con lo que estimamos antes** (`docs/98`: $433/mes de fijos de arranque), arrancar es **mucho más
barato** porque los servicios gratuitos alcanzan para los primeros meses. El VPS solo se necesita cuando haya
negocios reales usándolo.

---

## 9. Lo que puedes conectar **ya**, sin esperar credenciales

| Cosa | Cómo |
|---|---|
| Todo el flujo de registro y sesión | Ya funciona con la base de datos local |
| Probar los correos | Resend tiene modo de prueba: manda solo a tu propio correo |
| Probar los pagos | Mercado Pago tiene **credenciales de prueba** (sandbox) que no cobran |
| Probar los mapas | MapTiler gratis desde el primer día |
| Probar el bot | Un bot de Telegram se crea en 2 minutos y no cuesta nada |

**Ninguna de estas pruebas necesita tarjeta ni verificación.** Se puede avanzar mucho antes de gastar.

---

## 10. Seguridad de las credenciales (esto no es opcional)

| Regla | Por qué |
|---|---|
| **Nunca** subir claves al repositorio | El repo puede hacerse público o filtrarse |
| Las claves viven en un archivo `.env` que está en `.gitignore` | Y en el servidor, como variables de entorno |
| Una clave por servicio y **con el mínimo permiso** | El token de Cloudflare solo DNS, no toda la cuenta |
| **Rotar** (cambiar) cualquier clave que se haya mostrado en un chat o captura | Si se vio una vez, ya no es secreta |
| 2FA en todas las cuentas | Con app, no con SMS |
| Correo dedicado para estos registros | No uses tu correo personal para nada del proyecto |

Cuando me pases una clave, dime **para qué sirve y hasta cuándo** la vas a dejar. Yo la uso y no la escribo en
ningún documento ni la dejo en el código.

---

## 11. Resumen en una línea

> **Compra el dominio hoy** (15 minutos, ~$220 al año). Con eso puedo dejar listo el correo y, en cuanto abras
> Mercado Pago en modo prueba, todo lo demás se puede conectar y probar sin gastar más.
