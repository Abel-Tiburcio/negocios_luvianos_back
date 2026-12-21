# 14 — Registro de decisiones

Este es el **índice maestro**: toda decisión tomada o pendiente, con su estado y el documento donde se
aplicó. Si algo aquí contradice a otro documento, **manda el documento del tema** y aquí se corrige.

## Cómo se lee

| Símbolo | Significado |
|---|---|
| ✅ | Decidida y aplicada en los documentos |
| 🟡 | Decidida en parte; falta un dato o una aprobación |
| 🔴 | Abierta: espera tu respuesta |

**Sobre la numeración:** las decisiones **1 a 42 no existen** como números (al inicio se registraban por
tema, sin número). La numeración empieza en **43** y hoy va en **72**. Las decisiones antiguas se citan
por su tema y están en el §3.

---

## 1. Decisiones ABIERTAS (esperan tu respuesta)

| # | Tema | Qué falta | Documento |
|---|---|---|---|
| **43** | **Cifras finales de planes y tarifas** | ✅ **CERRADA (05-12-2026): planes por capacidad** — Gratis $0/8% · Básico **$170**/5% · Intermedio **$320**/4% · Pro **$520**/2% · Ultra **$900**/0%, con prepago **−10%** (6 meses) y **−20%** (12 meses) sobre lista. La escalera B y el +25% quedan **sin efecto** | `07-...md` §26; `36-...md` §4 |
| **44** | **Quién paga la comisión de la pasarela** (3.6% + $4) | ✅ **CERRADA**: la **absorbe el negocio** como línea visible en su corte; la plataforma **incentiva SPEI y efectivo** para no pagarla | `07-...md` §18; `09-...md` |
| **70** | Entornos en la PC del dueño | 🟡 Confirmado: **DEV y QA en la PC sí**; PROD en casa solo con los 9 requisitos. Equipo: i5-10400F, 16 GB, Linux vacío + 2 TB con Windows | `35-infraestructura-casera.md` §4 y §7 |
| **71** | Varios proyectos en la misma PC | Elegir **Docker + Traefik + subdominios** (recomendado) o **Proxmox con un contenedor por proyecto**. Faltan 5 datos (§8) | `35-...md` §8 |

---

## 2. Decisiones CERRADAS (numeradas)

