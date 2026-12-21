# 61 — Por qué NO compartimos este backend con Tortillerías Luvianos

> **Pregunta que responde:** ¿la app Flutter de **Tortillerías Luvianos** puede usar el backend que estamos
> construyendo aquí (`services/identidad`) en lugar de sus Cloud Functions de Firebase?
>
> **Respuesta corta:** **no**, hoy no se puede. Se evaluó el **05-12-2026** con archivo y línea, y se decidió
> seguir con dos backends separados. Este documento guarda el **porqué** y **cuándo** se volvería a revisar.
>
> **Decisión:** 160 (`docs/14-decisiones-pendientes.md`).
>
> **Actualización 21-12-2026 (entrega 7b-3).** El diagnóstico del §2 es una **foto del 05-12-2026**. Desde
> entonces cambiaron los puntos 2, 4, 5 y 6 (abajo va «entonces → hoy» en cada uno). **La conclusión no cambia:**
> siguen siendo dos backends separados, porque el modelo de Tortillerías (Firebase Auth + reglas de Firestore)
> sigue sin parecerse al de aquí.

---

## 1. Qué preguntaba la otra app

Los dos documentos revisados estaban en
`proyectos-generales/proyecto-tortilleria/docs/prompts/`:

| Archivo | Qué es |
|---|---|
| `prompt-pregunta-back-spring.txt` (42 líneas) | Diagnóstico de 9 puntos, pidiendo archivo y línea, con veredicto A/B/C |
| `prompt-plataforma-v1.7.txt` (426 líneas) | Instrucciones de construcción de la app Flutter + Cloud Functions |

La otra app necesita **14 operaciones** de backend, entre ellas: `crearPerfil`, `enviarVerificacion`,
`confirmarVerificacion`, `actualizarMiPerfil`, `obtenerMiPerfil`, `solicitarBorrado`, `verificarClienteAMano`,
`perdonarPuntos`, `listarClientesDelNegocio`, `invitarEmpleado`, `aceptarInvitacion`, `asignarRol`,
`revocarAcceso` y `alCrearCuenta`.

---

## 2. Diagnóstico de este backend (verificado, no de memoria)

| # | Punto | Estado real aquí |
|---|---|---|
| 1 | **Stack** | Java 21 (`services/identidad/pom.xml:28`), Spring Boot 3.4.5 (`pom.xml:16-17`), Maven con wrapper, mono-módulo |
| 2 | **Base de datos** | PostgreSQL 16 + Flyway (`pom.xml:44-49`); migraciones `V1__identidad.sql` y `V2__version_optimista.sql`. **Hoy:** también `V3__refresco_rotativo.sql` y `V4__roles.sql` |
| 3 | **Modelo** | Solo **4 tablas**: `usuario`, `sesion`, `codigo_acceso`, `intento_login`. **NO existen** `negocio`, `membresía/empleado`, `pedido`, `puntos`, `auditoría`. El usuario es **global** |
| 4 | **Multi-negocio** | **No existe.** Cero apariciones de `negocio_id` / `negocioId` en todo el código. **Hoy:** `usuario_rol.negocio_id` existe (7a), pero es una referencia **sin FK**: aún no hay servicio `negocios` (decisión 193) |
| 5 | **Auth** | **Entonces:** ni JWT ni Spring Security; token opaco de sesión, guardado **hasheado** en `sesion.token_hash`; 12 h / 30 días con "recordarme". **Desde la decisión 192:** **JWT + Spring Security** — acceso de 15 min (12 h en `qa`) + refresco opaco rotativo de 12 h / 30 días (`docs/70`, `docs/71`) |
| 6 | **API REST** | **Entonces:** 0 controladores. **Hoy:** API **1.5.1** con registro, códigos, verificación, sesiones, refresco, perfil y roles (`docs/59`, `CHANGELOG.md`) |
| 7 | **Tiempo real** | Sin WebSocket ni SSE |
| 8 | **Dispositivos (ESP32)** | Nada. "dispositivo" solo es texto libre en la sesión |
| 9 | **Operación** | Solo local: `infra/docker-compose.yml` con PostgreSQL de desarrollo. Sin VPS ni despliegue |

### Las 14 operaciones que pide la otra app

