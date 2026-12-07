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
| **`IDENTIDAD_JWT_SECRETO`** | firma HS256 (32 bytes mínimo, `openssl rand -base64 32`) | **no arranca** |
| `ENTORNO` | `desarrollo` · `qa` · `produccion` | por defecto `desarrollo`; con `produccion` el perfil `qa` se niega a arrancar |
| `IDENTIDAD_JWT_ACCESO_TTL` | vigencia del acceso (`PT15M` prod, `PT12H` qa) | por defecto `PT15M` |
| `IDENTIDAD_CORS_ORIGENES` | orígenes permitidos, **nunca `*`** | no arranca |
