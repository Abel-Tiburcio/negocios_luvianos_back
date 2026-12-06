# 11 — Marco legal en México (lo que afecta al producto)

> **Esto no es asesoría jurídica.** Es un mapa de lo que hay que cumplir y las preguntas
> exactas que llevarle a un abogado y a un contador. Cada afirmación tiene fuente al final.
> Lo que no pude verificar está marcado como **`[VERIFICAR]`**.

## 1. Protección de datos personales

**Cambio importante:** se publicó una **nueva Ley Federal de Protección de Datos Personales en
Posesión de los Particulares** en el DOF el **20 de marzo de 2025**, en vigor el **21 de marzo
de 2025**. La anterior (2010) quedó sustituida.

Cambios que impactan el proyecto:

| Tema | Qué significa para ti |
|---|---|
| Autoridad | El **INAI desapareció**; en el sector privado las funciones pasan a la **Secretaría Anticorrupción y Buen Gobierno** |
| Aviso de privacidad | Obligatorio **desde el momento en que se recaban los datos** |
| Modalidades | Integral y simplificada (la simplificada se da en el punto de recolección, con enlace al aviso integral) |
| Consentimiento | Puede ser expreso o tácito; los **datos sensibles** requieren consentimiento **expreso y por escrito** |
| Finalidades | Hay que distinguir las **necesarias** de las que requieren consentimiento |
| Derechos ARCO | Acceso, rectificación, cancelación y oposición, gratuitos y en cualquier momento |
| Transferencias | La ley quitó el requisito de informarlas, pero el reglamento lo mantiene: conviene incluirlas |
| Sanciones | Se miden en UMA; se agrega como infracción actuar con negligencia o dolo ante solicitudes ARCO |
| Medio de defensa | Juicio de amparo ante tribunales especializados (ya no nulidad ante el TFJA) |

**Elementos mínimos del aviso de privacidad integral:** identidad y domicilio del responsable,
datos tratados (señalando sensibles), finalidades (necesarias vs. con consentimiento), medios
para limitar uso o divulgación, mecanismo para ejercer ARCO, transferencias y procedimiento
para comunicar cambios.

**Aplicado a esta plataforma:** se recaban nombre, teléfono, correo, dirección, geolocalización,
RFC, y en verificación de negocio INE/CURP. La **geolocalización** y la **INE** son los puntos
más delicados: hay que declararlos, justificar su necesidad y limitar su retención.

## 2. Protección al consumidor (LFPC)

La Ley Federal de Protección al Consumidor aplica a la relación con el cliente final, aunque
la venta sea en línea. Puntos que obligan a diseñar interfaz y flujos concretos:

| Obligación | Artículo (según PROFECO) | Dónde se cumple en el producto |
|---|---|---|
| Informar identidad, domicilio, teléfono y correo del proveedor | Art. 76 BIS, fr. III | Pie de página, página de contacto, correo de atención |
| Informar el precio o costo total, **incluidos gastos de envío** | Art. 7 BIS | Desglose del checkout antes de pagar |
| Informar características, condiciones, garantía (mín. 90 días) y cómo hacerla efectiva | Arts. 7, 33, 40, 76 BIS | Ficha de producto + política de garantía |
| Confidencialidad de los datos del consumidor | Art. 76 BIS | Aviso de privacidad + seguridad (doc 10) |
| **Derecho de retracto** en compras a distancia | Art. 56: el contrato se perfecciona a los **5 días hábiles** desde la entrega; en ese lapso el consumidor puede retractarse | Botón y política de devolución dentro de la cuenta y en el correo de confirmación |

**Consecuencia de diseño:** necesitas un flujo de **devolución/retracto** con plazo, y
evidencia de cuándo se entregó (que ya tienes con el OTP + evidencia). Sin eso, una queja
ante PROFECO te encuentra sin defensa.

También existe el **Monitoreo de Tiendas Virtuales** de PROFECO y un **Código de Ética en
materia de Comercio Electrónico**: adherirse no es obligatorio, pero es una señal de confianza
y te obliga a estándares que igual vas a necesitar.

## 3. Comercio electrónico y validez de los mensajes de datos