| Operación | Aquí |
|---|---|
| `crearPerfil` | ✅ existe en el dominio (`RegistrarUsuario`) |
| `enviarVerificacion` | ✅ (`SolicitarCodigo`) |
| `confirmarVerificacion` | ✅ (`VerificarCorreo` / `ConfirmarTelefono`) |
| `obtenerMiPerfil` | 🟡 los datos sí, el endpoint no |
| `alCrearCuenta` | 🟡 equivalente a los eventos de registro |
| `solicitarBorrado` | 🟡 el dominio tiene `darDeBaja` con anonimización; falta el caso de uso |
| `actualizarMiPerfil`, `verificarClienteAMano`, `perdonarPuntos`, `listarClientesDelNegocio`, `invitarEmpleado`, `aceptarInvitacion`, `asignarRol`, `revocarAcceso` | ❌ **no existen** |

**4 de 14 — y expuestas por HTTP: 0.**

---

## 3. Las tres razones de la decisión

### Razón 1 — Todavía no hay por dónde entrar
Un backend sin endpoints **no se puede consumir desde Flutter**. Lo que existe son casos de uso probados
(233 pruebas del núcleo) y adaptadores de base de datos (61 pruebas), pero **ni una ruta HTTP**.

### Razón 2 — No existe el concepto de negocio
La otra app necesita que un dueño vea **su** tortillería y jamás las demás. Aquí **no hay** `negocio_id`, ni
membresías, ni aislamiento entre negocios: es el microservicio de **cuentas**, no de negocio.

### Razón 3 — El modelo de autenticación es incompatible
| Tortillerías | Aquí |
|---|---|
| **Firebase Auth** con claims (`{rol: "dueno", negocios: ["la-salida"]}`) | Token opaco propio **entonces**; desde la 192, **JWT propio** firmado por `identidad` con claim `rol` = `<código>:<negocioId>` (no es Firebase: sigue sin ser compatible) |
| Reglas de **Firestore** que autorizan por permiso + estado | Autorización en el dominio y en el caso de uso |
| 41 pruebas de reglas en verde | — |

Adoptar esto obligaría a **tirar sus reglas de seguridad** y reescribir la autorización. A cambio de nada:
aquí no hay nada que la otra app no tenga ya.

### Y la razón de sentido común
Tortillerías tiene **161 pruebas en verde** (67 funciones + 53 modelo + 41 reglas) y ya registra de punta a punta
contra el emulador. **No se cambia algo que funciona por algo que todavía no existe.**

---

## 4. Veredicto

| Opción | Resultado |
|---|---|
| (A) Reutilizable tal cual | ❌ No |
| (B) Reutilizable en parte | 🟡 Sí, **solo** la capa de identidad, y **cuando** exista la API REST |
| (C) No reutilizable | ✅ **Este es el veredicto de hoy** como backend completo |

---

## 5. Qué sí se puede aprovechar (sin reutilizar el código)

No se comparte el backend, pero **sí el conocimiento**, y eso ya se está usando:

| Aprendizaje de aquí | Se puede aplicar allá |
|---|---|
| Código de 6 dígitos: 5 intentos, vigencias por tipo, invalidar el anterior | Igual en sus `enviarVerificacion`/`confirmarVerificacion` |
| No revelar si un correo existe (respuesta idéntica) | Revisar su `crearPerfil` |
| Enmascarar datos personales en los registros | Aplicable a sus Cloud Functions |
| Bloqueo optimista (`@Version`) para escrituras concurrentes | Aplicable a `pedidos` y `puntos` |
| Una persona = un perfil, varios roles en ámbitos distintos | Ya lo tienen; aquí se copió de allá |

---

## 6. Cuándo se vuelve a revisar (y qué tendría que pasar)

Se revisa **solo si** se cumplen las tres:

1. La **API REST de aquí esté completa** (entregas 6a–6d de `docs/59`) y probada de punta a punta.
2. Se decida que la **identidad sea un servicio compartido** entre Ruta Luvianos y Tortillerías (una cuenta
   para toda la plataforma).
3. Abel acepte que el login de tortillerías **deje de ser Firebase Auth** — con el costo de reescribir sus
   reglas y sus 41 pruebas.

Si alguna de las tres no se cumple, **se quedan separados**, que es una respuesta perfectamente válida: son
dos productos con dominios distintos (envíos y tortillas) y dos backends distintos.

---

## 7. Lo que NO se hizo (para que no se repita el intento a ciegas)

- No se copió ni una línea de código de aquí hacia allá.
- No se modificó nada del proyecto de tortillerías.
- No se le prometió a nadie una fecha.