| # | Decisión | Documento |
|---|---|---|
| 47. Motor de base de datos | ✅ **DECIDIDA: PostgreSQL** (el dueño confirmó: «nos quedamos con postgres sql, los demás eran solo dudas»). Esquemas por servicio, RLS y PostGIS | `06-modelo-de-datos.md`, `27-...md` §4 |
| 48. Descuento por completar datos | ✅ **DECIDIDA**: envío $50 → $35 con foto de fachada + entre calles + referencia; no se descuenta por seguir redes | `17-cotizador-y-cobro-envio.md` |
| 49. Código de recolección | ✅ **DECIDIDA**: sí, dos códigos (negocio→repartidor y repartidor→cliente) | `04-requisitos.md` RF-U03 |
| 50. Soporte con bot y SLA | ✅ **DECIDIDA**: bot primero; escalamiento a admin con **respuesta ≤4 h hábiles** (Lun–Sáb 9–19) | `04-requisitos.md` RF-U05 |
| 51. Invitado con carrito | ✅ **Decidido**: el invitado llena carrito y al pagar se registra; selector cliente/negocio/repartidor; admin en URL aparte | `04-requisitos.md` RF-W01 a W03 |
| 52. Roles por negocio | ✅ **Decidido**: el dueño crea roles dentro de su negocio, con techo (sin dinero ni permisos de plataforma) | `29-...md` §2 |
| 53. Asignación de reparto | ✅ **Decidido**: se notifica a los disponibles y el primero que acepta se queda; a los 10 min asigna el admin | `04-requisitos.md` RF-W05 |
| 54. Terminología | ✅ **Decidido**: `producto` agrupa **artículos** (no "variantes"); cada artículo con SKU y stock | `06-...md`, `04-requisitos.md` RF-C06 |
| 55. Canal del código de entrega | ✅ **Decidido**: por **correo**; WhatsApp/SMS opcional y de pago | `08-...md` §6 |
| 56. Foto de entrega | ✅ **Decidido**: opcional; obligatoria solo arriba de umbral (propuesta $500) y en fletes | `08-...md` §7 |
| 57. Impago de suscripción | ✅ **Decidido**: 5 días de gracia → suspensión → baja de calificación → aviso en panel y correo | `04-requisitos.md` RF-G13 |
| 58. Baja total por fallecimiento | ✅ **Decidido**: la persona o un familiar con acta puede solicitar la baja total; se conservan solo registros fiscales | `04-requisitos.md` RNF-05 |
| 59. VPS definitivo | ✅ **DECIDIDA: VPS-2 de 8 GB (~€11 ≈ $236/mes)**, con **QA encendido solo al probar**. El $600 anterior era estimación sin fuente | `07-...md` §19; `27-...md` §6 |
| 60. Geometría de zonas | ✅ **Decidido**: **círculos** por banda (con excepciones manuales); polígono solo cuando el círculo incluya zonas imposibles | `08-...md` §1 quater |
| 61. "Aprovecha el viaje" | ✅ **Decidido**: descuento de envío cuando ya hay un viaje a esa banda/ventana ($30 → $20); lo absorbe la plataforma; nunca por debajo de la gasolina ni acumulable | `08-...md` §11 |
| 62. Calificaciones: quién y quién las ve | ✅ **Decidido**: **negocio = público** (lo califican cliente y repartidor); **repartidor y cliente = internos** (solo admin: sirven para asignar paquetes y dar privilegios); **todo anónimo**; 1 por pedido, editable 48 h; sin comentario público hasta 3 calificaciones; doble ciego 7 días | `09-...md` §13; `10-...md` §5 |
| 63. Seguimiento del repartidor | ✅ **Decidido**: MVP con estados + última ubicación cada 60 s solo durante `EN_RUTA`; mapa en vivo en fase 2; se borra a los 30 días | `09-...md` §12 |
| 64. Entrada al sistema | ✅ **Decidido**: correo + contraseña (Argon2id) **o código por correo**; 2 pasos obligatorio solo para admin; bloqueo progresivo; sin login social en el MVP; invitado puede llenar carrito pero debe crear cuenta al pagar | `10-...md` §1 bis |
| 65. Negocio pendiente de aprobación | ✅ **Decidido**: el negocio no aparece en el catálogo hasta que el admin revise sus datos (N2) | `10-...md` §1 bis |
| 66. Retracto (art. 56 LFPC) | ✅ **Decidido el diseño**: botón "Quiero devolver" 5 días hábiles, negocio responde en 48 h, reembolso en 10 días hábiles; perecederos pagados de contado **no** aplican (excepción legal) | `11-...md` §2 bis |
| 67. Quién factura | ✅ **Decidido**: el **negocio** factura el producto al cliente; la **plataforma** factura comisión, envío y mensualidad | `11-...md` §8 bis |
| 68. Conservación de datos | ✅ **Decidido**: ubicación 30 días, foto 6 meses, INE mientras esté activo +1 año, mensajes del bot 90 días, pedidos 5 años | `11-...md` §1 bis |
| 69. Prepago 1/6/12 meses | ✅ **DECIDIDA (opción A)**: 1 mes = precio lista (**+25%**), 6 meses **−10%**, 12 meses **−20%**; el año queda al precio mensual anterior. Cancelación anticipada: se devuelve lo no usado **a precio de lista** | `07-...md` §22 |
| 70. Entornos en la PC del dueño | ✅ **CERRADA (05-12-2026)**: **DEV y QA en la PC**; **PROD en el VPS**. PROD en casa **NO** (queda documentado con sus 9 requisitos por si algún día se quiere). Equipo: i5-10400F, 16 GB, Linux vacío + 2 TB Windows | `35-...md` §4 y §7 |
| 71. Varios proyectos en la misma PC | ✅ **CERRADA**: **Docker + Traefik por proyecto** con subdominios, usuario y carpeta propios; Proxmox solo si algún proyecto necesita otro sistema operativo | `35-...md` §8 |
| 110. Alta de negocio | ✅ **DECIDIDO**: "Quiero vender" en **3 pasos** (datos · domicilio/horario/zonas · plan), con barra de progreso, validación al momento y **guardado parcial**; objetivo menos de 5 minutos. Sin CLABE ni INE en ese flujo | `41-...md` §3.4 |
| 109. Foto del vehículo | ✅ **DECIDIDO**: **recomendada pero no obligatoria** para aprobar al repartidor en el MVP | `41-...md` §2.4 |
| 127. Rechazo de pedidos | ✅ **DECIDIDO**: el negocio puede rechazar, pero **el motivo es obligatorio siempre** (8 motivos en lista cerrada + texto libre si es "OTRO"). Alimenta la tasa de rechazo, un reporte por zona y la ayuda al negocio | `45-...md` §1.8 |
| 126. Dinero que ve el negocio | ✅ **DECIDIDO**: el dueño ve **solo dos números** por pedido — **lo que pagó el cliente** y **lo que le cayó a él** — más su corte. **No** ve el desglose de comisión ni el margen de la plataforma. `[PENDIENTE]` si en el corte se muestra el % del plan | `45-...md` §1.7 |
| 136. Cuenta de admin vs cuenta de negocio | ✅ **DECIDIDO: B** — cuenta **aparte** para el negocio, con un **segundo celular** del dueño (un teléfono = una cuenta). El admin aprueba esa cuenta desde el panel | `52-...md` §4; `51-...md` §8 |
| 135. Primer admin | ✅ **DECIDIDO**: **no hay registro público de admin**; el primero se crea **una vez** con `infra/scripts/crear-admin.sh` (se niega si ya existe uno), con **2 pasos obligatorio**; recuperación solo por servidor/Tailscale. Su negocio propio se **auto-aprueba** y queda auditado | `52-...md` |
| 134. Cómo se asigna el rol | ✅ **DECIDIDO Y EXPLICADO** (doc 51): todos entran como **comprador** (automático); **vender** y **repartir** se **solicitan desde la app** y el **admin** los aprueba; **empleado** lo asigna el **dueño** invitando; el menú solo dibuja lo aprobado | `51-...md` |
| 133. Orden de construcción de `usuario` | ✅ **DECIDIDO**: primero `usuario` (no `negocio`): ficha de tabla (39) → **dominio** (50) → casos de prueba (49) → puertos y casos de uso → persistencia/Flyway → API | `50-...md`; `40-...md` §0 ter |
| 132. Precios configurables | ✅ **DECIDIDO**: **ningún precio en el código**; todos en `configuracion` **versionada** y editables desde **una pantalla** (planes, comisiones, bandas, recargos, descuentos, fletes, umbrales, límites, costos internos y bot), con motivo obligatorio, historial y vista de impacto | `48-...md` |
| 131. Jerarquía y acceso consentido | ✅ **ADOPTADO** el modelo del proyecto de la tortillería: 5 niveles que ven **hacia abajo y nunca al lado**; el admin **no** entra a datos sensibles sin **código del dueño** o **orden de autoridad con folio y juez**; auditoría que **nadie** puede borrar (2 años); tabla de sensibilidad con 🔑/⚠️/👁 | `47-...md` |
| 130. Inmutabilidad de plantillas | ✅ **DECIDIDO**: las plantillas del **sistema son inmutables**; para personalizar se **duplica** (copia del negocio) o se usan **ajustes individuales**. Nunca se modifica el perfil que usan otros | `44-...md` §3 bis y §10; `46-...md` §13 bis |
| 128. Formato de perfiles | ✅ **ADOPTADO** el formato del proyecto de la tortillería: una **ficha por perfil** con ✅ HACE / 👁 VE / 🔑 con llave / 🚫 NO VE / 🚫 NO HACE + tabla resumen imprimible | `46-...md` |
| 129. Diferencias con la tortillería | ✅ **DEFINIDAS 8**: sin báscula (zonas y horario en su lugar) · repartidor activo desde v1 · dueño ve solo 2 números · rechazo con motivo obligatorio · perfil "solo consulta" · nodos para operador/admin · fletes reservados · el dueño ve auditoría de su negocio | `46-...md` §13 |
| 125. Dueños por negocio | ✅ **DECIDIDO**: **un solo dueño** por negocio; es quien crea los perfiles y permisos de sus empleados. La propiedad se puede **transferir** (una vez, con confirmación por correo y auditoría) | `45-...md` §1 |
| 122. Repartidores | ✅ **CORREGIDO**: los repartidores son **de la plataforma**, no de un negocio; no existe perfil "repartidor del negocio" | `44-...md` §3.1; `45-...md` |
| 123. Datos personales del empleado | ✅ **DECIDIDO**: el dueño administra la relación laboral (nombre, rol, permisos, estado, último acceso) y **NO ve** correo personal, compras como cliente, INE, sesiones, calificación interna ni chats | `45-...md` §1.3 |
| 124. Perfiles uno por uno | ✅ **DECIDIDO**: se detallan **uno por uno**, empezando por **Dueño del negocio**; el resto queda en borrador hasta su turno | `45-...md` §1-§10 |
| 119. Perfiles por default | ✅ **DISEÑADOS**: 5 de negocio (dueño, encargado, cajero, repartidor del negocio, solo consulta), 5 de plataforma (admin, operador, cobranza, soporte, repartidor) y 1 de cliente | `44-...md` §3 |
| 120. Plantillas propias | ✅ **DECIDIDO**: el negocio puede **duplicar** una plantilla del sistema, ajustarla y asignarla a su gente (hasta 5 propias); la del sistema no se toca | `44-...md` §5 |
| 121. Ajustes por persona | ✅ **DECIDIDO**: permisos **extra** + **negados** por asignación (los negados ganan), con **motivo obligatorio**, posibilidad de **caducidad** y **auditoría**; se calculan en el servidor, no en el token | `44-...md` §4 y §7 |
| 115. Código de acceso | ✅ **DECIDIDO**: lo **genera el dueño** en su panel con alcance, **vigencia 15 min** (máx. hoy 23:59) y **1 uso** (máx. 3); se guarda **solo el hash SHA-256** y es **sólo lectura** | `42-...md` §4.1; `43-...md` §4 |
| 116. Catálogo de acciones | ✅ **CERRADO v1**: 40 acciones en 8 grupos; los roles se definen por acciones, no por pantallas | `43-...md` §6 |
| 117. Caducidad de datos | ✅ **DECIDIDO**: el negocio ve el teléfono/dirección del cliente **solo durante el pedido**; al cerrarlo, deja de verlos. El repartidor los ve solo mientras dura su entrega | `43-...md` §5 |
| 118. Rol `soporte` | ✅ **AÑADIDO** a los roles de plataforma (además de `operador` y `cobranza`) | `43-...md` §1 |
| 111. Direcciones del cliente | ✅ **DECIDIDO**: hasta **5 direcciones**, una principal | `41-...md` §2.1 |
| 112. Jerarquía de permisos | ✅ **DISEÑADA**: 4 universos (plataforma, negocio, comprador, repartidor), alcance PLATAFORMA > NEGOCIO > PROPIO, **hacia abajo sí y hacia arriba nunca**; los permisos se deciden por el **contexto activo**, no por la persona | `42-...md` §1-§2 |
| 113. Acceso a datos sensibles | ✅ **DISEÑADO**: nadie entra "porque quiere". Se necesita **llave**: código que el sistema manda al **dueño del negocio** (30 min, solo lectura, con aviso) u **orden de autoridad** registrada con documento. Todo queda en auditoría | `42-...md` §4 |
| 114. Menú configurable | ✅ **DISEÑADO**: tabla `pantalla` (clave, ruta, permiso requerido, contexto, orden); el menú del front se arma desde ahí, no a mano | `42-...md` §5 |
| 108. CLABE del negocio | ✅ **DECIDIDO**: se pide **antes del primer pago**, no para aprobar el negocio. Sin CLABE no se le puede liquidar, pero sí puede publicar y vender | `41-...md` §2.2 |
| 107. Nombre y apellidos | ✅ **DECIDIDO**: **nombre y apellidos obligatorios desde el registro** (no se piden después) | `39-...md` §2; `41-...md` §2.1 |
| 105. Intentos de acceso | ✅ **DECIDIDO**: **5 intentos → 15 min**; **10 → 1 hora + captcha**; todo configurable en `configuracion` | `39-...md` §7 y §11 |
| 106. Datos por rol | ✅ **DISEÑADO**: la cuenta base es igual para todos (nombre, teléfono, correo, contraseña); los datos de negocio, repartidor o transportista se piden **solo al solicitar ese rol** y se aprueban | `41-...md` §2 |
| 104. Modo de pruebas | ✅ **DECIDIDO**: configuración por entorno (en DEV/QA `captcha_siempre=true`, umbrales de 1 intento y bloqueo de 0 min), 8 **cuentas semilla** con roles fijos y claves de prueba del captcha. **No puede activarse en producción** (prueba automática que lo impide) | `39-...md` §11 |
| 102. Correo y teléfono | ✅ **DECIDIDO (revisado)**: **los dos son obligatorios** en el registro. El correo se mantiene porque es el canal **gratis** del código de entrega (decisión 55 no cambia); el teléfono se confirma por SMS una vez y sirve para entrar y para que el repartidor llame. El correo se puede cambiar | `39-...md` §10 |
| 103. Una sola app con roles | ✅ **DECIDIDO**: **una sola aplicación** con selector de modo (Comprar / Mi negocio / Repartir). Los roles nuevos (vender, repartir) se **solicitan y se aprueban**; el admin usa `admin.` aparte con 2 pasos | `03-...md` §10 |
| 101. Fecha de nacimiento | ✅ **DECIDIDO**: **opcional**; se exige solo al comprar en categorías restringidas y ahí se valida la edad mínima. No se muestra en el perfil | `39-...md` §2 |
| 100. Teléfono del usuario | ✅ **DECIDIDO**: **obligatorio desde el registro**, confirmado por **código SMS**; un solo número para todo (si cambia, se actualiza en sus datos); **un teléfono = una cuenta activa** | `39-...md` §2 y §9 |
| 99. Orden de construcción | ✅ **DECIDIDO**: 1) ficha de la tabla → 2) **dominio** (entidades, objetos de valor, reglas) → 3) pruebas de dominio → 4) puertos y casos de uso → 5) adaptador JPA + migración Flyway → 6) API REST. El dominio **no** conoce la base ni Spring | `40-...md` §0 bis; `27-...md` §2 |
| 96. Estructura del proyecto | ✅ **APROBADA**: monorepo con `services/` (hexagonal en 3 capas, clean code, DDD), `web/` (4 apps Angular), `infra/` y `docs/`. Aplica **solo** las arquitecturas ya documentadas (doc 27) y se arranca **únicamente con `usuario`** | `40-...md` §0, §0 bis y §1 |
| 97. Separar dominio de persistencia | ✅ **APROBADO**: `domain/Usuario` (reglas, Java puro) separada de `UsuarioJpa` (tabla) unidas por un mapeador. Es lo que manda la arquitectura hexagonal | `40-...md` §1.4 |
| 98. Pruebas del proyecto | ✅ **CERRADA**: obligatorias **contrato** y **aislamiento**; además las de prioridad **Alta**; 3 flujos E2E; el resto solo cuando el dueño lo pida. Casos en un documento por funcionalidad (`docs/49` + `docs/casos/`) | `40-...md` §3; `49-...md` |
| 95. Diseño de BD por tabla | **En curso**: se aprobó empezar el diseño por `identidad/usuario` (doc 39) antes de escribir entidades o migraciones. Siguen `negocio`, `catalogo`, `envios`, `pedidos`, `pagos` | `39-...md`; `13-...md` Fase 0.5 |
| 91. Dominio y subdominios | ✅ **DECIDIDO**: marca **Ruta Luvianos**; `rutaluvianos.com` principal (verificado libre 04-12-2026) y `ruta-luvianos.com` con redirección 301; subdominios `www`, `negocios`, `reparto`, `admin`, `api`, `estado`, `qa`, `nodos` | `38-...md` §1-§2 |
| 92. Convenciones de nombres | ✅ **DECIDIDO**: servicios con prefijo `rl-`; tablas y columnas **snake_case singular**; paquete Java `mx.rutaluvianos.<servicio>`; variables `RL_`; nodos `nodo-casa`, `nodo-vps-1`; versiones SemVer | `38-...md` §5-§11 |
| 93. Repositorio | ✅ **CERRADA**: **monorepo** `rutaluvianos` con `/services`, `/web`, `/infra`, `/docs` | `38-...md` §6 |
| 94. Nombre del bot | ✅ **CERRADA**: el bot se llama **Ruti** | `38-...md` §12 |
| 89. Datos del cliente | ✅ **Decidido**: la **cuenta del cliente vive en el plano de control** (es global); su pedido vive en el nodo del negocio, con **copia de la cabecera** en el control para que "Mis pedidos" funcione aunque el nodo esté caído | `37-...md` §0 bis |
| 90. Dónde va el plano de control | ✅ **Decidido**: al inicio **todo en la PC** (costo $0); al primer cliente de pago, el plano de control se muda a una **VPS-1**; los negocios se quedan en su nodo | `37-...md` §0 ter |
| 87. Métricas por nodo | ✅ **Decidido**: latido cada 30 s con CPU/RAM/disco/latencia/versión; historial de caídas con duración y causa; alertas a Telegram y correo diciendo **qué nodo se cayó y cuántos negocios afecta** | `37-...md` §5 |
| 88. Conexiones | ✅ **Decidido**: todo sale del nodo hacia afuera por túnel (sin abrir puertos); control→nodo con mTLS/token para revalidar; nodo→control con HMAC para eventos y latido | `37-...md` §2 |
| 84. Buscador con varios nodos | ✅ **Decidido**: el cliente ve **un solo buscador**; el plano de control guarda un **índice del catálogo**, se actualiza por eventos, se filtra por zona de cobertura y **se revalida contra el nodo dueño antes de cobrar** | `36-...md` §9 |
| 85. Nodo caído | ✅ **DECIDIDO**: si un nodo está apagado **no se muestra nada de él**; a los 2 min sin latido sus productos salen del buscador y vuelven solos al recuperarse. En una ficha ya abierta: "esta tienda no está disponible en este momento" | `37-...md` §6 |
| 86. Imágenes centralizadas | ✅ **Decidido**: miniatura (200 px) y tarjeta (600 px) **replicadas al centro**; el detalle (1,200 px) se sirve del nodo | `36-...md` §9.4 |
| 81. Planes por capacidad | ✅ **CERRADA**: planes atados a **dónde corre**: Gratis y Básico/Intermedio en la **PC**, Pro en **VPS compartida**, Ultra en **VPS propia**. Precios $0 / $170 / $320 / $520 / $900 | `36-...md` §3-§4; `07` §26 |
| 82. Un negocio = un nodo | ✅ **CERRADA**: cada negocio vive completo en **un nodo**; un **plano de control** en la nube guarda el índice del catálogo. Mudar de nodo = exportar/importar de noche | `36-...md` §2; `37-...md` |
| 83. Límites por plan | ✅ **DECIDIDO (opción A)**: 10/40/100/300 productos y **50 / 500 / 1,500 / 5,000 unidades** de stock; imágenes 1/3/5/5/5 por producto | `36-...md` §4 |
| 79. Reglas de fletes | ✅ **Decidido**: anticipo **100%** retenido hasta OTP; **3 de cada 5** cancelaciones = suspensión; comisión 12–15%; sin seguro de plataforma en fase 2; calificación interna anónima | `22-...md` §8.1 |
| 80. Modelo de fletes desde el día 1 | ✅ **Decidido**: crear `servicio`, `transportista`, `vehiculo`, `solicitud_flete`, `oferta_flete` y `viaje` desde el inicio, aunque la función se active en fase 2 | `22-...md` §8.2 |
| 76. Precio de evento | ✅ **Decidido**: tabla `precio_evento` **por artículo**, puede subir o bajar, vigencia automática, se muestra el precio normal tachado, la comisión se calcula sobre el precio cobrado y no se puede fingir un descuento | `19-...md` §6.1 |
| 77. Campañas por suscripción | ✅ **Diseñado**: recordatorios a 30/15/7 días, carga de precios de evento, banner y publicidad según plan *(los números por plan se aprueban con la 43)* | `19-...md` §6.2 |
| 78. Expo Feria Luvianos | ✅ **Verificada** del **12 al 20 de diciembre** (2026) en dos fuentes; es el pico del año. Confirmar cada año con el ayuntamiento | `19-...md` §7 |
| 73. Migración P1→P2 | ✅ **Decidido**: JSON por **API REST** con el contrato de P2; los **artículos van dentro de su producto**; ensayo en seco y rechazo por fila | `16-...md` §12.1 |
| 74. Venta en mostrador | ✅ **Decidido**: se registra siempre; descuenta stock; **no** genera envío ni comisión; se espeja al otro sistema para reportes | `16-...md` §12.2 |
| 75. Dueño del dato por SKU | ✅ **Decidido**: precio y stock de SKUs nacidos en P1 = **P1**; peso/medidas/categoría/imágenes = **P2**; pedidos y entregas = **P2** | `16-...md` §12.3 |
| 72. Orden de arranque | ✅ **Decidido**: antes de escribir código se diseña la **base de datos** (diagrama + ficha por tabla en español) y el dueño la aprueba; después gateway, identidad y catalogo. Cada fase cierra con funciona + se entiende + se aprueba | `13-...md` §0 y Fase 0.5 |

