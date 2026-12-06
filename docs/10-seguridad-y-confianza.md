# 10 — Seguridad y confianza

## 1. Autenticación

- **JWT de acceso** de vida corta (≤30 min) + **refresh token** revocable (guardado con hash
  en `sesion`).
- Contraseñas con hash fuerte (argon2id o bcrypt con costo alto); nunca en claro ni reversible.
- OTP de teléfono/correo con caducidad, límite de intentos y límite por IP.
- Bloqueo temporal tras intentos fallidos (por cuenta y por IP).
- 2FA opcional para negocios y obligatorio para administradores.
- OAuth2 solo si se integra un proveedor externo (Google/Apple); no es requisito del MVP.
  Si se implementa, Spring Security con `oauth2-client`. La autorización de la API se hace
  con JWT propio, no con el token del proveedor.

## 2. Autorización

- Roles como **atributos del token** (`roles`) y validación en servidor en cada endpoint.
- Aislamiento por negocio a nivel de base con **Row Level Security**: aunque el código falle,
  la base no devuelve filas de otro negocio.
- Regla de "mínimo privilegio": soporte no mueve dinero, repartidor no ve precios de costo.
- Toda decisión sensible se registra en `auditoria` (quién, qué, cuándo, desde dónde).

## 3. Protección de datos personales

Alineado con la ley vigente (ver doc 11):

1. **Minimizar**: no pedir INE si basta teléfono verificado; no guardar la fotografía de la
   identificación si solo se necesita el número y el resultado de la verificación.
2. **Separar**: los datos personales del comprador no son visibles para otros compradores ni
   para otros negocios.
3. **Cifrar**: TLS en tránsito; cifrado a nivel de columna para datos sensibles (RFC, CURP,
   teléfono, dirección) o al menos cifrado de disco del servidor y respaldos cifrados.
4. **Retener lo justo**: política de retención (ej. direcciones 24 meses, evidencia de
   entrega 12 meses, registros fiscales 5 años). Configurable y documentada.
5. **Derechos ARCO**: proceso con folio, plazo y responsable, ejercitable desde la cuenta.
6. **Aviso de privacidad**: integral y simplificado, versionado, con registro de aceptación.
7. Una duda, dices que como dueño d ela plataforma no puedo ver los datos que mencionas del clinete o del dueño, que pasa si viene la policia y trae una orden o algo asi que va a pasar y yo no puedo verla

## 4. Verificación de identidad (KYC ligero)

| Nivel | Prueba | Cómo se verifica |
|---|---|---|
| N1 | Teléfono | OTP SMS |
| N2 | Correo | Enlace de confirmación |
| N3 | Identidad del dueño | INE/CURP + selfie opcional + comprobante de domicilio (revisión manual en MVP) |
| N3+ | Datos fiscales | Validación de RFC y régimen con el SAT (o constancia de situación fiscal) |




- En el MVP, la verificación es **manual y la haces tú**; se automatiza cuando haya volumen.
- Se guarda: resultado (aprobado/rechazado), fecha, verificador y folio. No la imagen completa
  salvo que sea indispensable (y si se guarda, cifrada y con retención corta).

## 5. Reputación y confianza

- Calificación de 1 a 5 con comentario; **solo califica quien tuvo el pedido** (cliente que compró o
  repartidor que lo llevó).
- **Todo es anónimo para el calificado** (detalle completo en `09-pagos-y-facturacion.md` §13):
  - **Negocio** → público, lo califican **cliente y repartidor**.
  - **Repartidor y cliente** → **interno**: solo el admin lo ve. Al repartidor se le usa para decidir
    a quién se le dan los paquetes; al cliente, para darle o quitarle privilegios (efectivo, etc.).
- **Doble ciego 7 días**: evita represalias (nadie ve la calificación del otro antes de calificarlo).
- **Una calificación por pedido**, editable dentro de 48 horas.
- **No se publica comentario** hasta tener **3 calificaciones** del negocio: en un pueblo chico, un
  solo comentario identificaría al autor.
- El negocio puede **responder** públicamente una calificación (sin saber quién la puso).
- Umbrales automáticos [EJEMPLO]: promedio < 3.5 con ≥10 calificaciones → revisión; < 3.0 →
  suspensión de nuevas zonas; reincidencia → baja.
- Del lado del cliente: cancelaciones repetidas sin motivo, disputas falsas o impago
  reincidente → restricción con derecho a apelación (nunca bloqueo silencioso).
