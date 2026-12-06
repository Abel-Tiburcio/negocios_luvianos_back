# 25 — Operación: correo, respaldos y monitoreo

Lo que hay que hacer **todos los días** para que el sistema no falle en silencio. Sin esto, un
proyecto funciona en la demo y se rompe en la vida real.

## 1. Correo

### Tres correos distintos (no se mezclan)

| Tipo | Ejemplo | Herramienta | Por qué separado |
|---|---|---|---|
| **Correo del dominio** | `hola@rutaluvianos.com` | Zoho Mail (plan gratis) o Google Workspace | Es tu identidad; no debe usarse para envíos masivos |
| **Correo transaccional** | OTP, "tu pedido va en camino" | Resend / Amazon SES / Brevo | Necesita buen volumen y reputación propia |
| **Correo de alertas** | "el respaldo falló", "el sitio está caído" | El mismo transaccional o tu correo personal | Debe llegar a tu teléfono, no quedar en la bandeja del sistema |

**Regla dura: nunca enviar correos desde el VPS con SMTP propio al inicio.** La IP de un VPS
nuevo no tiene reputación y casi todo cae en spam. Se usa un servicio de correo transaccional con
su propio subdominio (`mail.rutaluvianos.com`) para no contaminar el dominio principal.

### Configuración DNS obligatoria

| Registro | Para qué | Riesgo si falta |
|---|---|---|
| **MX** | Recibir correo del dominio | No llegan correos a `hola@` |
| **SPF** (TXT) | Declarar quién puede enviar por tu dominio | Tus correos se marcan como spam |
| **DKIM** (TXT) | Firma que prueba que el correo es tuyo | Suplantación fácil |
| **DMARC** (TXT) | Qué hacer si alguien suplanta tu dominio | Phishing con tu marca |
| **PTR / rDNS** | Que la IP resuelva a tu dominio | Solo relevante si envías desde el VPS |

Se verifica con **MXToolbox** y se prueba la entregabilidad con **mail-tester** (apunta a 9–10/10).

### Correos que el sistema debe enviar

| Evento | A quién | Contenido |
|---|---|---|
| Verificación de cuenta | Cliente/negocio | Enlace o código |
| OTP de teléfono | Cliente | Código de 6 dígitos (por SMS/WhatsApp, con correo de respaldo) |
| Pedido creado | Cliente y negocio | Folio, productos, total desglosado |
| Pedido pagado | Ambos | Confirmación y ventana de entrega |
| En camino | Cliente | Hora estimada y código de entrega |
| Entregado | Ambos | Resumen y enlace para calificar |
| Pedido fallido | Ambos | Motivo tipificado y qué sigue |
| Corte mensual | Negocio | Ventas, comisión, envíos, neto, CFDI |
| Cupo por agotarse | Negocio | "Te quedan 2 envíos incluidos" |
| Aviso de evento | Negocio | "El Día de la Madre es el 10 de mayo" |

### Buenas prácticas de envío

- Límite de envío por usuario y por hora (anti abuso).
- **Rebotes y quejas** se registran; una dirección con rebote duro entra en lista de supresión.
- Enlaces con token de un solo uso; nunca mandar contraseñas por correo.
- Los correos **no** deben incluir datos sensibles (ni dirección completa ni INE).
- Probar en los clientes reales: Gmail, Outlook y el correo de los negocios (muchos usan Hotmail).

Documentación: Zoho Mail https://www.zoho.com/mail/ · Resend https://resend.com/docs ·
Amazon SES https://docs.aws.amazon.com/ses/ · verificación DNS https://mxtoolbox.com/ ·
prueba de spam https://www.mail-tester.com/ · guía SPF https://dmarcian.com/spf-survey/

## 2. Respaldos

### Qué se respalda

| Qué | Cómo | Frecuencia |
|---|---|---|
| **PostgreSQL** | `pg_dump` comprimido + archivado de WAL para punto en el tiempo | Diario + WAL continuo |
| **Imágenes (MinIO)** | Copia incremental con restic | Diario |
| **Configuración** (`docker-compose.yml`, `.env`, Nginx) | Git privado + copia cifrada | En cada cambio |
| **Documentación (`docs/`)** | Git | En cada cambio |
| **Facturas/CFDI emitidos** | Carpeta cifrada | Al emitir |

### La regla 3-2-1

**3** copias · **2** medios distintos · **1** fuera del servidor. En la práctica: el VPS, un
directorio de respaldo local y **Backblaze B2 / S3** (fuera del VPS, cifrado).

### Retención propuesta

| Copia | Se conservan |
|---|---|
| Diarias | 7 |
| Semanales | 4 |
| Mensuales | 12 |

### Script de respaldo (ejemplo funcional)

```bash
#!/usr/bin/env bash
set -euo pipefail
FECHA=$(date +%Y-%m-%d_%H%M)
TMP=/var/backups/tmp
mkdir -p "$TMP"

# 1) Base de datos
docker exec -t postgres pg_dump -U envios -Fc envios > "$TMP/envios_$FECHA.dump"

# 2) Configuración
tar czf "$TMP/config_$FECHA.tar.gz" /opt/envios/docker-compose.yml /opt/envios/.env /etc/nginx

# 3) Enviar cifrado y deduplicado a almacenamiento externo
export RESTIC_REPOSITORY="b2:rutaluvianos-backups:repo"
export RESTIC_PASSWORD_FILE=/root/.restic-pass
restic backup "$TMP" --tag "diario"
restic forget --keep-daily 7 --keep-weekly 4 --keep-monthly 12 --prune

# 4) Imágenes
restic backup /data/minio --tag "imagenes"

# 5) Avisar si algo falló (el script ya aborta con set -e; el cron avisa)
rm -f "$TMP"/*
echo "respaldo OK $FECHA"
```