---

## 3. Decisiones registradas sin número (fundacionales y operativas)

Estas se tomaron antes de numerar. Se citan por su tema.

| Tema | Decisión | Consecuencia documentada |
|---|---|---|
| Modelo comercial | **Híbrido**: la plataforma es **intermediaria** para productos de terceros **y además vende** (productos propios) | Hay dos tipos de vendedor en el catálogo (`TERCERO` / `PROPIO`); la responsabilidad y la factura cambian según el tipo. Ver `06-modelo-de-datos.md` |
| Reparto | **Lo hace el dueño** al inicio; los otros modelos quedan configurables para después | El costo por envío es tiempo + gasolina del dueño; hay techo de capacidad real (ver `07-monetizacion-y-precios.md`) |
| Envíos incluidos | Sí, **por plan y por zona**, con límite mensual (ej. 5) y **peso máximo por bulto**; lo extra se paga | Los envíos incluidos son costo variable: se recalcula el margen con costos medidos |
| Monetización | Primero **enganchar** negocios y clientes; precios se ajustan al crecer | Plan de entrada barato, pero **con topes duros** de envíos y peso |
| Cobertura | Solo local por ahora; municipios y zonas **configurables** (sin definir) | Zonas como datos, no como código |
| Visibilidad | Los planes mayores tienen **prioridad en el listado**, pero **con piso de reputación**: pagar más no compensa malas referencias | Regla de ranking con exclusión por calificación (ver `04-requisitos.md`, módulo K) |
| "Además vende" | Aclarado: **intermediaria para todos**; el negocio del dueño es un inquilino `PROPIO` que se integra **por API REST** (key por negocio) y **paga su suscripción** | Nuevo documento `15-api-publica.md`; campos `modo_integracion` y tabla `api_key` |
| ~~VPS Opción B: b3-8 ($806/mes)~~ | ❌ **SUPERADA por la decisión 59**: se contrató **VPS-2 de 8 GB (~$236/mes)** con QA encendido solo al probar | `07-...md` §19; `27-...md` §6 |
| Costo de la pasarela | **Hallazgo**: la tarjeta cuesta ~6.1% de la venta, más que la comisión de los planes Básico/Negocio/Pro. Propuesta: **pasarlo al negocio** como línea en el corte (opción A) e incentivar SPEI/efectivo | `07-monetizacion-y-precios.md` §18 |
| Confianza por monto (corregido) | El efectivo se desbloquea por **monto acumulado** comprado ($1,500 / $5,000 / $15,000) + entregas completadas y sin incidentes; nunca por número de pedidos. 5 chicles no desbloquean $5,000 | `10-seguridad-y-confianza.md` §5 ter |
| Escalera para Luvianos | **Propuesta**: Gratis 8% · Básico **$100/4%** (conviene desde $2,500) · Negocio $300/2% · Pro $700/0%. Sustituye la de $300/$600/$1,200 que exigía $10,000 de ventas | `07-monetizacion-y-precios.md` §17 (pendiente aprobar) |
| Imágenes | Doble compresión (front + back), 1,600 px, WebP q80, 3 tamaños y **EXIF eliminado**. El back nunca confía en el front | `23-stack-y-recursos.md` §4 bis |
| Botón de pánico | `emergency.sh` con 6 niveles (mantenimiento, congelar dinero, pausar reparto, escalar a cero, aislar, restaurar), auditado y con aviso por Telegram | `26-seguridad-servidor-accesos.md` §9 |
| Calificación de transportistas | Se califican como un repartidor; cancelaciones repetidas reducen viajes; viaje sin OTP/evidencia no se le paga | `22-fletes-y-transportistas.md` |
| Ficha de Google | Se vende como servicio extra (crear/administrar ficha y reseñas). **No** se prometen estrellas en Google; reseñas autoservidas prohibidas `[VERIFICAR]` | `10-seguridad-y-confianza.md` §5 quater |
| Cliente que no llega (no-show) | 1.ª vez aviso, 3.ª en 90 días restricción; solo con evidencia (hora/aviso). Si el negocio cambió la hora, la culpa es del negocio | `08-envios-y-logistica.md` §8 bis |
| Configuración por niveles | Cuatro niveles (global, municipio/zona, plan, negocio) en una tabla `configuracion` con prioridad; **nada de precios o límites en el código**; cambio efectivo en < 1 min y auditado | `29-configuracion-permisos-campanas.md` §1 |
| Permisos | Roles + **permisos por scope**, validados en gateway, servicio y base (RLS). Soporte no mueve dinero; repartidor solo ve lo asignado | `29-...md` §2 |
| Campañas | Modelo completo: `evento`, `campana`, `cupon`, `paquete_temporada`. Vigencia automática, prioridad, reporte por campaña y **paquete de temporada vendible** | `29-...md` §3; calendario en `19-calendario-comercial.md` |
| Pruebas | Obligatorias: **contrato entre servicios** y **aislamiento entre negocios**. Las demás (unitarias, integración, E2E) solo cuando el dueño lo pida | `27-...md` §7; `AGENTS.md` regla 11 |
| Despliegues | **Todo por CI/CD workflows de GitHub Actions** (ci, release→QA, promote-prod con aprobación, rollback, security, nightly). Cero SSH a producción; GitHub guarda el historial de cada ejecución | `28-...md` §12 |
| Flujo dev→qa→prod | Se desarrolla y prueba en la **PC**, se prueba en **QA** y solo si cumple se promueve a **PROD**, siempre con el **mismo artefacto** (mismo digest) | `28-promocion-entornos-y-registro.md` §1 |
| Registro de cambios | Todo queda registrado: commit, versión, digest de imágenes, migraciones, variables y **tabla `despliegue`** + `RELEASES.md`. Nada se cambia a mano sin anotarlo | `28-promocion-entornos-y-registro.md` §2–§10 |
| Arquitectura | **Microservicios desde el inicio** (decisión del dueño), con hexagonal + clean code + patrones, 3 entornos (dev/qa/prod), k3s en el VPS y GitFlow simplificado | `27-microservicios-arquitecturas-entornos-pruebas.md` |
| Tamaño de VPS | ✅ **Resuelta con la 59**: 8 GB (VPS-2). Microservicios no caben en 4 GB (un entorno ≈ 4.9 GB) | `27-...md` §6 |
| Spring Cloud | Solo lo necesario: se usa **Spring Cloud Gateway** (microservicios) y **Resilience4j**; nada de Config Server ni Eureka al inicio | `24-...md` §16; `27-...md` §3 |
| Seguridad del servidor | SSH solo con llaves, root deshabilitado, UFW (22/80/443), fail2ban, actualizaciones automáticas, PostgreSQL/MinIO sin puerto público, 2FA en todas las cuentas y alerta de login por Telegram | `26-seguridad-servidor-accesos.md` |
| Correo | Tres correos separados: dominio (Zoho), transaccional (Resend/SES) y alertas. **Nunca** enviar desde el VPS con SMTP propio al inicio; SPF/DKIM/DMARC obligatorios | `25-operacion-correo-respaldos-monitoreo.md` §1 |
| Respaldos | `pg_dump` diario + WAL, imágenes con restic, copia **fuera del VPS** (B2/S3), retención 7/4/12 y **prueba de restauración mensual**. RPO ≤ 24 h, RTO ≤ 2 h | `25-operacion-correo-respaldos-monitoreo.md` §2 |
| Monitoreo | UptimeRobot (externo) + Actuator/Prometheus/Grafana (interno) + Sentry; alertas a correo y **Telegram**; rutinas diaria/semanal/mensual | `25-operacion-correo-respaldos-monitoreo.md` §3 y §4 |
| Nginx | **Sí, es la puerta de entrada**: sirve la web, termina HTTPS, hace de proxy hacia la API y **redirige** `ruta-luvianos.com` y `www` al dominio principal (301) | `23-stack-y-recursos.md` §3 bis |
| Lista "revisar después" | Kafka, Terraform, Redis, CDN, motor de búsqueda, K8s, app nativa, balanceador y réplica de lectura quedan anotados con su disparador | `23-stack-y-recursos.md` §12 bis |
| Caché | **Sí, desde fase 1**: imágenes en Nginx/navegador, catálogo y configuración en memoria; precio y stock **se revalidan siempre** antes de cobrar | `23-stack-y-recursos.md` §5 ter |
| Kafka | **No por ahora: nos quedamos con outbox + webhooks.** Queda anotado en la lista de "revisar después" con su disparador (varios servicios o exigencia de un tercero) | `23-stack-y-recursos.md` §5 y §12 bis |
| Terraform | **No por ahora**: Compose + runbook con un solo VPS. Anotado para revisar al pasar a nube o a más de un servidor | `23-stack-y-recursos.md` §7 y §12 bis |
| CI/CD | **GitHub Actions**: build → test → análisis → imagen Docker → staging; producción con aprobación del dueño. `main` protegida | `23-stack-y-recursos.md` §6 |
| Imágenes | Máx. 5 MB de entrada; se redimensiona a 1,600 px, se generan 3 tamaños en WebP, **se elimina el EXIF** (GPS) y se guardan en MinIO con cuota por plan | `23-stack-y-recursos.md` §4 |
| Escalado | Vertical (b3-8 → b3-16) → separar base/imágenes → segundo VPS → K8s solo con varios nodos. Umbrales: RAM >80 %, CPU >70 %, disco >70 % | `23-stack-y-recursos.md` §8 |
| Acceso del repartidor | **Login propio** (usuario repartidor): solo ve las entregas asignadas a él | `03-roles-permisos.md`; RF-F13 |
| Ubicaciones | El **punto del negocio es público** (el cliente debe ubicarlo); el **punto del cliente** se revela al negocio al pagar y al repartidor al asignarse; el repartidor recibe **hoja de ruta con pin, referencia y teléfono**, disponible sin señal | `08-envios-y-logistica.md` §7 bis; RF-F11 y F12 |
| Configuración de horarios | El **admin** configura horario del reparto y recargos; **cada negocio** su propio horario. **Fuera de horario hay recargo y no aplican los envíos incluidos del plan** | `08-envios-y-logistica.md` §4 y §4 bis; `17-cotizador-y-cobro-envio.md` |
| Fletes (cargas grandes) | **Sí, como servicio aparte en fase 2**: transportistas independientes con auto/camioneta/camión, cotización por vehículo + km, comisión 12–15%. El modelo de datos se deja listo desde ahora | `22-fletes-y-transportistas.md` |
| Envíos de cortesía | **5 en el primer mes** del plan gratis, sujetos al límite de la moto (10 kg) | `07-monetizacion-y-precios.md` §11; RF-K10 y K11 |
| Documentación del dinero ajeno | Regla: **todo lo que no es nuestro se documenta; solo lo nuestro se declara**. Liquidación mensual + transferencia + evidencia por pedido + CFDI propio | `21-fiscal-y-dinero-de-terceros.md` §2 quinquies; requisitos RF-R01 a R06 |
| Negocios sin RFC | **Realidad de Luvianos: casi ninguno tiene RFC.** Plan propuesto: aceptarlos con contrato de intermediación y acompañarlos a inscribirse en el SAT (gratuito) en 3 meses; mientras, la plataforma solo factura su comisión y envío | `21-fiscal-y-dinero-de-terceros.md` §2 quater |
| Horarios | **Pedidos 24/7/365**; la **entrega a domicilio solo en horario configurable**. Fuera de horario → pedido programado | `08-envios-y-logistica.md` §4 |
| Dinero de terceros (SAT) | El cobro del producto es del negocio; se recibe en **cuenta concentradora** separada y se liquida con corte. Falta definir con contador: régimen (RESICO vs persona moral), CFDI de comisión y envío, y retenciones `[VERIFICAR]` | `21-fiscal-y-dinero-de-terceros.md` |
| Pedidos programados | **Sí**, con pago anticipado y entrega en el día/ventana elegida. El envío incluido se descuenta del **mes de la entrega**; si ya no le quedan, se avisa a negocio y cliente **antes de pagar** y el envío se cobra | `20-pedidos-programados.md`; requisitos RF-Q01 a Q08 |
| Calendario comercial | **Cargar todos los eventos del año** (fijos + movibles calculados) y usarlos en campañas y **paquetes de temporada vendibles en los planes**. Queda para integrarse al final | `19-calendario-comercial.md`; requisitos RF-P01 a P06 |
| Comisión por venta | **Escalera A**: Gratis 8% / Básico $300 5% / Negocio $600 3% / Pro $1,200 0% (números finales pendientes). Comisión solo sobre ventas de la plataforma, por pedido entregado, con aviso automático cuando conviene cambiar de plan | `07-monetizacion-y-precios.md` §15 y §16 |
| Categorías del catálogo | **Todo lo legal**, con árbol inicial de 17 categorías. Cerradas hasta permiso: medicamentos, alcohol, tabaco, suplementos con promesas de salud. Prohibidas siempre: pirotecnia, armas, animales vivos, dinero, documentos oficiales, falsificados | `05-catalogo-y-categorias.md` §4 bis |
| Nombre y dominio | **Ruta Luvianos** — `rutaluvianos.com` (principal, libre) + `ruta-luvianos.com` (respaldo/redirección) | `02-vision-y-alcance.md` §1 bis; `README.md` |
| Devoluciones | Política obligatoria y visible en términos y aviso de privacidad. **El cliente lleva el producto**; si pide que lo recojan, **él paga** el viaje. Si falla el negocio, el traslado se le descuenta | `18-devoluciones-y-garantias.md`; requisitos RF-O01 a O07 |
| Varios negocios por dueño | **Sí**, incluso en la misma localidad (cada uno con su plan). **Otro municipio = sin cobertura**; solo con un tercero subcontratado | `02-vision-y-alcance.md` §4 bis; `08-envios-y-logistica.md` |
| Subsidio del envío | **Pendiente por acuerdo**: se define después del plan. Regla vigente: **incluido hasta el cupo del plan; al agotarse lo paga el cliente** | `17-cotizador-y-cobro-envio.md` §8 y §9 |
| Cobro del envío | El sistema **cotiza** (banda de distancia + km + peso + vehículo) y **cobra antes** de preparar; el efectivo contra entrega solo si el cliente cumple requisitos. La cotización se congela 15 min | `17-cotizador-y-cobro-envio.md`; `04-requisitos.md` módulo N |
| Municipio piloto | **Luvianos, Estado de México**: rural, 28,822 hab., 164 localidades, cabecera con 8,704; CP 51440–51468. Zonas por **localidad** y tarifa por **banda de distancia** | `08-envios-y-logistica.md` §1 ter; `07-monetizacion-y-precios.md` §13 bis |
| Infraestructura inicial | **VPS-2 de OVH de 8 GB (~€11 ≈ $236/mes)**, con QA encendido solo al probar; DEV/QA en la PC del dueño. **Descartados**: b3-8 ($806) y b3-32 ($3,218) | `07-...md` §19; `35-...md` |
| Plan gratuito (v2) | Registro básico del negocio · **10 productos** · **10 unidades de stock total** · **envíos incluidos solo el primer mes** (cantidad configurable) · **sin posicionamiento** · bot 10 mensajes · comisión 8% · sin API. Del mes 2 en adelante el envío se cotiza y se cobra | `07-monetizacion-y-precios.md` §11; `04-requisitos.md` RF-K09 y K10 |
| Cupo del bot | Va en el **plan del negocio** (10 gratis / 200 / 500 / 2,000 / 5,000); el **cliente** tiene solo un **tope diario** de 10–20 mensajes. No se venden paquetes al inicio: el costo real es ~$0.007 MXN por mensaje | `07-monetizacion-y-precios.md` §12 |
| Comportamiento del bot | El bot **llena los filtros del buscador** con lo que el usuario pide ("busca medicinas" → categoría y atributos aplicados) y responde corto; nunca inventa productos | `04-requisitos.md` RF-D06/D06b/D06c; `05-catalogo-y-categorias.md` §5 |
| Puntos y modalidades de entrega | Los define **solo el admin** (domicilio, punto de recogida, retiro en negocio); negocio y cliente eligen entre lo habilitado | `08-envios-y-logistica.md` §1 bis; `04-requisitos.md` RF-F09/F10 |
| Peso y vehículo | **Moto por defecto: menos de 10 kg**; carro/camioneta configurable por el admin, con tarifa distinta por zona | `08` §2; `06-modelo-de-datos.md` tabla `vehiculo`; `07` §10 ter |
| Cobertura y zonas | **Por municipio → colonia** (catálogo oficial SEPOMEX + INEGI); mapa público que muestra **dónde se puede pedir** y el **pin de entrega**; sin cobertura ⇒ lista de espera | `08-envios-y-logistica.md` §1; `06-modelo-de-datos.md` tablas `municipio`/`colonia`/`zona_colonia`; `12-arquitectura-tecnica.md` §4 bis |
| Cobro de la mensualidad | **Varias formas**: transferencia, tarjeta o efectivo; el **efectivo para el negocio también se gana** con historial de pago puntual (ej. 3 meses) | `09-pagos-y-facturacion.md` §11; `04-requisitos.md` RF-G12 y RF-G13 |
| Orden del pago | **Primero paga, después se envía.** El efectivo contra entrega es un **privilegio por reputación** (con topes de monto y de pedidos), no el modo por defecto | `09-pagos-y-facturacion.md` §1 bis y §10; `04-requisitos.md` RF-G07 a G11; `10-seguridad-y-confianza.md` §5 bis |
| Pedido multi-negocio | **No**: un pedido = un negocio; el carrito con dos negocios genera dos pedidos con folio y OTP propios. **Sí** se permite agrupar el traslado en un solo viaje | `04-requisitos.md` RF-E10, RF-F07/F08; `06-modelo-de-datos.md` tabla `viaje`; `08-envios-y-logistica.md` sección 5 bis |
| Sincronización P1 ↔ P2 | **Plataforma 2 define el contrato**; migración P1→P2 validada contra ese contrato; **avisos de venta en ambos sentidos**; detalle pendiente (modo genérico) | `16-sincronizacion-catalogo-stock.md`, sección 10 |
| Alcance del API (día 1) | Cargar el **catálogo con los datos que el envío necesita** (peso y medidas incluidos) y **descontar stock en el sistema de origen** cuando se venda en la plataforma | Nuevo documento `16-sincronizacion-catalogo-stock.md`; requisitos del módulo M |