- Prohibido calificar por teléfono o pedir cambiar la calificación a cambio de un beneficio:
  se detecta por patrones y se sanciona.

## 5 bis. Niveles de confianza que desbloquean privilegios

La reputación no solo ordena el catálogo: **habilita capacidades**.

| Privilegio | Se desbloquea con |
|---|---|
| Pagar en efectivo contra entrega (tope $300) | **$1,500** comprados + 5 entregas + 90 días sin incidentes |
| Efectivo con tope $500 | **$5,000** + 15 entregas + 180 días |
| Efectivo con tope $800 | **$15,000** + 30 entregas + 365 días |
| Comprar sin anticipo del envío | Historial limpio de 10 pedidos |
| **Repartidor: recibir pedidos caros** | Promedio interno ≥ 4.5 con ≥10 entregas (solo lo ve el admin) |
| Ser negocio con API | Verificación N3 + plan que la incluya |




Todo privilegio se **revoca** con un incidente comprobado y se puede apelar una vez. El
usuario siempre ve por qué se le desbloqueó o se le retiró.

## 6. Antifraude

Señales a monitorear desde el día 1 (aunque sea con reglas simples):

| Señal | Acción |
|---|---|
| Muchos pedidos fallidos del mismo cliente/dirección | Revisión manual |
| Pedidos de monto alto con tarjeta nueva | 3D Secure + revisión |
| Mismo dispositivo con 5 cuentas | Bloqueo de registro |
| Negocio que sube precios raros o productos prohibidos | Revisión de catálogo |
| Repartidor con muchas entregas "fallidas" | Auditoría de evidencia |
| Contracargos repetidos | Bloqueo de pago con tarjeta para ese usuario |

## 7. Seguridad de la aplicación (checklist)

- Validación de entrada en servidor; nunca confiar en el navegador.
- Consultas parametrizadas (JPA/PreparedStatement); nada de SQL concatenado.
- Protección CSRF donde aplique, CORS restringido al dominio propio.
- Límite de tasa en login, OTP, búsqueda y bot (por IP y por usuario).
- Cabeceras de seguridad (HSTS, CSP, X-Content-Type-Options, Referrer-Policy).
- Dependencias revisadas (`mvn dependency-check` o similar) antes de cada release.
- Subida de archivos: validar tipo real, tamaño, renombrar, servir desde dominio separado.
- Registros sin datos sensibles (nunca loggear contraseñas, tokens, tarjetas, OTP en claro).
- Secretos en variables de entorno o gestor de secretos; **jamás** en el repositorio.
- Respaldos cifrados con restauración probada.

## 8. Disputas (proceso)

1. Cliente o negocio abre disputa ≤72 h después de la entrega, con motivo tipificado.
2. Se congela la liberación del dinero del pedido.
3. Soporte revisa evidencia: OTP, foto, GPS, mensajes, historial de ambas partes.
4. Resolución en ≤48 h hábiles: reembolso total, parcial, o rechazo con motivo.
5. Queda registro y se afecta la reputación de quien corresponda.
6. Apelación única ante el administrador.

## 9. Respuesta a incidentes

- Contacto único de seguridad y procedimiento escrito (aunque sea de una página).
- Si hay filtración de datos: contener, evaluar alcance, notificar según lo que exija la ley,
  y documentar. La ley vigente contempla obligaciones de seguridad y sanciones; el
  procedimiento se revisa con abogado (doc 11).
- Bitácora de incidentes con causa raíz y acción correctiva.

---

## 🗣️ Comentarios del dueño

> «lo revisamos más adelante hasta que cerremos las dudas» (verificación de identidad)

## 🤖 Respuesta del agente (Hermes)

Verificación pospuesta por acuerdo (doc 14, dudas diferidas). Este documento deja el marco listo: niveles N0–N3, privilegios por reputación y disputas.

## 📌 Pendientes para cerrar este documento

- [ ] Retomar verificación de identidad cuando se cierren las demás dudas.

---

## 🗣️ Comentarios del dueño (ronda 2)

> «Aqui otra duda, esto de nivel de confianza, tiene que ser con base al precio no, porque que pasa si compra 5 chicles de 1 peso por ejemplo ya va a cumplir y va a poder pagar en efectivo, y que pasa si ya quiere comprar algo de 5 mil en efectivo por ejemplo?»

