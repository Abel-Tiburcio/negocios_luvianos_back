# 60 — Datos sensibles, secretos y entornos

> **Regla que resume todo el documento:** un secreto **nunca** entra al repositorio, **nunca** se imprime en
> una terminal y **nunca** se pega en un chat. Si se filtró una vez, **ya no es secreto**: se cambia.

---

## 1. Qué es un secreto y qué no

| Es secreto | No es secreto |
|---|---|
| Contraseña de la base de datos | El nombre de la base (`rutaluvianos`) |
| API key de Resend, Mercado Pago, MapTiler, R2 | El dominio (`rutaluvianos.com`) |
| `Secret Access Key` de R2 | El `Access Key ID` (es público) |
| Token de Cloudflare | El ID de la zona |
| Cadena de conexión con contraseña | La URL sin credenciales |
| Llave privada (`.pem`, `.key`, `.p12`) | Llave **pública** |
| Contraseña de un usuario, su hash, su token de sesión | Su id (UUID) |
| Contraseña del SAT (CIEC) y CSD | El RFC |

---

## 2. Dónde vive cada cosa

| Entorno | Dónde van las credenciales | Quién las ve |
|---|---|---|
| **Desarrollo (esta Mac)** | Archivo `.env` en la raíz del proyecto, **ignorado por git** | Solo tú |
| **Servidor / producción** | Variables de entorno del servicio (systemd/docker), **nunca** en el repo | Solo el servidor |
| **Respaldos** | Gestor de contraseñas | Solo tú |

**Los valores por defecto del `application.yml` son de desarrollo.** Si algún día alguien pone una credencial
real ahí, es un error: el archivo se versiona y la credencial queda en el historial de git **para siempre**.

---

## 3. El archivo `.env` (y su gemelo `.env.example`)

| Archivo | ¿Se versiona? | Qué lleva |
|---|---|---|
| `.env` | ❌ **Nunca** | Los valores reales de tu máquina |
| `.env.example` | ✅ Sí | Las **mismas claves** con valores de mentira (`cambiar_en_produccion`) y un comentario de qué es cada una |

**Por qué el `.example` sí se versiona:** para que quien clone el proyecto sepa qué variables necesita sin que
tú se las dictes por chat. Es la lista de la compra, no la compra.

### Variables de `identidad`

| Variable | Qué es | Ejemplo de desarrollo |
|---|---|---|
| `IDENTIDAD_DB_URL` | Cadena de conexión | `jdbc:postgresql://localhost:5423/rutaluvianos` |
| `IDENTIDAD_DB_USUARIO` | Usuario de la base | `rutaluvianos` |
| `IDENTIDAD_DB_CONTRASENA` | Contraseña de la base | `rutaluvianos_dev` |
| `IDENTIDAD_CORS_ORIGENES` | Orígenes permitidos (coma) | `http://localhost:4200` |
| `IDENTIDAD_LIMITE_IP_MAXIMO` / `_VENTANA` | Tope por IP en rutas públicas | `30` / `PT1M` |
| `IDENTIDAD_LIMITE_INVITACIONES_MAXIMO` / `_VENTANA` | Invitaciones por persona que invita | `20` / `PT1H` |
| `IDENTIDAD_LIMITE_RESTABLECIMIENTOS_MAXIMO` / `_VENTANA` | Restablecimientos por correo | `10` / `PT1H` |
| `IDENTIDAD_LIMITE_MAX_LLAVES` | Contadores en memoria | `100000` |
| `IDENTIDAD_PROXY_CONFIABLE` | Leer la IP de `CF-Connecting-IP` (obligatorio en producción detrás del túnel) | `false` |
| `IDENTIDAD_CONTRASENA_TEMPORAL_VIGENCIA` | Vida de la contraseña temporal | `P7D` |
| `IDENTIDAD_JWT_CLAVE_PRIVADA_RUTA` (o `IDENTIDAD_JWT_CLAVE_PRIVADA`) | Clave **privada** RSA PKCS#8 que firma el JWT (RS256, decisión 241). Una u otra, no las dos; sin ella el servicio **no arranca** | `cambiar_en_produccion` |
| `IDENTIDAD_SEGUNDO_PASO_CLAVE` | Clave AES-256 (32 bytes en Base64, `openssl rand -base64 32`) que cifra el secreto de la app autenticadora; sin ella el servicio **no arranca** | `cambiar_en_produccion` |
| `IDENTIDAD_INVITACION_VIGENCIA` | Vigencia del enlace de invitación en ISO-8601 (por defecto `PT48H`, decisión 257). No es secreto. |
| `IDENTIDAD_SEGUNDO_PASO_*` | Tiempos y topes del segundo paso (intentos, bloqueo, espera, envíos por hora y por día, vigencias); ver `.env.example` | *(ver archivo)* |
| `RESEND_API_KEY` | Correo transaccional | *(vacío en desarrollo)* |
| `MERCADOPAGO_ACCESS_TOKEN` | Cobros | *(vacío hasta la fase de pagos)* |
| `R2_ACCESS_KEY_ID` / `R2_SECRET_ACCESS_KEY` | Fotos | *(vacío)* |
| `MAPTILER_API_KEY` | Mapas | *(vacío)* |