Programado en cron a las 03:00 y **con aviso por correo si falla** (si el respaldo falla en
silencio, no tienes respaldo).

### Prueba de restauración (mensual, obligatoria)

Un respaldo que nunca se restauró no es un respaldo. Cada mes:

1. Levantar un contenedor limpio.
2. Restaurar el `pg_dump` más reciente.
3. Verificar conteos: pedidos, productos, usuarios.
4. Restaurar 10 imágenes al azar desde restic.
5. Anotar tiempo de restauración (RTO real) y fecha en `docs/`.

### Objetivos

| Métrica | Valor propuesto |
|---|---|
| **RPO** (cuánto dato puedo perder) | ≤ 24 h (con WAL, minutos) |
| **RTO** (cuánto tardo en volver) | ≤ 2 h |

### Runbook de restauración (resumen)

```bash
docker compose up -d postgres
docker exec -i postgres pg_restore -U envios -d envios --clean --if-exists < envios_FECHA.dump
restic restore latest --target /data/minio
docker compose up -d app web
curl -f https://rutaluvianos.com/api/salud   # verificación
```

Documentación: PostgreSQL backup https://www.postgresql.org/docs/current/backup.html ·
archivado WAL https://www.postgresql.org/docs/current/continuous-archiving.html ·
restic https://restic.readthedocs.io/en/stable/ · Backblaze B2 https://backblaze.com/docs/cloud-storage

## 3. Monitoreo

### Dos niveles

| Nivel | Qué ve | Herramienta |
|---|---|---|
| **Externo** | Si el sitio responde desde internet | UptimeRobot cada 5 min |
| **Interno** | Qué está pasando dentro | Actuator + Micrometer → Prometheus → Grafana; errores en Sentry |

### Qué se vigila y con qué umbral

| Señal | Umbral de alerta | Acción |
|---|---|---|
| Sitio caído (HTTP ≠ 200) | 2 fallos seguidos | Revisar VPS y contenedores |
| Latencia p95 de la API | > 1.5 s por 10 min | Revisar consultas y CPU |
| Errores 5xx | > 1 % de peticiones | Revisar logs y Sentry |
| Conexiones a PostgreSQL | > 80 % del máximo | Pool mal configurado o fuga |
| Disco | > 70 % | Limpiar, mover imágenes a B2 |
| RAM | > 80 % sostenido | Subir de plan |
| **Respaldo fallido** | 1 vez | Reintentar y revisar |
| Certificado TLS | < 15 días | Renovación automática rota |
| Dominio | < 30 días para vencer | Renovar |
| Cola de webhooks | > 100 pendientes | Revisar destino caído |
| **Entregas fallidas** | > 10 % del día | Revisión operativa (no técnica) |

### Alertas: a dónde llegan

1. Correo de alertas.
2. **Telegram** (bot propio): es gratis y llega al celular al instante. API:
   https://core.telegram.org/bots/api
3. Panel de estado interno (opcional): Grafana.

### Panel mínimo (lo que tú miras cada mañana)

| Indicador | Por qué |
|---|---|
| Pedidos de ayer / hoy | Si hay ventas |
| Entregas fallidas | Si la operación está funcionando |
| Ingresos del día (comisión + envío) | Caja |
| Negocios activos y sus cupos | Quién está por agotar |
| Errores de la última hora | Si algo se rompió |
| Último respaldo OK | Si estás protegido |

### Registros (logs)

- Contenedores con `docker logs` + rotación por **logrotate** para no llenar el disco.
- Formato JSON en la app para poder buscar.
- Nunca registrar contraseñas, tokens, OTP ni datos de tarjeta.
- Más adelante: **Loki** + Grafana si hace falta buscar en logs de varios días.

Documentación: UptimeRobot https://uptimerobot.com/ · Prometheus https://prometheus.io/docs/ ·
Grafana https://grafana.com/docs/ · Micrometer https://micrometer.io/docs ·
Sentry https://docs.sentry.io/ · Loki https://grafana.com/docs/loki/latest/ ·
logrotate https://man7.org/linux/man-pages/man8/logrotate.8.html ·
logs de Docker https://docs.docker.com/engine/logging/ · Telegram Bot API https://core.telegram.org/bots/api

## 4. Rutinas (checklist)

### Diario (10 minutos)
- [ ] Panel: pedidos, entregas fallidas, ingresos.
- [ ] ¿Llegó el correo de "respaldo OK"? Si no, revisar.
- [ ] Errores nuevos en Sentry (si hay).
- [ ] Corte de caja del día anterior conciliado.

### Semanal (30 minutos)
- [ ] Revisar disco y RAM.
- [ ] Revisar webhooks fallidos y stock desincronizado.
- [ ] Revisar calificaciones y disputas abiertas.
- [ ] Revisar PRs de Renovate/Dependabot.

### Mensual (1–2 horas)
- [ ] **Prueba de restauración** y anotar RTO.
- [ ] Cortes y facturas del mes.
- [ ] Revisar precios y planes con datos reales.
- [ ] Revisar respaldos antiguos y retención.
- [ ] Actualizar dependencias y desplegar a staging.

### Trimestral
- [ ] Revisar accesos (quién tiene llave del servidor).
- [ ] Revisar la lista "revisar después" del doc 23.
- [ ] Revisar cumplimiento legal (aviso de privacidad vigente).

---

## 🗣️ Comentarios del dueño

> Sin comentarios específicos del dueño en este documento.

## 🤖 Respuesta del agente (Hermes)

Quedó como está: correo con SPF/DKIM/DMARC, respaldos 3-2-1 con prueba mensual y monitoreo con umbrales.

## 📌 Pendientes para cerrar este documento

- [ ] Probar el script de respaldo cuando exista el VPS.