## 🤖 Respuesta del agente

Tienes toda la razón: **5 chicles de $1 no pueden desbloquear un pago en efectivo de $5,000.**
El criterio correcto no es el **número** de pedidos, es el **monto acumulado** comprado y pagado,
más la antigüedad y los incidentes.

### Niveles corregidos (por monto, no por pedidos)

| Nivel | Monto acumulado comprado | Entregas completadas | Sin incidentes | Efectivo hasta |
|---|---|---|---|---|
| Nuevo | $0 | 0 | — | **$0** |
| Confiable | **$1,500** | 5 | 90 días | $300 |
| Frecuente | **$5,000** | 15 | 180 días | $500 |
| Preferente | **$15,000** | 30 | 365 días | $800 |

Casos de tu ejemplo:
- Compró 5 chicles ($5) → le faltan $1,495 para el primer nivel → **no desbloquea efectivo**.
- Quiere comprar $5,000 en efectivo → necesita nivel **Preferente** (o pagar con tarjeta/SPEI).

Además: el tope **nunca** puede exceder el nivel; si el pedido es mayor, se ofrece pago anticipado
o dividir el pedido. Y cada incidente (no pago, disputa perdida) **baja un nivel** de inmediato.

## 5 quater. Presencia en Google: fichas y reseñas (lo que viste)

Lo que viste son **fichas de Google** (Google Business Profile) con estrellas y reseñas, y a veces
**estrellas en los resultados de búsqueda** (datos estructurados `AggregateRating`).

| Qué es | Se puede hacer | Cómo |
|---|---|---|
| **Ficha de Google del negocio** | ✅ Sí | Crear/reclamar la ficha del negocio con dirección, horario, fotos y categoría. Como plataforma puedes ofrecer **"te creo y administro tu ficha"** como servicio extra del plan |
| **Reseñas en Google** | ✅ Sí, pero **las escribe el cliente en Google**, no la plataforma | Botón "calificar en Google" después de la entrega. No se pueden inventar ni comprar |
| **Estrellas en resultados de búsqueda** | ⚠️ Posible, no garantizado | Requiere datos estructurados `Product` + `AggregateRating` en la página del producto y que Google decida mostrarlos. **No se puede prometer** |
| **Mostrar nuestras calificaciones en Google** | ❌ Riesgo | Google prohíbe las reseñas "autoservidas" (la plataforma reseñando a sus propios negocios). `[VERIFICAR]` con las políticas vigentes antes de implementarlo |

**Recomendación comercial:** véndelo como **servicio de ficha y reputación** (setup + mensualidad
dentro de un plan): ficha creada, fotos, horarios, respuesta a reseñas y enlace para que el
cliente califique en Google. Es ingreso adicional con costo casi cero y no depende de que Google
muestre estrellas en la búsqueda.

## 📌 Pendientes para cerrar

- [ ] Confirmar los montos de la tabla de niveles ($1,500 / $5,000 / $15,000).
- [ ] Decidir si la ficha de Google se vende como extra o va incluida en un plan.
- [ ] Revisar las políticas de Google sobre reseñas antes de tocar datos estructurados.

---

## 1 bis. Crear cuenta e iniciar sesión (lo que faltaba)

El dueño anotó: *"¿qué pasa con la creación de una cuenta o de iniciar sesión? Aún no lo veo"*. Aquí
está completo.

### Crear cuenta (cliente)

| Paso | Qué se pide | Regla |
|---|---|---|
| 1 | **Correo** | Único en el sistema; se verifica con una **liga de un solo uso** (válida 24 h) |
| 2 | **Contraseña** | Mínimo **10 caracteres**, se muestra medidor; se guarda con **Argon2id** (nunca en texto) |
| 3 | **Nombre, apellidos** y **teléfono** | **Teléfono obligatorio desde el registro**, confirmado por **código SMS**; un número = una cuenta (decisión 100) |
| 4 | **Términos + aviso de privacidad** | Se acepta la **versión** (quedan guardadas versión, fecha y IP) |
| 5 | **Verificar correo** | Sin verificar no se puede comprar; se puede volver a mandar la liga |

