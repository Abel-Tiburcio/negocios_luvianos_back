# Infraestructura local

PostgreSQL 16 de **desarrollo** para el servicio `identidad`. La contraseña
`rutaluvianos_dev` es pública a propósito: solo sirve en esta máquina y nunca
se usa en producción.

## Levantarlo

```bash
cd infra
docker compose up -d
docker compose ps
```

## Datos de conexión

| Dato | Valor |
|---|---|
| Host y puerto | `localhost:5433` (se usa 5433 para no chocar con un PostgreSQL en 5432) |
| Base | `rutaluvianos` |
| Usuario | `rutaluvianos` |
| Contraseña | `rutaluvianos_dev` |
| URL JDBC | `jdbc:postgresql://localhost:5433/rutaluvianos` |

Con el contenedor arriba, la migración se aplica a mano desde el servicio:

```bash
cd services/identidad
./mvnw -q flyway:migrate
```

## Apagarlo

```bash
cd infra
docker compose down
```

`docker compose down` conserva los datos en el volumen `datos_postgres`. Para
borrarlos también: `docker compose down -v`.

## Variables obligatorias del servicio `identidad`

| Variable | Para qué | Si falta |
|---|---|---|
| `IDENTIDAD_DB_URL` · `_USUARIO` · `_CONTRASENA` | base de datos | no arranca |
| **`IDENTIDAD_JWT_CLAVE_PRIVADA_RUTA`** (o `IDENTIDAD_JWT_CLAVE_PRIVADA`, solo una de las dos) | clave privada RS256: PEM PKCS#8 de RSA ≥ 2048 bits, fuera del repo (`openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048`). La pública sale en `/.well-known/jwks.json` | **no arranca** |
| `ENTORNO` | `desarrollo` · `qa` · `produccion` | por defecto `desarrollo`; con `produccion` el perfil `qa` se niega a arrancar |
| `IDENTIDAD_JWT_ACCESO_TTL` | vigencia del acceso (`PT15M` prod, `PT12H` qa) | por defecto `PT15M` |
| `IDENTIDAD_CORS_ORIGENES` | orígenes permitidos, **nunca `*`** | no arranca |

## Crear al primer admin (`infra/scripts/crear-admin.sh`)

El admin **no se registra**: se crea **una sola vez**, desde la terminal del **servidor** (decisiones 135 y 259, `docs/52` §2).
No hay ninguna ruta HTTP que cree admins.

| Qué es | Dónde está | Qué hace |
|---|---|---|
| **Persona** (el dueño) | Terminal del servidor, entrando por Tailscale | Corre el script y teclea correo, nombre, apellidos y teléfono |
| **Script** `infra/scripts/crear-admin.sh` | En el servidor, dentro del repo | Revisa la configuración y arranca el comando del servicio; nunca ve la contraseña |
| **Comando `crear-admin`** (dentro del servicio `identidad`) | El mismo `.jar` del servicio, en modo comando (no abre ningún puerto) | Crea la cuenta con rol `admin`, genera la contraseña temporal y la muestra una vez |
| **Base PostgreSQL** | La misma de `identidad` | Guarda la cuenta, el rol y la fila de auditoría `CREAR_PRIMER_ADMIN`, todo en una transacción |

```bash
# 1) Construir el servicio (una vez; si ya hay un .jar en services/identidad/target/ se salta)
cd services/identidad && /opt/maven/bin/mvn -B package -DskipTests && cd ../..

# 2) Con las MISMAS variables del servicio (en el entorno o en el .env de la raíz). ENTORNO es obligatorio.
ENTORNO=produccion ./infra/scripts/crear-admin.sh
```

El script **no recibe argumentos**: lo que se pasa en la línea de comandos se ve en `ps` y queda en el historial. Los datos se
teclean cuando el comando los pide, y la **contraseña temporal** la genera el servicio y la muestra **una sola vez** en la
terminal (no se guarda, no va a logs ni a la auditoría). Anótala y ya.

| Variable | Para qué | Si falta |
|---|---|---|
| `ENTORNO` | `desarrollo` · `qa` · `produccion` (con `produccion` pide escribir `CREAR ADMIN EN PRODUCCION`) | se niega |
| `IDENTIDAD_DB_URL` · `_USUARIO` · `_CONTRASENA` | base de datos (aquí **no** hay valores por defecto) | se niega con mensaje claro, sin crear nada |
| `IDENTIDAD_JWT_CLAVE_PRIVADA_RUTA` (o `IDENTIDAD_JWT_CLAVE_PRIVADA`) · `IDENTIDAD_SEGUNDO_PASO_CLAVE` | el servicio las necesita para arrancar aunque este comando no firme nada | se niega |
| `IDENTIDAD_JAR` / `IDENTIDAD_JAVA` | ruta del `.jar` o de `java`, si no son los de siempre | busca en `services/identidad/target/` y en el `PATH` |

En `ENTORNO=produccion` cualquier variable de arriba que siga con el marcador **`cambiar_en_produccion`** hace que el script se
niegue antes de arrancar: un valor de ejemplo es un secreto sin definir.

| Si ves… | Significa |
|---|---|
| `Ya existe un admin` (código 1) | Ya hay un primer admin; los demás se crean desde el panel. No cambió nada |
| `ya pertenece a una cuenta` (código 1) | Ese correo (o teléfono) ya tiene cuenta: el comando no convierte cuentas; usa otro |
| `falta configuración` (código 2) | Faltan variables; te dice cuáles. No se creó nada |
| `necesita una terminal interactiva` (código 2) | Lo corriste con la salida a un archivo o por un proceso sin terminal: la contraseña quedaría guardada. Córrelo directo |
| `El comando no pudo arrancar el servicio` (código 4) | La base no contesta o la configuración está rota. No se creó nada |
| Código 3 | Fallo técnico (por ejemplo la auditoría): se canceló todo, no se creó nada; se puede repetir |

**Contraseña temporal (A7, cerrado en API 1.9.0):** la que muestra el comando es **temporal**: el primer inicio de sesión no da acceso
ni desafío del segundo paso, sino un acceso intermedio que solo sirve para cambiarla (`POST /v1/sesiones/cambio-contrasena`). Caduca
a los **7 días** (`IDENTIDAD_CONTRASENA_TEMPORAL_VIGENCIA`); si caduca sin cambiarla, la cuenta se recupera con el código de
recuperación (`POST /v1/contrasena/restablecimiento`). Ya cambiada, el primer login devuelve el desafío `CONFIGURAR` del segundo paso.

## Servicio `catalogo` (puerto 8071, mismo PostgreSQL)

`catalogo` usa **este mismo PostgreSQL** con su propio esquema `catalogo` (docs/27 §4). Se conecta con **otro usuario**, que no puede
saltarse el aislamiento por negocio (RLS): sin superusuario, sin `BYPASSRLS` y sin ser dueño de las tablas. Se prepara una vez:

```bash
ENTORNO=desarrollo CATALOGO_APP_CONTRASENA=cambiar_en_produccion ./infra/scripts/preparar-catalogo.sh   # idempotente; también cambia la contraseña
```

Las migraciones las corre el usuario de la base de `infra/` (`CATALOGO_DB_MIGRACION_USUARIO`, por defecto `rutaluvianos`); la
aplicación corre con `catalogo_app`. `ENTORNO` es obligatorio (`desarrollo`, `qa` o `produccion`, exactos), la contraseña
debe tener al menos 12 caracteres (la de ejemplo solo en desarrollo) y el script apaga en su sesión los registros de sentencias de
PostgreSQL para que la contraseña no quede en los logs. Detalle y variables: `services/catalogo/README.md`.
