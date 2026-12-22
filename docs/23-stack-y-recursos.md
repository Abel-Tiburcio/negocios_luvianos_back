# 23 — Stack completo: qué usamos, para qué y cómo

Documento maestro. Cada herramienta dice **para qué sirve en este proyecto**, **cómo la vamos a
usar** y **cuándo entra**. Lo que no se usa se dice explícitamente y con qué se sustituye.

## 0. Herramientas de trabajo (agentes y coordinación)

| Herramienta | Para qué | Cómo la usamos | Cuándo |
|---|---|---|---|
| **Hermes (este agente)** | Coordinar, documentar, revisar y mantener memoria del proyecto | Escribe y actualiza `docs/`, revisa commits, valida que el código cumpla `AGENTS.md`, corre pruebas y verifica resultados | Siempre |
| **Orca (ADE)** | Entorno donde corren los agentes de código con *worktrees* aislados | Cada tarea de código en su worktree/rama; Hermes lanza el trabajo y revisa el resultado | Desde fase 1 |
| **Claude Code** | Implementar funcionalidades completas con contexto del repo | Tareas grandes y bien especificadas (un módulo, una pantalla), con el doc correspondiente como instrucción | Fase 1+ |
| **DeepSeek harness (`dsh`)** | Tareas de código puntuales y rápidas | Cambios chicos (un endpoint, un fix, un test), commits pequeños, uno por objetivo | Fase 1+ |
| **Tú (Abel)** | Decidir y aprobar | Apruebas precios, alcance y `git push`; revisas lo que ve el usuario final | Siempre |

**Regla de convivencia:** un solo agente escribe en una rama a la vez; nadie hace `push` sin tu
aprobación; cada commit cierra un objetivo (no media funcionalidad).

## 1. Backend

| Tecnología | Para qué | Cómo se usa | Por qué esta |
|---|---|---|---|
| **Java 21 (Temurin)** | Lenguaje | Backend completo | LTS, tu stack, soporte largo |
| **Spring Boot 3.x** | Framework | Web + Security + Validation + Data JPA | Estándar para este stack |
| **Arquitectura hexagonal** | Ordenar el código | `domain` puro, `application` con puertos, `adapter/in`, `adapter/out` por módulo | Cambiar base o pasarela sin tocar reglas de negocio |
| **Maven** | Build | `./mvnw clean verify`, wrapper en el repo | Reproducible sin instalar Maven |
| **Flyway** | Migraciones | Un SQL versionado por cambio de esquema | La base evoluciona igual en local, staging y producción |
| **Bean Validation** | Validar entrada | Anotaciones en DTO + reglas de dominio | Un solo lugar para las reglas de formato |

## 2. Base de datos

| Tecnología | Para qué | Cómo se usa | Por qué esta |
|---|---|---|---|
| **PostgreSQL 16** | Base principal | Un esquema; `negocio_id` en toda tabla de negocio | Gratis, robusto, sin costo por núcleo |
| **Row Level Security** | Aislar negocios | `negocio_id = current_setting('app.negocio_id')` | Si el código falla, la base no filtra datos de otro negocio |
| **PostGIS** | Zonas y distancias | Polígonos de asentamientos y distancia entre puntos | Sin PostGIS las geocercas se vuelven cálculo manual |
| **Índices GIN/BTREE** | Velocidad | GIN para texto/JSONB, BTREE para claves y fechas | Búsqueda < 1 s con miles de productos |
| **pg_dump + respaldo externo** | No perder datos | Respaldo diario cifrado fuera del VPS | Un VPS se pierde; un respaldo no |

## 3. Frontend

| Tecnología | Para qué | Cómo se usa | Por qué esta |
|---|---|---|---|
| **Angular (LTS)** | Web de cliente, negocio y admin | Tres áreas con *lazy loading*, mobile-first | Tu stack; estructura clara |
| **PWA** | Instalable y funcional con mala señal | Service worker cachea catálogo y ruta asignada | En Luvianos la cobertura es irregular |
| **Nginx** | Servir frontend | Build estático + proxy a la API + TLS | Simple, rápido, gratis |

## 3 bis. Nginx: para qué lo usamos (sí, y no es opcional)

Nginx es la **puerta de entrada** del sistema. Hace cuatro trabajos que no queremos repartir:

