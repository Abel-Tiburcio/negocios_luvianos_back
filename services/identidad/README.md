# Servicio `identidad`

Primer microservicio de Ruta Luvianos. Estado actual: **dominio implementado y aprobado**.

## Qué hay

```
src/main/java/mx/rutaluvianos/identidad/
├── domain/          ← Java puro: Usuario, objetos de valor, estados, eventos, excepciones
└── application/port/ ← 6 interfaces: RepositorioUsuarios, ServicioHash, EnviadorCodigo,
                        Reloj, GeneradorId, PublicadorEventos
```

- **123 pruebas** JUnit 5 del dominio: `./scripts/test-identidad.sh` (desde la raíz del repo).
- Sin Spring, sin JPA, sin HTTP: el dominio no conoce la base de datos.

## Documentos de referencia

| Documento | Contenido |
|---|---|
| `docs/39` | Tabla `usuario` y tablas compañeras |
| `docs/50` | Modelo de dominio (firmas, invariantes, eventos) |
| `docs/43` · `docs/44` · `docs/47` | Acciones, perfiles, jerarquía y acceso |
| `docs/casos/01-identidad-usuario.md` | Casos de prueba |
| `docs/53` | Lista que usa el agente revisor |

## Siguiente paso

Capa de **aplicación**: casos de uso `RegistrarUsuario`, `VerificarCorreo`, `ConfirmarTelefono`,
`IniciarSesion` — implementando los puertos.

## Firma del token de acceso (RS256, decisión 241)

El acceso es un JWT firmado con **RS256**. La clave **privada** solo la tiene este servicio y **no está en el
repositorio**: se da con `IDENTIDAD_JWT_CLAVE_PRIVADA_RUTA` (ruta de un PEM PKCS#8 de RSA ≥ 2048 bits) o con
`IDENTIDAD_JWT_CLAVE_PRIVADA` (el PEM), solo una de las dos. Sin clave válida **el servicio no arranca**.
Los demás servicios validan con la clave **pública** en `GET /.well-known/jwks.json` (sin autenticación).
Al pasar de HS256 a RS256 se cierran todas las sesiones abiertas (migración `V6`, decisión 255). Pasos para
generar la clave: `README.md` de la raíz, paso 2.

## Segundo paso del personal de plataforma (cambio S, API 1.7.0)

`admin`, `operador`, `soporte` y `cobranza` necesitan, además de la contraseña, un segundo código: el de una
app autenticadora (TOTP, RFC 6238) o el que se manda por correo (decisión 231). El inicio de sesión con la
contraseña correcta devuelve un **acceso intermedio** que solo sirve en `/v1/sesiones/segundo-paso/**`; la
sesión completa (con la marca `amr`) se emite únicamente al escribir un código bueno. Las rutas
`/v1/admin/**` exigen esa marca.

**Invitaciones (API 1.8.0):** el dueño invita a `encargado` o `empleado` y el admin a `operador`, `soporte` o `cobranza`; el enlace dura 48 h (`IDENTIDAD_INVITACION_VIGENCIA`, por defecto `PT48H`) y se usa una vez. Rutas en `docs/59` §3.11. Sin proveedor de correo, el envío solo se registra («no ejecutado»).

**Configuración obligatoria:** `IDENTIDAD_SEGUNDO_PASO_CLAVE` = clave AES-256 en Base64 (32 bytes) con la que
se cifra el secreto TOTP en la base. **No está en el repositorio ni tiene valor por defecto**: sin ella el
servicio no arranca. Genérala fuera del repo con `openssl rand -base64 32` y guárdala donde guardas la clave
del JWT. En producción el segundo paso no se puede apagar. Si se pierde la clave, los secretos TOTP guardados **no se pueden descifrar** y, con el segundo paso ACTIVO,
`POST /v1/sesiones/segundo-paso/app` responde 409 (no se reconfigura con solo la contraseña): solo sirven los
**códigos de recuperación** o el comando del servidor que recupera a un admin (`docs/52` §6, **aún no existe**).
El cifrado lleva el prefijo `v1.` y **no tiene rotación de clave** todavía: cambiar la clave exige re-cifrar
los secretos con una migración o procedimiento aparte.

Los tiempos y límites (código por correo 10 min, 5 intentos, 15 min de bloqueo, 60 s entre reenvíos, 8 códigos de
recuperación, ventana TOTP ±1 paso, tope de 3 códigos por hora y 10 por día) son configuración (`IDENTIDAD_SEGUNDO_PASO_*`, ver `.env.example`).

**Pendiente (no es de este cambio):** el envío real de correos (hoy el enviador de desarrollo no manda nada), el
comando del servidor que recupera a un admin sin celular ni códigos (`docs/52` §6) y las rutas de
administración M1 a M13.

## Contraseña y límite de tasa (cambio P, API 1.9.0)

- `POST /v1/contrasena/restablecimiento` (pública, 204): `{ correo, codigo, nuevaContrasena }` con el código `RECUPERAR`; mismo 400 `CODIGO_INVALIDO` para cualquier rechazo; cierra **todas** las sesiones.
- `PUT /v1/usuarios/yo/contrasena` (con sesión, 204): `{ actual, nueva }`; cierra las **otras** sesiones.
- `POST /v1/sesiones/cambio-contrasena` (204): `{ nueva }`, solo con el acceso intermedio de propósito `cambio-contrasena` (10 min, un solo uso). Lo recibe quien entra con una **contraseña temporal** vigente (`crear-admin`; 7 días, `IDENTIDAD_CONTRASENA_TEMPORAL_VIGENCIA`).
- **Límite de tasa:** 429 `DEMASIADAS_PETICIONES` con `Retry-After`, sin auditoría. 30 por minuto por IP en las rutas públicas, 20 invitaciones por hora por persona y 10 restablecimientos por hora por correo; todo configurable con `IDENTIDAD_LIMITE_*` (ver `.env.example`). La IP es la de la conexión; con `IDENTIDAD_PROXY_CONFIABLE=true` (solo detrás de Cloudflare) se usa `CF-Connecting-IP`, nunca `X-Forwarded-For`. El contador vive en memoria de un solo proceso (con más instancias habría que moverlo a un almacén compartido).
- Migración V9: `usuario.contrasena_temporal` y `usuario.contrasena_temporal_vence_en`.
- **Producción detrás del túnel de Cloudflare:** `IDENTIDAD_PROXY_CONFIABLE=true` es **obligatorio**; sin él todos los visitantes comparten la IP del túnel (el tope por IP, el bloqueo del login y la auditoría usan la IP equivocada). Con tráfico directo debe quedar en `false`.
- **Registros:** `org.apache.coyote` no debe ir en nivel `DEBUG` con datos reales (podría registrar cabeceras y cuerpos).
- **Admin creado antes de V9:** su contraseña temporal NO se obliga a cambiar (no tiene la marca). Debe cambiarla con `PUT /v1/usuarios/yo/contrasena`.

## Comando del primer admin (cambio A, API 1.7.1)

`java -jar identidad.jar --rutaluvianos.comando=crear-admin` (lo lanza `infra/scripts/crear-admin.sh`, ver `infra/README.md`) crea al
primer admin una sola vez: se niega si ya hay un admin o si el correo ya es de cualquier cuenta; muestra la contraseña temporal una
vez en la terminal; audita `CREAR_PRIMER_ADMIN`; en producción pide una frase escrita. Corre sin abrir ningún puerto y solo se
activa con ese argumento explícito (nunca por una variable de entorno). **Pendiente:** el cambio forzoso de la contraseña temporal
espera al flujo de cambiar/recuperar contraseña.