---

## 4. Dudas diferidas por acuerdo del dueño

No se cierran ahora; se revisan cuando estén cerradas las demás.

| # | Tema | Estado |
|---|---|---|
| P1 | Verificación de identidad (qué se pide al cliente y qué al negocio) | **Pospuesto** |
| P2 | Subsidio del envío por el negocio ("envío gratis") | **Pospuesto** (depende del plan) |
| P3 | Propina al repartidor en la app | Fase 2 |
| P4 | ~~Nombre del proyecto y dominio~~ | ✅ **Resuelto**: Ruta Luvianos (`rutaluvianos.com`) |
| P5 | Precios y límites de los planes pagados | **Pospuesto al final** (decisión 43) |
| P6 | Registro fiscal del vendedor (RFC, constancia, cuándo se exige) | **Pospuesto** (fase 1–3 meses) |

---

## 5. Las preguntas viejas (D1–D10): cómo quedaron

Se conservan aquí como historial, **ya resueltas**:

| # | Pregunta | Cómo quedó |
|---|---|---|
| D1 | ¿La plataforma vende o intermedia? | **Intermedia** el producto (el negocio es el proveedor) y **vende el servicio de reparto** |
| D2 | ¿Quién reparte? | **El dueño al inicio**, con su moto; los otros modelos quedan configurables |
| D3 | ¿Un pedido con varios negocios? | **No**: un pedido = un negocio; el traslado sí se puede agrupar en un viaje |
| D4 | Cupo del bot | Cuenta **por mensaje del usuario**, **10 al día** para el cliente, se renueva a medianoche; al agotarse se avisa y se ofrecen los filtros manuales |
| D5 | Zonas y precio de envío | **Círculos por banda A–D**, precio por distancia + peso + vehículo; ventanas configurables |
| D6 | Qué se puede enviar | **Moto: menos de 10 kg**; frágiles y refrigerados con recargo; lista de prohibidos en el doc 08 |
| D7 | Verificación de identidad | Comprador: correo y teléfono verificados. Negocio: revisión manual (N2). Se guarda **solo el resultado**, no la foto de la INE |
| D8 | Modelo de pago inicial | Transferencia + efectivo contra entrega (ganado por reputación); tarjeta fase 2; **límite de efectivo $800** |
| D9 | Suscripciones | Cobro manual al inicio; efectivo solo con historial; impago → **5 días de gracia y suspensión** |
| D10 | Alcance y nombre | **Luvianos, Edomex**; **Ruta Luvianos**. Falta definir la **figura legal** con el contador |