| Trabajo | Qué hace | Ejemplo |
|---|---|---|
| **1. Servir la web** | Entrega los archivos de Angular ya compilados | `https://rutaluvianos.com` carga la app |
| **2. HTTPS** | Termina el cifrado TLS (Let's Encrypt) | Candado en el navegador; el cliente confía |
| **3. Proxy inverso** | Manda `/api/*` al backend y lo demás a la web | El navegador nunca habla directo con Java |
| **4. Reenvío (redirect)** | Redirige el dominio con guion y el `www` al principal | `ruta-luvianos.com` → `rutaluvianos.com` (301) |

### El reenvío de la página, concreto

```nginx
# 1) el dominio con guion y el www mandan al principal
server {
    listen 443 ssl http2;
    server_name ruta-luvianos.com www.rutaluvianos.com www.ruta-luvianos.com;
    return 301 https://rutaluvianos.com$request_uri;
}

# 2) la app y la API
server {
    listen 443 ssl http2;
    server_name rutaluvianos.com;

    # frontend (Angular compilado)
    root /var/www/rutaluvianos;
    location / { try_files $uri $uri/ /index.html; }   # rutas de Angular

    # API
    location /api/ {
        proxy_pass http://app:8080/;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
    }

    # imágenes (servidas con caché larga)
    location /media/ {
        alias /data/minio/public/;
        add_header Cache-Control "public, max-age=31536000, immutable";
    }
}
```

**Por qué el `try_files ... /index.html`:** Angular maneja rutas en el navegador; sin eso, al
recargar en `/pedidos/123` daría 404.

### Lo que Nginx también resuelve
- **Compresión** (gzip/brotli) para que la app cargue rápido con datos móviles.
- **Límite de tamaño de subida** (`client_max_body_size 5m`) coherente con la regla de imágenes.
- **Cabeceras de seguridad** (HSTS, X-Content-Type-Options, Referrer-Policy).
- **Caché** de estáticos (doc §5 ter).

## 4. Imágenes (para no gastar disco ni datos)

| Regla | Valor | Por qué |
|---|---|---|
| Tamaño máximo aceptado | 5 MB por archivo | Rechaza fotos de cámara sin comprimir |
| Redimensión automática | Lado mayor ≤ **1,600 px** | Suficiente para pantalla de celular |
| Miniaturas | 200 px (lista), 600 px (tarjeta), 1,200 px (detalle) | Cada pantalla pide lo que necesita |
| Formato | **WebP calidad 80** (respaldo JPG) | ~30–50 % menos peso que JPG |
| **EXIF eliminado** | Siempre | El EXIF trae **GPS**: revelaría la casa del vendedor |
| Almacenamiento | MinIO en el VPS (S3 compatible) | Sin costo temprano; migrable a nube |
| Entrega | Nginx con caché de un año | El navegador no rebaja la misma foto |
| Cuota por plan | Ej. 200 MB gratis; 2 GB en Pro | Evita que un negocio llene el disco |

Ejemplo: una foto de 4 MB del celular queda en WebP de ~120 KB en tres tamaños → **~95 % menos**.

## 5. Mensajería y eventos: ¿Kafka?

**Decisión: Kafka NO en el MVP.** Lo que necesitamos emitir se resuelve así:

| Necesidad | Solución en MVP | Cuándo cambiar |
|---|---|---|
| Avisar a otro sistema (P1↔P2) | **Webhooks firmados** con reintentos | Con > 10 destinos o alto volumen |
| Eventos internos | **Outbox pattern**: tabla `evento` + job que la procesa | Cuando haya varios servicios que consuman |
| Tareas diferidas | `@Scheduled` + tabla de pendientes | Con millones de tareas o paralelismo real |
| Sincronización de stock | Evento + reconciliación diaria | Si el desfase se vuelve crítico |

Kafka hoy sería un servicio más que operar (memoria, monitoreo, respaldos) para un municipio de
28 mil habitantes. **Disparador para revisarlo:** varios servicios desplegados o integraciones
que exijan *streaming*.

## 5 bis. Glosario: qué es cada pieza (antes de decidir)

### Caché
**Qué es:** guardar una copia de algo que ya se calculó, para no volver a calcularlo/descargarlo.
**Para qué sirve aquí:**
- **Fotos**: el navegador y Nginx guardan la imagen ya descargada; la segunda vez no se pide otra
  vez al servidor (ahorra datos y hace la app rápida en 3G).
- **Catálogo**: la lista de productos de una colonia se guarda unos minutos y no se consulta la
  base en cada visita.
- **Bot**: las preguntas frecuentes se responden desde caché (más rápido y más barato).
**Herramientas:** Nginx `proxy_cache` (gratis, ya instalado), caché en memoria en la app
(Caffeine), y **Redis** si hace falta caché compartida entre instancias. CDN más adelante.

### Kafka
**Qué es:** un **tubo de mensajes**. Un sistema publica "pasó esto" y otros sistemas lo leen
después, sin esperar. **No guarda fotos ni archivos**: solo avisos pequeños de texto/JSON.
**Para qué sirve:** cuando varios sistemas deben enterarse de lo que pasa (pedido pagado, stock
agotado, imagen actualizada) sin acoplarse.
**Sobre las fotos:** los **bytes de la foto nunca viajan por Kafka**. La foto se guarda en
MinIO/S3; Kafka, si existiera, solo llevaría el **aviso** "la foto del producto X cambió" para
que se regeneren miniaturas, se invalide el caché o se replique a la otra plataforma.
**Alternativa sin Kafka:** ese mismo aviso se guarda en una tabla `evento` y un job lo procesa
(patrón *outbox*). Cumple lo mismo, con menos máquinas que mantener.

### Terraform
**Qué es:** **infraestructura como código**. Describes en archivos los servidores, redes y bases
("quiero un VPS de 4 GB, un firewall con estos puertos, un balanceador") y una herramienta los
crea y actualiza sola.
**Para qué sirve:** cuando hay **muchos recursos** o **varios entornos en la nube**, y quieres
poder recrearlos sin errores ni depender de la memoria de alguien.
**Costo:** una herramienta más que aprender y mantener, y un archivo de estado que hay que cuidar.
**Alternativa con un solo VPS:** `docker-compose.yml` + un runbook escrito con los pasos.

### Otras piezas que aparecen
| Término | Qué es | Aquí |
|---|---|---|
| **CDN** | Red de servidores que sirve las fotos desde el punto más cercano | Fase 3, cuando haya volumen |
| **MinIO / S3** | Almacén de archivos (fotos) | MinIO en el VPS |
| **Worker / job** | Proceso que hace tareas en segundo plano (resize, reintentos) | `@Scheduled` + tabla de pendientes |
| **Outbox** | Tabla donde se apuntan los eventos antes de enviarlos, para no perderlos | Sí, desde fase 2 |
| **Webhook** | Aviso HTTP que mandamos a otro sistema | Sí, para P1↔P2 |
| **PWA** | Web que se instala y funciona sin señal | Sí, para el repartidor |
| **Redis** | Base en memoria para caché y colas ligeras | Solo si hace falta |

## 5 ter. Caché: dónde va cada cosa

| Qué se cachea | Dónde | Tiempo | Se invalida cuando |
|---|---|---|---|
| Imágenes de producto | Navegador + Nginx | 1 año (nombre con hash) | Se sube una imagen nueva (nombre distinto) |
| Listado de catálogo por colonia | App (memoria) o Nginx | 1–5 min | Un producto se publica, cambia de precio o stock a 0 |
| Ficha de producto | App | 5 min | Se edita el producto |
| Zonas, tarifas, planes | App | 1 min | El admin cambia la configuración |
| Respuestas frecuentes del bot | App | 1 h | Se edita la respuesta base |
| Respuesta de cotización de envío | No se cachea | — | Depende de la dirección exacta: se calcula siempre |

**Regla:** el **precio y el stock nunca se sirven de caché vieja** al confirmar el pedido: se
revalidan contra la base antes de cobrar.

## 6. Control de versiones y CI/CD

| Pieza | Para qué | Cómo se usa |
|---|---|---|
| **Git** | Historial | Ramas por objetivo: `feat/catalogo-productos`, `fix/cotizador-redondeo` |
| **GitHub** (repo privado) | Colaboración y respaldo | `main` protegida: nadie empuja directo; PR + revisión |
| **GitHub Actions** | CI | Por cada PR: compilar → tests → análisis de dependencias → construir imagen Docker |
| **CD semiautomático** | Desplegar | Merge a `main` → imagen → *staging* automático; **producción con tu aprobación** |
| **Etiquetas** | Versiones | `v0.1.0`, `v0.2.0` por fase del roadmap |
| **Secretos** | Llaves | GitHub Secrets en CI; variables de entorno en el VPS. **Nunca** en el repo |

Pipeline mínimo: `build` → `test` → `lint/analizar` → `docker build` → `deploy staging`.

## 7. Infraestructura como código (Terraform)

**Decisión: Terraform NO en el MVP**, porque hay **un solo VPS**.

| Enfoque | Cuándo | Aquí |
|---|---|---|
| **k3s en el VPS** (Compose solo en la PC del dueño) | 1 VPS | ✅ Lo que usamos |
| **Ansible** | 2–5 servidores o configuración repetible | Fase 3 |
| **Terraform** | Nube (AWS/GCP/Azure), balanceador, réplicas, base gestionada | Al salir del VPS o abrir otro municipio |

Lo que sí se hace desde el día 1: **`docker-compose.yml` versionado**, `.env.example` y un
**runbook** con los pasos exactos para levantar de cero.

## 8. Escalado: si ya no cabe en la VPS

| Señal | Umbral | Acción |
|---|---|---|
| RAM | > 80 % sostenido | Subir de plan (b3-8 → b3-16) |
| CPU | > 70 % sostenido | Igual, o separar PostgreSQL |
| Disco | > 70 % | Mover imágenes a S3/Backblaze |
| Latencia de búsqueda | p95 > 1 s | Índices, caché, luego motor de búsqueda |
| Pedidos/día | > 200 | Cola de trabajos, más repartidores, caché |

Ruta: **(1)** vertical (b3-8 → b3-16) → **(2)** separar servicios (base gestionada, imágenes a
S3) → **(3)** segundo VPS con balanceador → **(4)** Kubernetes solo con varios nodos.

Estimación [no medición]: con **8 GB** (VPS-2, decisión 59), los 6 microservicios + Postgres + MinIO
+ observabilidad (≈ 4.9 GB) atienden cómodamente; con **4 GB no caben** (un solo entorno ya no entra
**50–100 negocios y unos cientos de pedidos al mes**. Después de eso, el cuello es la operación
de reparto, no el servidor.

## 9. Cómo se muestra el precio (producto + envío)

**El vendedor pone el precio del producto; la plataforma calcula el envío según el destino.** No
se esconden en un solo número.

Lo que ve el cliente:
```
Producto: Refresco 2L          $25.00
Producto: Pan                  $15.00
─────────────────────────────────────
Subtotal productos             $40.00
Envío a tu colonia (banda A)    $35.00   ← calculado por destino
─────────────────────────────────────
TOTAL A PAGAR                  $75.00
```
Si el negocio tiene envíos incluidos: `Envío $0.00 (incluido en tu plan)`.

Lo que ve el vendedor:
```
Este pedido: $40.00 de producto
Comisión 5%: $2.00
Envío: $35.00 (lo paga el cliente)
Te depositamos: $38.00
```

Cómo se calcula: (1) el cliente elige dirección → se detecta asentamiento y banda; (2) se cotiza
y se congela 15 min (doc 17); (3) paga el total; (4) la comisión se calcula **solo sobre el
producto**, nunca sobre el envío.

## 10. Recursos, cuentas y trámites

### Software y servicios gratis
Java 21, Spring Boot, Maven, Flyway, PostgreSQL+PostGIS, Angular, Nginx, Docker, MapLibre,
MinIO, Git, GitHub, GitHub Actions (plan gratis), Bruno, UptimeRobot.

### De pago o por cotizar
| Qué | Costo | Cuándo |
|---|---|---|
| **VPS OVH VPS-2** 8 GB | ~€11 ≈ **$236 MXN/mes** (cotizar specs exactas) | Fase 1 |
| Dominios `rutaluvianos.com` + `ruta-luvianos.com` | `[COTIZAR]` | **Ya** |
| TLS Let's Encrypt | Gratis | Fase 1 |
| Respaldos externos | `[COTIZAR]` | Fase 1 |
| Correo del dominio | Gratis–`[COTIZAR]` | Fase 1 |
| Correo transaccional | `[COTIZAR]` | Fase 2 |
| Pasarela de pagos | ~3.6% + $4 `[COTIZAR]` | Fase 4 |
| **LLM del bot** (DeepSeek V4-Flash) | ~$3 MXN por 500 mensajes | Fase 6 |
| SMS/WhatsApp | `[COTIZAR]` por mensaje | Fase 3 |
| PAC de facturación | `[COTIZAR]` | Fase 4 |
| Contador | `[COTIZAR]` | Antes de cobrar |
| Google Play / Apple (apps) | `[COTIZAR]` | Fase 3 |

### Cuentas y trámites
RFC y régimen fiscal · FIEL · CSD (facturación) · **cuenta bancaria exclusiva** · cuenta de
pasarela · WhatsApp Business · cuenta del PAC.

### Documentos legales pendientes
Aviso de privacidad (integral + simplificado) · TyC cliente · TyC negocio · acuerdo del
repartidor · contrato del transportista (fletes) · política de cookies · **revisión legal de la
política de devoluciones** (doc 18).

### Kit físico del repartidor
Casco y guantes · caja térmica · bolsas/empaque · **balanza** · etiquetas · impermeable · soporte
de celular · batería portátil · recibos.

## 11. Cuadro de precios vigente (para aprobar)

### Planes

**Estado: ✅ APROBADO (decisiones 43 y 236).** Los números de abajo ya incluyen el **+25% de lista** que
aprobaste para poder dar el descuento de prepago (decisión 69, opción A).

| Plan | Lista 1 mes | 6 meses (−10%) | 12 meses (−20%) | Comisión | Productos / unidades | Bot | Nodo |
|---|---|---|---|---|---|---|---|
| Gratis | $0 | — | — | 8% | 10 / 50 | 10 msgs | PC |
| Básico | **$170** | $153/mes | **$136/mes** | 5% | 40 / 500 | ❌ | PC |
| Intermedio | **$320** | $288/mes | **$256/mes** | 4% | 100 / 1,500 | ✅ 200 | PC |
| Pro | **$520** | $468/mes | **$416/mes** | 2% | 300 / 5,000 | ✅ 500 | VPS compartida |
| Ultra | **$900** | $810/mes | **$720/mes** | 0% | Sin límite | ✅ 2,000 | VPS propia |

> **Cifras definitivas (decisión 43, 05-12-2026): planes por capacidad** (doc 36). Los precios de arriba ya
> son los de venta; el prepago descuenta 10 % a 6 meses y 20 % a 12 meses. La escalera B y el +25% quedaron
> sin efecto.

### Envío (moto) por banda de distancia

| Banda | Distancia de ida | Tarifa | Fuera de horario (18–20 h) |
|---|---|---|---|
| A Cabecera | 0–3 km | $35 | +50% = $52.50 |
| B Cercana | 3–8 km | $45 + $4/km | +50% |
| C Media | 8–15 km | $60 + $5/km | +50% |
| D Lejana | 15–25 km | $80 + $6/km | +50% |

### Extras

| Concepto | Precio |
|---|---|
| Envío fuera de horario | Tarifa + 50 % (no consume envíos incluidos) |
| Recargo por peso (moto) | $5 por kg arriba de 5 kg |
| Flete en auto | $120 + $9/km |
| Flete en camioneta | $250 + $12/km |
| Flete en camión 3.5 t | $600 + $16/km |
| Comisión de flete para el transportista | 12–15 % |
| Paquete de temporada (ej. Navidad) | `[POR DEFINIR]` |

> Todo esto es **configuración administrable**: se cambia desde el panel sin tocar código.

## 12. Lo que aún falta decidir

- **Cifras finales del cuadro de precios (§11)** y cuál escalera se usa (43).
- **Quién paga la comisión de la pasarela** (44).
- Precio de los paquetes de temporada.
- Tarifa de fletes > 25 km o fuera del municipio.
- Subsidio del envío por el negocio (pospuesto).
- Propina del repartidor (fase 2).

**Ya resueltos** (estaban aquí y salieron): VPS definitivo (59: VPS-2 8 GB), k3s desde el inicio,
tamaño de imagen y cuota por plan (§4), app nativa vs PWA (PWA en el MVP).

## 13. Lista de "revisar después" (con disparador)

| Pieza | Hoy | Se revisa cuando |
|---|---|---|
| **Kafka** | No. Outbox + webhooks | Haya varios servicios o un tercero exija streaming |
| **Terraform** | No. k3s + runbook escrito | Se pase a nube o a más de un servidor |
| **Redis** | No. Caché en memoria | Haya más de una instancia de la app (caché compartida) |
| **CDN** | No. Nginx | El tráfico de imágenes salga del VPS o haya usuarios fuera del municipio |
| **Motor de búsqueda (OpenSearch)** | No. PostgreSQL | La búsqueda p95 pase de 1 s con > 20,000 productos |
| **Kubernetes multi-nodo** | No; se usa **k3s de un solo nodo** desde el inicio | Haya varios servidores y necesidad de autoescalado |
| **App nativa de repartidor** | No. PWA | Se necesite GPS en segundo plano real con la pantalla apagada |
| **Balanceador** | No | Segundo VPS |
| **Réplica de lectura de base** | No | Reportes empiecen a frenar la operación |

Cada fila queda aquí para no perderla: no es "no lo necesitamos nunca", es "no lo necesitamos
todavía y sabemos qué señal lo dispara".

---

## 🗣️ Comentarios del dueño

> «no veo Kafka… tampoco CI/CD, Terraform, Git… cómo vamos a hacer si ya no cabe en la VPS» · «falta cache»

## 🤖 Respuesta del agente (Hermes)

Aplicado: caché (§5 ter), glosario de Kafka/Terraform/CDN (§5 bis), CI/CD (§6), Terraform (§7), escalado con umbrales (§8) y lista de 'revisar después' (§13).

## 📌 Pendientes para cerrar este documento

- [x] VPS base: **VPS-2 de 8 GB** (decisión 59).

---

## 🗣️ Comentarios del dueño (ronda 2)

> «aqui seria revisar como poder bajar la calidad en la imagen, es decir el front puede soportar cualquier imagen con la resolucion que sea y el peso que sea, pero ya el front baja la calidad y el tamaño y cuando se pasa al back lo mismo le baja la calidad normal y la pone con la extencion que sea la mejor para poderla guardar?»

## 🤖 Respuesta del agente

Sí, y de hecho **debe hacerse en los dos lados**, porque el front no es de fiar (alguien puede
llamar la API directo con una foto de 20 MB).

### Pipeline completo

| Etapa | Qué hace | Dónde |
|---|---|---|
| 1. **Front** (Angular) | Antes de subir: recorta a 1,600 px de lado mayor, convierte a WebP q80, muestra la vista previa | Navegador |
| 2. **Validación** | Rechaza > 5 MB o formato no permitido (jpg, png, webp, heic) | Backend |
| 3. **Recompresión** | Vuelve a procesar siempre (nunca confía en el front): 1,600 px, WebP q80, genera 3 tamaños | Backend |
| 4. **EXIF** | Se elimina (incluye GPS: revelaría la casa del vendedor) | Backend |
| 5. **Guardado** | Nombre único con hash + guardado en MinIO | Backend |
| 6. **Servido** | Nginx con caché de 1 año; el navegador solo baja la miniatura que necesita | Nginx |

Formatos: **HEIC** (iPhone) se convierte a WebP; si el navegador no soporta WebP, se sirve JPG de
respaldo. Resultado típico: foto de 4 MB → **~120 KB** (95 % menos).

## 📌 Pendientes para cerrar

- [x] Tamaño máximo de imagen: **5 MB de entrada**; salida 1,600 px en WebP con 3 tamaños.
- [x] Cuota por plan: **200 MB** Gratis y Básico · **1 GB** Negocio · **2 GB** Pro (ampliable).

---

## 🗣️ Comentarios del dueño (ronda 3) y cierre

Se revisó el documento completo el 04-12-2026. Correcciones aplicadas:

| Problema encontrado | Corrección |
|---|---|
| Sección **"4.1 dudas"** vacía | Eliminada |
| El cuadro de precios (§11) seguía con la escalera vieja ($300/$600/$1,200) | Actualizado al **+25% de lista aprobado** (375/750/1,500) con las columnas de 6 y 12 meses; la "escalera para Luvianos" queda marcada como **alternativa no aprobada** |
| §13 decía **Kubernetes: No** | Ahora: **k3s de un nodo sí**, multi-nodo después |
| §13 y §6 decían **Compose + runbook** | **k3s** en el VPS; Compose solo en la PC del dueño |
| Estimación de RAM con **4 GB** | **8 GB** (microservicios ≈ 4.9 GB); con 4 GB no caben |
| §12 listaba pendientes ya resueltos | Movidos a "ya resueltos"; quedan solo la 43 y la 44 |
| Pendientes de imagen y VPS sin cerrar | Cerrados (5 MB, cuotas por plan, VPS-2) |

**Estado: ✅ CERRADO** (visto bueno final pendiente) — queda abierto lo de precios (43) y pasarela (44),
que por acuerdo van al final.