---

## 4. Qué **nunca** se sube (y cómo se impide)

Esto no depende de la memoria de nadie: hay **dos hooks** que lo bloquean (decisión 162).

| Hook | Qué impide |
|---|---|
| **`candado-secretos.py`** | Que un secreto **entre al repositorio**: bloquea `git add`/`git commit`/`git push` si el contenido preparado tiene una clave, y bloquea escribir un secreto dentro de un archivo versionado |
| **`protector-de-secretos.py`** | Que un secreto **se muestre**: bloquea comandos que lo imprimirían (`cat .env`, `printenv`, `env`, dumps de la base, lectura de llaves privadas) |

**Qué miran los hooks:**

| Patrón | Ejemplo | ¿Es secreto? |
|---|---|---|
| `re_[A-Za-z0-9]{20,}` | Resend | Sí |
| `APP_USR-…` / `TEST-…` | Mercado Pago | Sí |
| `AKIA…` / `sk_live_…` | AWS / Stripe | Sí |
| `ghp_…` / `github_pat_…` | GitHub | Sí |
| `-----BEGIN … PRIVATE KEY-----` | Llaves | Sí |
| `postgres://usuario:contraseña@…` | Cadena con credenciales | Sí |
| `(contraseña\|password\|token\|api_key)\s*=\s*valor` | Asignaciones | Sí, **salvo** los valores de mentira permitidos (`rutaluvianos_dev`, `cambiar_en_produccion`) |

---

## 5. Qué hacer si un secreto se filtra

1. **Cambiarlo de inmediato** en el servicio (no mañana).
2. Si entró a git: **no basta con borrar el archivo**. Queda en el historial. Hay que **reescribir el historial**
   (`git filter-repo`) y avisar a quien tenga copia. Por eso el hook actúa **antes**.
3. Revisar los registros de uso del servicio (Resend, Mercado Pago) por si alguien lo usó.
4. Anotarlo en `docs/99` con la fecha (sin escribir el secreto).

---

## 6. Reglas para trabajar con agentes

| Regla | Por qué |
|---|---|
| Al agente se le da **una clave por vez**, diciendo **para qué** y **hasta cuándo** | Mínimo privilegio |
| Nunca pegar una contraseña en el chat | Queda en el historial de la conversación |
| Los tokens que se creen para un agente deben ser **de solo lectura** o **solo del recurso necesario** | Un token de DNS no puede tocar la cuenta entera |
| Al terminar una tarea, **revocar** el token que se prestó | Un token que nadie usa es solo un riesgo |
| El agente **nunca** escribe una clave en un documento del repo | Ya hay un hook que lo bloquea |

---

## 7. Comprobación rápida (hazla antes de cada push)

```bash
# ¿algún archivo sensible quedó preparado?
git diff --cached --name-only | grep -E '\.env$|\.pem$|\.key$|\.p12$' && echo "¡NO HAGAS COMMIT!"

# ¿alguna clave dentro de lo preparado?
git diff --cached | grep -nE 're_[A-Za-z0-9]{20,}|APP_USR-|sk_live_|AKIA[0-9A-Z]{16}|BEGIN [A-Z ]*PRIVATE KEY' \
  && echo "¡HAY UN SECRETO PREPARADO!"
```

Si algo sale, se deshace con `git reset` (no con `git commit`).