---

## 6. Sub-preguntas antiguas: también resueltas

| Sub-pregunta | Cómo quedó |
|---|---|
| "Además vende": ¿productos propios o de negocios? | El **negocio del dueño es un inquilino `PROPIO`** integrado por API, con su suscripción |
| "El envío se paga al final" | **No**: se cotiza y se cobra **antes**; el efectivo contra entrega es un privilegio |
| Límite de envíos incluidos: ¿por negocio o por zona? | **Por negocio**, y se reinicia el día 1 de cada mes; los pedidos programados descuentan del **mes de la entrega** |

---

## 📌 Pendientes de este documento

- [ ] Cerrar la **43** (cifras) y la **44** (pasarela) al final.
- [ ] Que el dueño elija **Docker+Traefik** o **Proxmox** (decisión 71).
- [ ] Confirmar la **figura legal** (persona física con actividad empresarial vs. persona moral) con el
      contador.

**Estado: 🟡 ABIERTO por diseño** — es el registro vivo; se actualiza con cada decisión nueva.
| 133 | Código de verificación | `docs/54` §6 | **Opción A aprobada 05-12-2026**: agregado `CodigoAcceso` + puerto `RepositorioCodigos`, vigencia por tipo (10 min login, 24 h correo, 30 min recuperar, 15 min código del dueño), 5 intentos | ✅ CERRADA |
| 134 | **Código del teléfono en el registro** | `docs/54` §6.9 | **Opción B aprobada 05-12-2026**: al registrar solo correo; el SMS se manda con el caso de uso `SolicitarCodigo`, con límite de 3 por hora y 10 por día por usuario y tipo | ✅ CERRADA |
| 135 | **Tabla `intento_login`** | `docs/55` §8 · `docs/39` §4.1 bis | Se crea tabla propia (no se usa la auditoría): se borra a las 24 h y se cuenta por **correo + IP** para que nadie bloquee la cuenta de otro | ✅ CERRADA (propuesta en doc 55, pendiente de tu visto bueno al programar) |
| 136 | **Oráculo por errores en `SolicitarCodigo`** | `docs/54` §6.9.9 | **Opción A aprobada 05-12-2026**: el endpoint sin sesión nunca revela el estado de la cuenta; bloqueada y cuota agotada responden neutro sin enviar. La explicación se da al entrar con contraseña | ✅ CERRADA |
| 137 | **Quién decide si una cuenta entra** | `docs/50` §13 · `docs/55` §5 | La decisión vive en el dominio: `puedeEntrar()` y `exigirEntradaPermitida()`. El caso de uso `IniciarSesion` deja de mirar `estado()` con `if` | ✅ CERRADA (a implementar en la entrega 3) |
| 138 | **Motivo de suspensión guardado** | `docs/50` §13 | `Usuario` guarda `suspensionEn` y `suspensionMotivo`; `reactivar()` los limpia; `reconstruir(...)` los acepta | ✅ CERRADA (a implementar en la entrega 3) |
| 139 | **`puedeVender` real** | `docs/50` §13 | Hoy devuelve `false` porque no existe `usuario_rol`; se conecta cuando entren los roles (entrega 3) | ✅ CERRADA (7a, decisión 200): `puedeVender` sale de `PermisosPorRol.hayRolDeNegocioVigente` |
| 140 | **Los intentos fallidos se cuentan por correo + IP** (también en el puerto) | `docs/55` §4 | `contarFallidos(correo, ip, desde)`. Contar solo por correo permitiría a un atacante frenar a la persona legítima | ✅ CERRADA |
| 141 | **Quitar el último `if` de estados de `SolicitarCodigo`** | `docs/50` §13 · `docs/54` §6.9.9 | El dominio gana `puedeRecibirCodigo()` (falso para `BLOQUEADO` y `BAJA`); el caso de uso solo pregunta | ✅ CERRADA (a implementar) |
| 142 | **`Usuario.reconstruir` con 25 parámetros** | deuda de calidad del revisor | Se cambiará por un objeto de parámetros (`DatosPersistidosUsuario`) cuando se escriba el adaptador de persistencia, que es quien lo llama | 🔴 ABIERTA (espera adaptador) |
| 143 | **Herramientas de la capa de datos** | `docs/56` §2 · `docs/23` | Maven con wrapper (`./mvnw`), Spring Boot 3.x **solo en adaptadores**, Flyway, PostgreSQL 16 y Testcontainers | ✅ CERRADA |
| 144 | **Pruebas contra PostgreSQL real** | `docs/56` §6 | Testcontainers; si Docker está apagado la prueba **se salta y se avisa**, nunca se finge que pasó | ✅ CERRADA |
| 145 | **Eventos de dominio y datos personales** | `docs/50` §14 | Llevan correo/teléfono; al construir el publicador (outbox) se enmascaran o no se registran en logs | 🔴 ABIERTA (espera outbox) |
| 146 | **`ultimo_acceso_en`** | `docs/56` §8 | Se crea cuando `IniciarSesion` lo escriba (requiere campo en `Usuario`); no antes, para no tener columnas que nadie llena | 🔴 ABIERTA |
| 147 | **Amendar `V1` solo antes de producción** | `docs/56` §8 | Una migración ya aplicada en producción **jamás** se edita: se corrige con `V2` | ✅ CERRADA |
| 148 | **`BLOQUEADO` exige motivo y `BAJA` no puede tener correo pendiente** | `docs/39` §2 · `docs/50` §3.3 · revisor 5a | Se añaden dos `CHECK` a la base: `chk_usuario_bloqueo_motivo` y `chk_usuario_baja_sin_correo_pendiente` | ✅ CERRADA |
| 149 | **Flyway con esquema fijo** | revisor 5a | `search_path` en `V1` **no sobrevive** a la migración siguiente: se fija `schemas`/`defaultSchema = identidad` en el plugin y en `Flyway.configure()`, o la V2 caería en `public` sin avisar | ✅ CERRADA |
| 150 | **Proveedores para arrancar** | `docs/57` | Dominio y DNS en **Cloudflare** (al costo, SSL incluido) · correo transaccional **Resend** (100/día gratis) · buzón **Zoho** · pagos **Mercado Pago** · mapas **MapTiler** · imágenes **Cloudflare R2** · monitoreo **UptimeRobot** | ✅ CERRADA (precios verificados 05-12-2026) |
| 151 | **Canal de mensajes** | `docs/07` · `docs/57` §6 | **Correo** por defecto; **WhatsApp** para lo urgente; **SMS solo como excepción** (cuesta $3.57 MXN por mensaje: los $300/mes son 84 mensajes) | ✅ CERRADA |
| 152 | **Marcador de teléfono anonimizado** | `docs/39` §3 bis · `docs/56` §9 | El real es `+520****0000`; el mapeador acepta también `0000000000` para no romper filas viejas | ✅ CERRADA |
| 153 | **Precisión de fechas** | `docs/56` §9 | Se trunca a microsegundos al mapear: PostgreSQL guarda µs y un `Instant` con ns cambiaría al ir y volver | ✅ CERRADA |
| 154 | **Carrera al registrar** | `docs/56` §9 | La violación de unicidad se traduce a `CorreoYaRegistrado`/`TelefonoYaRegistrado` (409), nunca 500 | ✅ CERRADA |
| 155 | **Bloqueo optimista** | `docs/56` §9 | Sin `@Version` por ahora: no hay operación concurrente que lo necesite; se añade cuando exista edición simultánea | 🔴 ABIERTA |
| 156 | **`guardar` no resucita lo cerrado** | `docs/56` §10 | Si la fila ya tiene `revocada_en`/`usado_en`, el adaptador **no los borra** aunque el objeto llegue abierto. Cierra el riesgo de que una sesión revocada vuelva a servir | ✅ CERRADA |
| 157 | **Cobertura del truncado a microsegundos** | `docs/56` §10 | Pruebas en los 4 mapeadores, no solo en 2 | ✅ CERRADA |
| 158 | **Red de cierres vs diseño de fondo** | `docs/56` §10.1 | **Opción (c) aprobada:** se mantiene `conservarCierres` **y** se añade `@Version` a `usuario`, `sesion` y `codigo_acceso` **antes del caso de uso de cambio de contraseña** (no cuando llegue el catálogo). Motivo: la red no protege el hash ni los contadores, y una copia vieja **reviviría la contraseña anterior** | ✅ CERRADA |
| 159 | **Quién reintenta ante un conflicto de versión** | `docs/59` §2 | El servidor **no** reintenta solo: devuelve **409 `DATOS_DESACTUALIZADOS`** y la app refresca y reintenta. Reintentar automáticamente podría repetir una acción que la persona ya no quiere | ✅ CERRADA |
| 160 | **NO compartir este backend con Tortillerías Luvianos** | **`docs/61`** (diagnóstico completo) · `docs/99` | Se revisó (05-12-2026) y se decidió **no** reutilizarlo, por 3 razones: (1) aquí **no hay API REST** todavía (0 controladores); (2) **no existe multi-negocio** (`negocio_id` no aparece en el código); (3) el modelo de auth es incompatible (tortillerías usa **Firebase Auth con claims** y reglas de Firestore; aquí hay **token opaco hasheado**). Además tortillerías ya tiene **161 pruebas en verde**: no se cambia algo que funciona por algo que aún no existe. Se reevalúa **solo** cuando exista la API REST completa (6a–6d) y solo para compartir la *identidad*, no el dominio | ✅ CERRADA |
| 161 | **Política de secretos y entornos** | `docs/60` | `.env` nunca se versiona; `.env.example` sí (solo nombres y valores de mentira); llaves y respaldos ignorados; las credenciales solo por variables de entorno | ✅ CERRADA |
| 162 | **Tres hooks de protección** | `docs/60` §4 | `candado-commit.py` (no commitear código sin revisión) · **`candado-secretos.py`** (no meter credenciales al repo) · **`protector-de-secretos.py`** (no imprimir credenciales). Probados con 25 casos | ✅ CERRADA |
| 163 | **Errores del framework web** | `docs/59` §2 | 404/405/406/JSON inválido tienen manejador propio y se responden en RFC 7807; el `Exception.class` queda solo para lo inesperado. Sin esto, un escáner genera 500 y ruido en las alertas | ✅ CERRADA |
| 164 | **URI malformada (`/v1/%zz`)** | revisión 6a | Tomcat responde su propio 400 en HTML antes de los filtros. Se resuelve **en la puerta** (Nginx) y se documenta; no se fuerza en el código | 🔴 ABIERTA (entrega de Nginx) |
| 165 | **Los 4 errores del framework que faltan** | `docs/59` §2 · revisión 6a-bis | Parámetro ausente o de tipo inválido → **400**; `Content-Type` no soportado → **415**; cuerpo grande → **413**. Entran en **6b**, cuando existan POST y parámetros reales | ✅ CERRADA (a implementar en 6b) |
| 166 | **`check-arquitectura.sh` no debe aprobar si falta el árbol** | revisión 6a-bis | Si no existe `$SRC/domain`, el script decía "arquitectura respetada ✅" y salía 0. Debe **fallar** | ✅ CERRADA (a implementar en 6b) |
| 167 | **Atomicidad del registro** | `docs/56` §11 · revisión 6b | Puerto `Transaccion` (`<T> T ejecutar(Supplier<T>)`), implementado con `TransactionTemplate` en el adaptador, envuelve `RegistrarUsuario`. El dominio y los casos de uso **nunca** llevan `@Transactional` | ✅ IMPLEMENTADA (235/66/67 verdes) |
| 168 | **Un solo consejo global para los errores del framework** | `docs/59` §2 | `ManejadorDeErrores` **extiende `ResponseEntityExceptionHandler`** y centraliza todo en `handleExceptionInternal`, en vez de 9 `@ExceptionHandler` a mano. Cubre excepciones futuras sin código nuevo y respeta cabeceras como `Allow` | ✅ IMPLEMENTADA (consejo único, 2 handlers) |
| 169 | **Outbox dentro de la transacción** | `docs/56` §11.1 | Cuando exista el outbox real, la fila del evento se escribe **dentro** de la misma transacción del cambio y se publica **después**. Si se guarda el dato y no el aviso, el aviso se pierde para siempre | ✅ CERRADA (a implementar con el outbox) |
| 170 | **Envolver los 3 casos que escriben dos veces** | `docs/56` §11 · revisión 6b-ter | `VerificarCorreo`, `ConfirmarTelefono` e `IniciarSesion` usan `Transaccion` **antes** de exponerlos por HTTP (entrega 6c) | ✅ CERRADA (a implementar en 6c) |
| 171 | **CORS denegado responde texto plano** | revisión 6b-ter | Un origen no permitido devuelve `403 Invalid CORS request` en texto plano, fuera del consejo MVC. No filtra nada; se envuelve en RFC 7807 **en la entrega de la puerta (Nginx)** porque ahí también se cortan los límites por IP | 🔴 ABIERTA (entrega Nginx) |
| 172 | **Los casos de uso NO son interfaces** | `docs/62` §1 · pregunta del dueño | Se quedan como **clases concretas** con un `ejecutar`. Motivo: un puerto de entrada solo se paga con **una segunda puerta** (bot/CLI) o con un decorador; hoy hay una sola implementación y la dependencia ya apunta hacia adentro. Se añadirán cuando llegue el bot | ✅ CERRADA |
| 173 | **Interfaces primero en todo lo nuevo** | `docs/62` §1 · `AGENTS.md` | Lo nuevo (casos de uso nuevos, servicios, adaptadores de salida) nace como **interfaz** en `application/port/`. Hook `interfaces-primero.py` lo bloquea. Exentos: DTO, `*Jpa`, mapeadores, controladores, configuración, arranque, excepciones | ✅ CERRADA · hook instalado y probado (17 casos) |
| 174 | **Puertos −10 y README de arranque obligatorio** | `README.md` · `docs/62` §6 · `docs/56` §12 | PostgreSQL **5423** y API **8070** (verificado: Tortillerías ya ocupa 5434 y 8080). Todo proyecto debe traer en su README: puertos, 3 comandos para levantar, una llamada real de ejemplo, tabla de problemas y dónde van las credenciales | ✅ CERRADA |
| 175 | **El puerto no lo vigila ninguna prueba** | revisión 6c | Mutar `application.yml` a 8080 deja la suite verde: añadir en **6d** una prueba que afirme `${IDENTIDAD_PUERTO:8070}` y el `5423` por defecto (para que el candado de puertos sea real y no solo documental) | ✅ CERRADA (6d) · `ConfiguracionDePuertosTest` (2 pruebas) |
| 176 | **Versionado de la API** | `docs/63` · `CHANGELOG.md` | Versión **en la ruta** (`/v1`); un campo se renombra **añadiendo** el nuevo y marcando obsoleto el viejo; `/v2` solo cuando no queden clientes; el dominio y los casos de uso **no** se versionan; un DTO por versión; `Deprecation`/`Sunset` (RFC 8594) con **6 meses** de gracia; la app soporta 2 versiones y la vieja recibe **426** | ✅ CERRADA |
| 177 | **`@PersistenceContext` se queda** | consulta del dueño (06-12-2026) | Los 4 repositorios usan **`@PersistenceContext`**: es el estándar de JPA, inyecta un **proxy compartido y seguro entre hilos** y es el único punto donde el proyecto usa inyección por campo. Se acepta la excepción por escrito (el resto de adaptadores sí usa constructor con `final`). Cambiarlo no aporta nada funcional | ✅ CERRADA |
| 178 | **JPA primero; SQL nativo solo por tipo de PostgreSQL** | `docs/64` §1-2 | Insertar/actualizar/leer: `persist`/`merge`/`find`. Consultas: **JPQL**. SQL nativo **solo** para `citext`, `inet` y `timestamptz`, siempre con `CAST` y con prueba que lo cubra (el bug de `citext` lo destapó una prueba) | ✅ CERRADA |
| 179 | **N+1 prohibido y con candado** | `docs/64` §5-7 · `AGENTS.md` | Toda relación nueva trae **prueba que cuenta consultas** (`getPrepareStatementCount`); umbral **1–3** por pantalla; `open-in-view: false` no se toca; el mapeador no pide datos que la consulta no trajo | ✅ CERRADA |
| 180 | **No se extiende `JpaRepository` en el adaptador** | `docs/64` §8 | El puerto tiene **6 métodos**; `save`/`findAll`/`getOne` esconden insertar vs actualizar, cargan tablas enteras y devuelven proxies. Si algún día hace falta, se usa una interfaz **privada** del adaptador y el puerto sigue estrecho | ✅ CERRADA |
| 181 | **Java 21 obligatorio (regla dura)** | `docs/65` · `AGENTS.md` · `check-java21.sh` | Prohibido concatenar (text block para consultas, `formatted`, `{}` en logs), `switch` con patrones, `instanceof` con patrón, `getFirst`/`getLast`, `.toList()`, `orElseThrow`, `record`/`sealed`. **El incumplimiento rechaza la revisión** | ✅ CERRADA |
| 182 | **Deuda Java 21: 56 puntos** | `check-java21.sh` | 16 `.get(0)` + 38 concatenaciones (10 pruebas / 28 producción) + 2 `Optional.get()` (ya comprobados con `isEmpty()`). **Pagada en 6e**: 0 violaciones, 388 pruebas intactas y el candado ya es paso bloqueante de `test-todo.sh` | ✅ CERRADA (6e) |
| 183 | **Login con correo mal escrito: 400 o 401** | `docs/59` §3.5 vs `docs/55` §5 | Hay contradicción entre documentos: `docs/59` pide **400 `PETICION_INVALIDA`** para formato inválido en `POST /v1/sesiones`; `docs/55` pide **401 `CREDENCIALES_INVALIDAS`** en el caso de uso para no revelar nada en la pantalla de entrada. En 6d se aplicó **400 en el borde** (`@Email`) y el caso de uso conserva el 401 si se invoca directo. El dueño tiene que decidir cuál queda como contrato | 🟡 ABIERTA |
| 184 | **Las rutas públicas ignoran el `Bearer`** | revisión 6d · `docs/59` §3.6 bis | Un token vencido o revocado **no** puede impedir `POST /v1/sesiones`, `POST /v1/codigos`, el registro, las verificaciones ni la salud: si no, la persona con el token caducado no podría volver a entrar. Probado con mutación (sin el arreglo: 401 en las dos) | ✅ CERRADA (6d-bis) |
| 185 | **El 429 dice `requiereCaptcha`** | revisión 6d (cerrada 06-12-2026) | El cuerpo del 429 lleva **`requiereCaptcha`** (`false` = solo esperar; `true` = además captcha). En los demás errores el campo no aparece. API **1.2.0** (campo nuevo, compatible) | ✅ CERRADA |
| 186 | **El 400 no señala el campo** | revisión 6d | §6 pide "400 con el campo señalado" y hoy el `detail` es genérico. Heredado de 6a/6b; se arregla cuando haya formularios en la web | 🔴 ABIERTA |
| 187 | **Estructura de paquetes y regla de nombres** | `docs/67` §6 · `AGENTS.md` | `persistencia` partida en `entidad/` · `mapeo/` · `repositorio/` · `soporte/`; `domain` en `modelo/` · `valor/` · `estado/` · `politica/` · `instantanea/`; `application` con `port/salida/` y `soporte/`. **La entidad JPA se llama `…Fila`**. Migración hecha: **405 pruebas intactas** y las 9 reglas de entonces en verde (hoy son **10**: ver 192) | ✅ CERRADA (migración 06-12-2026) |
| 188 | **Nada de vocabulario de base de datos en el dominio** | `docs/67` §4.1 | `DatosPersistidosUsuario` → `domain/instantanea/EstadoDelUsuario` y `exigirPersistido` → `exigirEstadoValido`. Se queda en el dominio (moverlo a `application/` rompería la regla de dependencia) pero nombrado como *instantánea del estado* | ✅ CERRADA |
| 189 | **Auditoría de arquitectura obligatoria en cada entrega** | `AGENTS.md` · `docs/auditoria-arquitectura.md` · `docs/prompts/01-…txt` | 10 comandos con salida real, tabla de cumplimiento guardada en el repo, y prohibición explícita de «se me pasó» / «lo di por hecho» (lo no comprobado se marca «NO VERIFICADO»). El prompt para otro proyecto lo lleva incrustado | ✅ CERRADA |
| 190 | **La clase de arranque vive en la raíz del paquete, no en `bootstrap/`** | migración 06-12-2026 | Spring Boot busca la configuración y arranca el *component scan* en el paquete de la clase `@SpringBootApplication`. Al moverla a `bootstrap/` **dejó de ver los adaptadores** y las pruebas `@WebMvcTest` fallaron con *"Unable to find a @SpringBootConfiguration"* (3 clases). Se queda en la raíz; a `bootstrap/` va solo el cableado (`ConfiguracionDeCasosDeUso`). La regla 9 del verificador acepta las dos formas | ✅ CERRADA |
| 191 | **Anotaciones de Spring: sí en el borde, cero en el núcleo** | código verificado 06-12-2026 | `@RestController` (7), `@Repository` (4), `@Component` (12), `@Configuration` (3) y `@Bean` (8) viven **solo** en `adapter/` y `bootstrap/`. En `domain/` y `application/`: **0**. **`@Service` no se usa nunca** (0): los adaptadores se registran con `@Component` y los casos de uso con `@Bean` en `ConfiguracionDeCasosDeUso` | ✅ CERRADA |
| 192 | **JWT + Spring Security (decidido por el dueño el 06-12-2026)** | `docs/70` | Se adopta **JWT HS256** para el acceso (**15 min en producción**, **12 h en QA/pruebas**) + **refresco opaco** en la tabla `sesion` (12 h / 30 d con «recordarme»), firmado con secreto por variable de entorno. Los 11 documentos que ya decían JWT quedan confirmados; el código se alinea. El «qa» no arranca si `ENTORNO=produccion` | ✅ CERRADA |
| 193 | **Los roles viven en `identidad`** | `docs/69` | Autorizar se decide en cada petición y la petición ya pasa por aquí; el dato es diminuto y da de baja junto con la cuenta. `negocio_id` se guarda **como referencia sin FK** (el negocio vive en otro servicio). Se descarta un servicio `permisos` aparte. `puedeVender` real y el catálogo de roles/acciones en **código** (el compilador verifica; sustituye a la tabla `permiso` del doc 39) | ✅ CERRADA (7a) |
| 194 | **Logout inmediato: lista negra en memoria (opción B)** | `docs/71` Parte 1 · dueño 06-12-2026 | Al cerrar sesión, el **acceso** deja de servir **en el acto**: el `sid` revocado se guarda en una lista en memoria con vencimiento igual al del token (15 min prod / 12 h qa). Cero consultas extra por petición. **Condición escrita:** con más de una instancia, la lista pasa a **Redis** (cada proceso tiene la suya). Se descartó consultar la base en cada petición (convertiría el JWT en un token opaco) | ✅ CERRADA |
| 195 | **Deudas menores de 7b-1** | revisión 7b-1 (H-01/H-05) | (a) las dos pruebas que hoy afirman «tras cerrar sesión el acceso sigue dando 200» **deben volver a 401** en 7b-2 (decisión 194) y su `@DisplayName` lo advierte; (b) falta prueba automatizada de «secreto ausente/corto» (hoy verificado a mano); (c) la vigencia del refresco está duplicada: constantes en `Sesion.java` **y** en `application.yml` — debe quedar solo en configuración; (d) el 403 de CORS es texto plano (inocuo: sin `ACAO` el navegador no lo lee) | ✅ CERRADA (7b-2): (a) volvieron a 401, (b) `ConfiguracionDeTokensJwtTest` cubre secreto ausente/corto, (c) la vigencia va solo por `application.yml`; (d) se queda así por diseño |
| 196 | **Glosario: cuenta · perfil · rol · plantilla · acción** | dueño 06-12-2026 (`docs/69` §0) | «Perfil» significa **la persona** (1:1 con `usuario`), como dice `docs/43` §1; **nunca** significa permisos. Los «sombreros» (comprar, ser dueño del negocio X, repartir) son **roles**, y cada rol **en un ámbito**. Los permisos son **plantillas** (se copian y se ajustan) y su unidad es la **acción**. La clase `Perfil` del código **se queda como está**: devuelve los datos del usuario porque perfil **es** el usuario. `docs/03` §1 se corrigió (decía «varios perfiles» → «varios roles») | ✅ CERRADA |
| 197 | **Con JWT los roles viajan en el claim, y revocar un rol mata la sesión** | `docs/69` §9 bis | El claim `rol` lleva los roles vigentes con su ámbito. Para que quitar un rol surta efecto **en el acto** (no en 15 min / 12 h), `RevocarRol` mete en la lista negra de la decisión 194 los `sid` vivos de esa persona. Se descartó la ventana de 15 min y el token de 1 minuto. Deuda: la lista es en memoria → **Redis** con más de una instancia | ✅ CERRADA (diseño; se construye en 7a) |
| 198 | **7b-2 cerrada: rotación del refresco, logout inmediato y cierre idempotente** | revisión 3 vueltas 06-12-2026 | `POST /v1/sesiones/refrescar` rota el refresco en cada uso; el reuso revoca **toda la familia** (`V3`: `familia`, `reemplazada_por`). Cerrar sesión mata el acceso en el acto. El cierre es **idempotente (204 siempre)**: usa un decodificador que verifica la **firma** pero ignora vencimiento y lista negra. Deudas H1–H4 de la revisión, cerradas con mutaciones que las detectan. **445 pruebas** | ✅ CERRADA |
| 199 | **Formato del claim `rol`** | `docs/70` (ejemplo) vs 7a-2 (código) | Viaja como **`<código>:<negocioId>`** para los roles de negocio (`encargado:8f14e45f-…`) y como **`<código>`** para los de plataforma (`admin`). El ejemplo `dueno:la-salida` de `docs/70` era un slug que **no existe** (el negocio se identifica por UUID). `docs/70` corregido | ✅ CERRADA |
| 200 | **7a cerrada: roles con endpoints y `puedeVender` real** | revisión 7a-2 (06-12-2026) | Los 4 endpoints de `docs/69` §7 (201/204/200), reglas 1–8 en el dominio y en el caso de uso, `puedeVender` deja de ser un `false` fijo y consulta `RepositorioRoles` (cierra la **139**), y `RevocarRol` mete los `sid` vivos en la lista negra (197 **construida**, no solo diseñada). `DarDeBajaUsuario` revoca los roles en la misma transacción (regla 8). **530 → 542 pruebas**, 0 saltadas; arquitectura 10/10; Java 21 en 0. Cinco mutaciones muerden (autoasignación, lista negra, `puedeVender`, ámbito, permiso) | ✅ CERRADA |
| 201 | **404 `USUARIO_NO_ENCONTRADO` al asignar un rol** | 7a-2 | Si el correo del destinatario no existe, `POST /v1/roles` responde **404** con ese código. No estaba en `docs/69` §8, pero sin él el caso no tenía respuesta honesta (un 400 mentiría sobre la causa). Se añade `SinPermiso` → **403 `SIN_PERMISO`** para el rechazo genérico de gestión | ✅ CERRADA |
| 202 | **El candado `interfaces-primero` contradecía la 172** | revisión 7a-2 | El hook exigía `implements <puerto>` a **todo** lo nuevo de `application/caso/**`, cuando la decisión **172** dice que los casos de uso son **clases concretas** sin puerto de entrada. Un agente lo esquivó escribiendo en *scratch* y moviendo con `mv` (lo declaró, pero esquivar un candado no es la salida). Corregido: el hook ya **no** exige puerto a `application/caso/**`; sigue exigiéndolo a `adapter/out/**`. Probado con 5 casos | ✅ CERRADA |
| 203 | **El modelo local de pc2 no sirve para desarrollar (medido, no supuesto)** | medición 07-12-2026 | Se probó Ollama en pc2 (`qwen3:4b` y `qwen2.5-coder:3b`, 2,3 GB en VRAM de 3,5 → el resto en CPU). Resultados: 5 tokens en **12 s**; pedirle una línea de código (**67 s**) desobedeció y respondió razonando; la tarea real (cerrar las sesiones al dar de baja) tardó **232 s**, gastó **1 800 tokens** y devolvió **141 líneas de razonamiento en bucle y 0 de Java**; con el bucle de agente, Hermes lo rechaza por contexto (32 768 < 64 000 exigidos) y con 65 536 **muere a los 420 s sin escribir nada**. **Decisión:** no se usa para desarrollo; el perfil `dev_ollama` y su alias **se eliminaron**. Si pc2 consigue **GPU ≥ 12 GB**, se retoma con `qwen2.5-coder:14b` y **esta misma tarea** como prueba de fuego. El desarrollo sigue con subagente DeepSeek y la revisión la hace Hermes | ✅ CERRADA |
| 204 | **Dar de baja no mata las sesiones vivas (hueco de 15 min)** | revisión 7a-2 | `DarDeBajaUsuario` revoca los roles en la misma transacción (regla 8) **pero no cierra las sesiones**: la persona dada de baja conserva un token válido hasta **15 min** (12 h en `qa`) con los roles viejos dentro del claim. `RevocarRol` sí las mata (197); la baja debería hacer lo mismo: leer `SesionesVivas.vivasDe` y meter cada `sid` en la lista negra dentro de la misma transacción. Propuesto por el revisor; espera decisión del dueño | ✅ CERRADA (7a-3): `DarDeBajaUsuario` inyecta `SesionesVivas` + `SesionesRevocadas` + `vigenciaDelAcceso` y cierra cada `sid` vivo en la misma transacción; prueba de API real (`BajaApiTest`): tras la baja el token anterior da **401** en `/v1/usuarios/yo` y `/v1/usuarios/yo/roles` |
| 205 | **Entrar solo con correo y contraseña en el MVP** | docs/75 P1 (21-12-2026) | Entrar con teléfono queda fuera: exigiría verificar el teléfono por SMS. Cambia `docs/41` P1 y la decisión 102 («el teléfono sirve para entrar») queda **pospuesta**. |
| 206 | **El teléfono se pide al registrarse pero se confirma al final (WhatsApp)** | docs/75 P2 | Respeta la nota del dueño de `docs/02` §4: primero el correo (gratis). El teléfono sigue siendo obligatorio como dato (decisión 102) pero **no bloquea** la cuenta. |
| 207 | **Entrar con código por correo, después del MVP** | docs/75 P3 | Se quita el botón «entrar con código» de la pantalla de entrar. El código `LOGIN` ya existe en el back y se conecta cuando se decida. |
| 208 | **El front vive en un repositorio aparte (`negocios_luvianos_front`)** | docs/75 P4 | **Reemplaza** la parte de `web/` dentro del monorepo de la decisión 96. El back sigue en `negocios_luvianos_back`. |
| 209 | **Negocio y productos juntos en `catalogo`; suscripción y planes en `pagos`** | docs/75 P5 | `catalogo` guarda la tienda y sus productos; `pagos` guarda plan, suscripción y cobros, y `catalogo` le pregunta cuántos productos permite el plan. **No** habrá servicio `negocios` aparte: cierra la deuda de `negocio_id` sin FK (decisión 193) cuando exista `catalogo`. |
| 210 | **El correo se verifica con código de 6 dígitos (no con liga)** | docs/75 P6 | Es lo que ya hace el back. Se corrige `docs/41` P3. |
| 211 | **Regla de sesión del front aprobada (`docs/75` §4.0)** | docs/75 P7 | Acceso solo en memoria; refresco guardado solo con «recordarme»; una sola renovación a la vez entre pestañas; 60 s entre reenvíos de código. |
| 212 | **La IP pública que cambia se resuelve con Cloudflare Tunnel** | docs/75 P8 | La PC abre la conexión hacia Cloudflare; ningún puerto abierto en el módem. Tailscale solo para administrar. Reserva de IP local por DHCP. |
| 213 | **PC del dueño como servidor: DEV y QA sí; PROD en casa NO hasta tener no-break** | docs/75 P9 | Datos (21-12-2026): Linux instalado, **disco SSD**, **sin no-break**, **nadie más la usa** (solo servidor). `docs/35` §4 exige no-break para PROD en casa (requisito 1, ~$1,200–$2,500). Hasta entonces: DEV y QA en la PC; PROD espera el no-break o un VPS. |