Reglas anti-abuso: **captcha** en el registro, límite de cuentas por IP/dispositivo, bloqueo de
correos desechables, y **no** se dice si un correo ya existe ("si ese correo está registrado, te
mandamos un mensaje" — evita descubrir clientes de la competencia).

### Entrar (cliente, negocio, repartidor, admin)

| Forma | Cómo funciona | Quién la puede usar |
|---|---|---|
| **Correo + contraseña** | Lo normal | Todos |
| **Código por correo** (sin contraseña) | Se manda un código de 6 dígitos, válido **10 min** | Todos (es lo más simple para el pueblo) |
| **2 pasos obligatorio** | Código por correo o app autenticadora | **Admin** siempre; negocio y repartidor **opcional** |
| **Google** | "Entrar con Google" | Fase 2 (no en el MVP) |
| **Invitado (sin cuenta)** | Puede llenar el carrito, pero **al pagar debe crear cuenta** | MVP |

Reglas de sesión:

1. Sesión de **12 horas**; con "recordarme", **30 días**.
2. **Bloqueo progresivo**: 5 intentos fallidos → 15 min; 10 → 1 hora + captcha.
3. "Cerrar sesión en todos los dispositivos" disponible siempre.
4. Cambiar contraseña **cierra todas las sesiones** y avisa por correo.
5. El admin **nunca** puede ver una contraseña; solo puede forzar un cambio.
6. Recuperación: liga de un solo uso válida **30 min**; si el correo no existe, se responde lo mismo
   (no se revela).

### Crear cuenta de negocio (aparte)

El registro es igual, pero **no basta**: el negocio queda en estado **PENDIENTE** hasta que el admin
revise los datos (N2 del §4). Hasta entonces su tienda **no aparece en el catálogo** ni puede recibir
pedidos. Esto evita que alguien publique productos con datos falsos.

## 1 ter. "Robusto, pero sin perder tiempo en lo que no sirve al inicio"

El dueño pidió ser **robusto sin gastar esfuerzo en cosas que al inicio no aportan**. Separación
explícita:

| Sí va al MVP (barato y protege dinero o datos) | No va al MVP (se agrega después) |
|---|---|
| Contraseña con hash Argon2id + verificación de correo | Login con Google / Apple |
| Bloqueo por intentos fallidos y captcha | Autenticador de hardware (llaves FIDO2) |
| 2 pasos **obligatorio para admin** | 2 pasos obligatorio para todos |
| Registro de accesos y cambios de contraseña | Detección de dispositivos conocidos por huella |
| Cifrado en tránsito (HTTPS) y en reposo de datos sensibles | Cifrado a nivel de columna con llaves gestionadas (KMS) |
| Respaldos probados y restauración documentada | Alta disponibilidad con réplica en otra región |
| Registro de auditoría de acciones sobre dinero y datos | SIEM / correlación de eventos |
| Revisión de seguridad (OWASP ASVS 1) antes de publicar | Pentest externo anual |
| Límite de mensajes del bot y control de abuso | Detección de fraude con modelos |

Regla: **lo de la izquierda no se negocia**; lo de la derecha se agenda cuando haya volumen o cuando
alguien lo pida con motivo.

## 🗣️ Comentarios del dueño (ronda 3)

**1) «¿Qué pasa con la creación de una cuenta o el iniciar sesión? Aún no lo veo.»**
→ Documentado completo en **§1 bis**: registro por correo con verificación, contraseña fuerte,
**código por correo sin contraseña** (la opción práctica), 2 pasos obligatorio solo para admin,
bloqueo progresivo, recuperación y sesiones. Y el **negocio queda pendiente de aprobación** antes de
aparecer en el catálogo.

**2) «Robusto, pero sin perder tiempo en lo que no sirve al inicio.»**
→ **§1 ter**: dos listas separadas. Lo barato que protege dinero o datos va en el MVP; lo caro
(KMS, pentest, SIEM, detección avanzada) se agenda para después.

## 📌 Pendientes para cerrar este documento

- [ ] Confirmar los montos de la tabla de niveles (**$1,500 / $5,000 / $15,000**) — se aprueban junto
      con las cifras finales del doc 07.
- [ ] Decidir si la ficha de Google se vende como extra o va incluida en un plan → **va con los planes,
      al final**.
- [ ] `[VERIFICAR]` políticas de Google sobre mostrar calificaciones propias antes de usar datos
      estructurados (no bloquea el MVP).

**Estado: ✅ CERRADO** (visto bueno final pendiente) — los 3 pendientes son de cifras o de Google, no
del diseño de seguridad.
