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