El Código de Comercio regula el comercio electrónico (Título Segundo, "De los Mensajes de
Datos"):

- No se niegan efectos jurídicos, validez ni fuerza obligatoria a la información por estar en
  un mensaje de datos (Art. 89 bis).
- Se exige que la información se conserve **íntegra e inalterada** desde que se generó, para
  efectos de conservación o presentación de originales.

**Consecuencia de diseño:** los registros del pedido (aceptación de términos, hora, IP,
evidencia de entrega, mensajes) deben ser **inmutables y conservarse**. Buena práctica:
bitácora con hash o almacenamiento de solo-anexar. Esto además sirve de prueba en disputas.

## 4. Fiscal

- **CFDI 4.0** es la versión vigente desde 2023; quien realiza actividades económicas debe
  emitir comprobantes fiscales digitales.
- **Plataformas digitales**: existen regímenes de retención de ISR e IVA para operaciones
  realizadas a través de plataformas tecnológicas; las tasas y a quién aplican dependen del
  régimen y del tipo de operación (y han cambiado con las reformas recientes).
  **`[VERIFICAR]` con contador** si tu modelo (suscripción + reparto + posible comisión) cae
  en retención, y con qué tasa. No fijes precios finales sin este dato.
- Se necesita un **PAC** para timbrar, o usar los servicios de un proveedor que ya lo sea.

## 5. Repartidores (reforma laboral de plataformas)

Reforma en materia de trabajo en plataformas digitales (vigente desde 2025, con prueba piloto
del IMSS): las personas que generan al menos un salario mínimo mensual en una plataforma
tienen relación laboral formal con la empresa de la plataforma, con seguridad social,
aguinaldo, utilidades, protección contra despido y aportaciones de vivienda; la plataforma
inscribe y paga cuotas ante el IMSS. Quienes no alcanzan ese monto conservan protección por
accidentes de trabajo mientras están conectados.

**Consecuencia de diseño y de negocio:** el modelo de reparto cambia el costo y la
responsabilidad. Antes de lanzar el servicio de entrega propio, decide con abogado si vas a:
(a) contratar repartidores, (b) subcontratar una mensajería, o (c) dejar el reparto al negocio.
El sistema debe soportar los tres (campo `modelo_reparto` en la zona).

## 6. Pagos con tarjeta

- **PCI DSS 4.0**: los requisitos del estándar son obligatorios para quien almacena, procesa o
  transmite datos de tarjeta; desde el 31 de marzo de 2025 aplican los nuevos requisitos
  (incluido el control de scripts en el checkout).
- **Regla de diseño:** no almacenar datos de tarjeta; usar el formulario alojado de la
  pasarela. Eso reduce el alcance de cumplimiento al mínimo (SAQ A).
- Las pasarelas de marketplace ofrecen **split de pagos**, que reparte automáticamente el
  importe entre vendedor y plataforma.

## 7. Productos regulados (lo que NO debes abrir)

| Categoría | Por qué |
|---|---|
| **Medicamentos** | Regulación sanitaria (COFEPRIS): establecimientos, recetas, control de sustancias. Un marketplace genérico no cumple. **`[VERIFICAR]`** con abogado si algún día se quiere |
| **Alcohol y tabaco** | Requieren licencias por giro y por establecimiento; venta a menores es delito |
| **Alimentos preparados** | Requieren condiciones sanitarias del establecimiento; la plataforma debe exigir y poder acreditar que el negocio cumple |
| **Suplementos / herbolaria con Claims de salud** | Publicidad con atributos terapéuticos está restringida |
| **Pirotecnia, armas, animales vivos** | Prohibidos por regla propia y por normativa |
| **Juguetes** | Existen normas de seguridad (NOM) para juguetes; conviene exigir declaración al negocio |

Esto no es solo legal: es evitar que la plataforma se use para vender algo que te meta en un
problema mayor que el negocio.

## 8. Documentos legales que hay que tener antes de abrir

1. **Aviso de privacidad integral** y **simplificado** (web, app, alta de negocio, checkout).
2. **Términos y condiciones del comprador** (uso, precios, envíos, devoluciones, retracto,
   garantía, resolución de disputas, ley aplicable).
3. **Términos y condiciones del negocio** (suscripción, límites, comisiones, contenido
   prohibido, causas de baja, responsabilidad por productos, facturación).
4. **Contrato/acuerdo con repartidores** (si los hay): naturaleza de la relación, seguridad,
   manejo de efectivo, daños.
5. **Política de cookies** (si se usan analíticas de terceros).
6. **Política de devoluciones y reembolsos** (con plazos y quién paga el envío de retorno).
7. **Aviso de seguridad de datos** y procedimiento de incidentes.

## 9. Fuentes consultadas

- Ley Federal de Protección de Datos Personales en Posesión de los Particulares (texto vigente,
  nueva ley publicada 20/03/2025, última reforma 14/11/2025) —
  https://www.diputados.gob.mx/LeyesBiblio/pdf/LFPDPPP.pdf
- Garrigues, "La nueva LFPDPPP introduce conceptos como el aviso de privacidad y elimina el INAI"
  (27/03/2025) — https://www.garrigues.com/es_ES/noticia/mexico-nueva-ley-federal-proteccion-datos-personales-posesion-particulares-introduce
- Legiscope, "Aviso de privacidad México 2026: elementos obligatorios y modelo" —
  https://www.legiscope.com/blog/aviso-privacidad-mexico-lfpdppp.html
- PROFECO, "Compra en línea sin problemas" — https://www.gob.mx/profeco/articulos/compra-en-linea-sin-problemas
- PROFECO, material de comercio electrónico (Art. 76 BIS) —
  https://www.gob.mx/cms/uploads/attachment/file/589920/COMERCIO_ELECTRONICO_P.SE_141020.pdf
- Ley Federal de Protección al Consumidor (texto vigente, Art. 56 derecho de retracto) —
  https://www.diputados.gob.mx/LeyesBiblio/pdf/LFPC.pdf
- Código de Comercio (mensajes de datos, arts. 89–92) — https://www.diputados.gob.mx/LeyesBiblio/pdf/CCom.pdf
- STPS, "Preguntas frecuentes sobre la reforma en materia de trabajo en plataformas digitales"
  (02/07/2025) — https://www.gob.mx/stps/documentos/preguntas-frecuentes-sobre-la-reforma-en-materia-de-trabajo-en-plataformas-digitales
- IMSS, "Seguridad social para empresas y personas trabajadoras de plataformas digitales" —
  https://www.imss.gob.mx/empresas-personas-trabajadoras-plataformas-digitales
- PRODECON, "Obligaciones fiscales de las personas físicas que enajenan bienes o prestan
  servicios a través de plataformas tecnológicas" —
  https://www.prodecon.gob.mx/documentos/prodecon_plataformas_version_final_legales.pdf
- Deloitte, "Aspectos relevantes del Paquete Económico 2026 para plataformas digitales" —
  https://www.deloitte.com/content/dam/assets-zone4/latam/es/docs/services/tax/2025/Plataformas-Digitales.pdf
- Contpaqi, "CFDI SAT: claves para facturar correctamente en 2025" —
  https://www.contpaqi.com/publicaciones/contabilidad/uso-de-cfdi-sat-claves-para-facturar-2025
- Mercado Pago, "Integrar el checkout en Split de Pagos 1:1 (marketplace)" —
  https://www.mercadopago.com.mx/developers/es/docs/split-payments/split-1-1/integration-configuration/integrate-marketplace
- Mercado Pago, "PCI DSS: qué es y por qué importa en pagos con tarjeta" —
  https://www.mercadopago.com.mx/blog/pci-dss-seguridad-pagos
- PROFECO, "Código de ética en materia de comercio electrónico" —
  https://www.gob.mx/profeco/articulos/codigo-de-etica-en-materia-de-comercio-electronico

## 10. Lo que hay que preguntar al abogado (llevar esta lista)

1. ¿Somos plataforma intermediaria o vendedor? ¿Cómo se redacta para que la responsabilidad
   por el producto sea del negocio sin quedar sin defensa ante PROFECO?
2. ¿El reparto con repartidores propios nos convierte en patrón? ¿Y con "socios"?
3. ¿Se puede usar la INE para verificar sin caer en tratamiento de datos sensibles excesivo?
4. ¿Qué consentimiento exacto se necesita para geolocalización durante la entrega?
5. ¿Cómo se redacta el derecho de retracto cuando el producto es perecedero o preparado?
6. ¿Qué pasa si un negocio vende algo prohibido: responsabilidad de la plataforma?
7. ¿Se necesita aviso de privacidad separado para repartidores?

---

## 🗣️ Comentarios del dueño

> «solo lo legal» · «que el vendedor y el cliente sepan de una»

## 🤖 Respuesta del agente (Hermes)

Aplicado: categorías reguladas cerradas hasta permiso, política de devoluciones visible antes de comprar (doc 18) y obligaciones del aviso de privacidad de la ley 2025.

## 📌 Pendientes para cerrar este documento

- [ ] Revisión con abogado y contador (pendiente real).

---

## 2 bis. Derecho de retracto aplicado a esta plataforma (art. 56 LFPC)

Texto vigente confirmado: *"El contrato se perfeccionará a los cinco días hábiles contados a partir
de la entrega del bien o de la firma del contrato, lo último que suceda. Durante ese lapso, el
consumidor tendrá la facultad de revocar su consentimiento sin responsabilidad alguna."*

Y la excepción que está en el mismo capítulo: *"Lo dispuesto en este capítulo **no es aplicable a la
compraventa de bienes perecederos recibidos por el consumidor y pagados de contado**."*

| Tipo de producto | ¿Aplica el retracto de 5 días? | Qué hacemos |
|---|---|---|
| Ropa, juguetes, ferretería, electrónica | **Sí** | Botón "Devolver / retracto" visible 5 días hábiles en el pedido |
| **Perecederos pagados de contado** (fruta, comida, lácteos) | **No** (excepción legal) | Se avisa en la ficha: "producto perecedero, no aplica retracto" |
| Perecederos **pagados con tarjeta o transferencia** | **`[VERIFICAR]` con abogado** (la excepción dice "pagados de contado") | Mientras se aclara: se acepta la devolución si el producto llegó en mal estado (doc 18) |
| Productos **personalizados o hechos a la medida** | `[VERIFICAR]` (la ley no los excluye expresamente) | Se marca en la ficha y se revisa caso por caso |
| Servicios ya prestados (envío) | No | El envío no se devuelve si ya se realizó |

Flujo del retracto (proceso, no solo derecho):

1. El cliente entra a su pedido y pulsa **"Quiero devolver"** (disponible 5 días hábiles).
2. Elige motivo y si lleva el producto al negocio o pide recolección (él paga la recolección).
3. El negocio tiene **48 h** para aceptar o rechazar con motivo.
4. Si se acepta: se devuelve el dinero por el **mismo medio** (tarjeta → tarjeta) en máximo
   **10 días hábiles**, o queda registrado en efectivo.
5. Todo el hilo queda registrado: es la prueba ante PROFECO.

**Regla de oro:** este derecho **no se puede quitar en los términos y condiciones**. Poner "no hay
devoluciones" es exactamente lo que convierte una queja en una sanción.

## 1 bis. Aviso de privacidad: qué debe decir (lista para redactar)

| Sección | Contenido obligatorio |
|---|---|
| Identidad | Nombre/razón social, RFC y **domicilio** del responsable |
| Datos que se recaban | Nombre, correo, teléfono, dirección, **geolocalización**, RFC, e **INE/CURP** del negocio — marcando cuáles se consideran sensibles |
| Finalidades **necesarias** | Crear el pedido, entregarlo, cobrar, facturar, atender devoluciones (no requieren consentimiento, pero sí informarse) |
| Finalidades **con consentimiento** | Mercadotecnia, promociones, estadísticas, mejora del servicio |
| Transferencias | Repartidor (dirección y teléfono del cliente), pasarela de pago, PAC de facturación, mensajería de correo |
| Derechos ARCO | Correo y medio para ejercerlos, **gratuitos**, con plazo de respuesta `[VERIFICAR término exacto con abogado]` |
| Cambios | Cómo se comunican y desde cuándo aplican |
| Conservación | Cuánto tiempo se guarda cada dato (ver abajo) |

**Tiempos de conservación propuestos (minimizar es lo que protege):**

| Dato | Se guarda | Por qué |
|---|---|---|
| Ubicación del repartidor durante la entrega | **30 días** y se borra | Sirve para disputas; después no aporta |
| Foto de entrega | **6 meses** | Prueba de entrega y contracargos |
| INE / CURP del negocio | **Mientras el negocio esté activo + 1 año** | Verificación; se borra al darse de baja |
| Pedidos y facturas | **5 años** | Obligación fiscal (`[VERIFICAR]` con contador, CFF art. 30) |
| Mensajes del bot | **90 días** | Mejora del bot; luego se anonimizan |
| Datos de tarjeta | **Nunca** (los tiene la pasarela) | PCI DSS |

Aviso **simplificado**: en cada punto donde se recaban datos (registro, checkout, alta de negocio) va
un texto corto con enlace al integral. Y se guarda **versión, fecha y hora de aceptación**.

## 8 bis. Quién emite qué factura (modelo intermediario)

| Operación | Quién emite el CFDI | A quién |
|---|---|---|
| Venta del producto | **El negocio** | Al cliente final |
| Comisión de la plataforma | **La plataforma** | Al negocio |
| Servicio de reparto (envío) | **La plataforma** | Al cliente (o al negocio, si lo paga él) |
| Mensualidad del plan | **La plataforma** | Al negocio |
| Retenciones de ISR/IVA | `[VERIFICAR]` con contador si el régimen lo obliga | — |

Consecuencia de diseño: la plataforma **no** debe timbrar el producto como si lo vendiera; si lo
hiciera, quedaría como vendedor frente al SAT y frente al consumidor.

## 5 bis. Repartidores: lo que aplica hoy y lo que aplicaría después

| Etapa | Quién reparte | Efecto legal |
|---|---|---|
| **Hoy (MVP)** | El **dueño de la plataforma**, con su moto | No hay relación laboral con terceros. Si te accidentas, no hay IMSS de plataforma: conviene seguro personal y casco |
| Etapa 2 | **"Socios" repartidores** que cobran por viaje | Cuidado: la reforma de plataformas considera relación laboral cuando la persona genera **al menos un salario mínimo mensual** en la plataforma; se deben pagar cuotas al IMSS |
| Etapa 3 | **Mensajería subcontratada** | Relación civil entre empresas; el proveedor responde por sus repartidores y por el efectivo |

Decisión pendiente del dueño (cuando llegue el momento): cuál de las tres figuras usa al crecer.
**No hay que resolverlo hoy**, pero el sistema ya soporta `modelo_reparto` por zona.

## 8 ter. Checklist legal antes de abrir (con estado)

| Documento | Estado |
|---|---|
| Aviso de privacidad integral | ⏳ Por redactar (contenido ya definido arriba) |
| Aviso de privacidad simplificado | ⏳ Por redactar (3 versiones: registro, checkout, alta de negocio) |
| Términos del comprador | ⏳ Por redactar (incluye retracto, garantía 90 días, envíos, disputas) |
| Términos del negocio | ⏳ Por redactar (planes, comisión, contenido prohibido, baja) |
| Política de devoluciones y reembolsos | ✅ Definida en `18-devoluciones-y-garantias.md` |
| Política de cookies | 🟡 Solo si se usan analíticas de terceros; con analítica propia no hace falta banner |
| Contrato con repartidores | ⏳ No aplica hoy (reparte el dueño) |
| Aviso de seguridad y plan de incidentes | ✅ Definido en `10-...md` §9 |

## 🗣️ Comentarios del dueño (ronda 2)

**«Solo lo legal»** y **«que el vendedor y el cliente sepan de una»** → aplicado: categorías reguladas
cerradas, devoluciones visibles antes de comprar (doc 18), retracto con flujo (§2 bis) y aviso de
privacidad con tiempos de conservación (§1 bis).

## 📌 Pendientes para cerrar este documento

- [ ] **Revisión con abogado y contador** (pendiente real, no se puede resolver por documentación):
      retracto en perecederos pagados con tarjeta, si el régimen obliga a retener ISR/IVA, plazo
      exacto de respuesta ARCO y plazo de conservación fiscal.
- [ ] Decidir la figura de reparto al crecer (dueño → socios → mensajería).

**Estado: 🟡 ABIERTO** — depende de abogado/contador, no de decisiones de producto.
