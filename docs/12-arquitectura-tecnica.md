# 12 — Arquitectura técnica

> **Arquitectura vigente: MICROSERVICIOS desde el inicio** (decisión del dueño, 29-11-2026).
> El detalle de servicios, contextos, comunicación, saga/outbox, entornos, k3s, pruebas y GitFlow
> está en **`27-microservicios-arquitecturas-entornos-pruebas.md`**.
>
> **Este documento** es la vista de conjunto: stack, hexagonal **dentro de cada servicio**,
> estructura de paquetes, front-end, integraciones, geografía e infraestructura.
>
> ⚠️ **Corregido el 04-12-2026:** versiones anteriores de este documento decían "no microservicios en
> el MVP" y "K8s solo con más de un servidor". Eso **ya no aplica**; se dejó solo lo que sigue siendo
> cierto. Si algo de aquí contradice al doc 27, **manda el 27**.



## 1. Stack propuesto (y dónde me aparto de tu lista)

| Tu propuesta | Propuesta | Motivo |
|---|---|---|
| Java 21 | **Java 21 (LTS)** | Correcto, soporte largo |
| Spring Boot | **Spring Boot 3.x** | Correcto; Security, Validation, Data JPA |
| Spring Security + OAuth2 + JWT | **Spring Security + JWT propio**; OAuth2 solo si hay login social | OAuth2 completo agrega complejidad sin usuario que lo pida |
| JPA | **JPA/Hibernate** para lo transaccional; **JDBC templado** para reportes | Los reportes con JPA son un dolor |
| Angular | **Angular (último LTS) + PWA** | Correcto; PWA cubre móvil en MVP |
| Android + Apple | **PWA primero**; apps nativas en fase 3 | Duplicar apps en MVP es caro |
| SQL Server / MySQL / Oracle | **PostgreSQL** | Ver comparación abajo |
| Docker | **Docker + k3s** en el VPS (Compose solo en la PC del dueño) | Decidido: microservicios desde el inicio (doc 27 §6) |
| K8s | **k3s de un solo nodo** desde el inicio | Permite los 6 servicios con el mismo `docker-compose` de desarrollo; ver doc 27 §6 |
| VPS | **VPS-2 de 8 GB (~$236/mes)**; DEV y QA en la PC del dueño | Decisión 59; ver doc 35 |

### Por qué PostgreSQL y no Oracle/SQL Server/MySQL

| Criterio | PostgreSQL | MySQL | SQL Server | Oracle |
|---|---|---|---|---|
| Licencia | Libre | Libre (GPL) / comercial | Por núcleo | Por núcleo/procesador |
| Costo al crecer | Solo infraestructura | Bajo | Escala por núcleo (referencias de terceros citan ~$1,793/core/año Standard y ~$13,748/core/año Enterprise) | El más alto del mercado |
| Geoespacial (zonas) | **PostGIS** (maduro) | Limitado | Sí | Sí (opción de pago en algunos casos) |
| Multi-inquilino con aislamiento | **RLS nativo** | No equivalente | Row-level security (versión Enterprise) | VPD (opción de pago) |
| Atributos flexibles | **JSONB + GIN** | JSON básico | JSON limitado | JSON limitado |
| Búsqueda de texto | Buena (tsvector) | Básica | Buena | Buena |

Decisión: **PostgreSQL 16+ con PostGIS**. Si algún día un cliente exige Oracle, se migra ese
caso concreto, no la plataforma.

## 2. Arquitectura dentro de cada servicio: hexagonal

Cada microservicio se construye **igual**: hexagonal (puertos y adaptadores) con el dominio en Java
puro. Lo que sigue es el dibujo **de un servicio**, no del sistema completo.

```
┌──────────────────────────────────────────────────────────────┐
│  Adaptadores de entrada                                      │
│  REST (Angular/PWA) · Panel admin · Webhooks (pasarela)       │
└───────────────────────────┬──────────────────────────────────┘
                            │
┌───────────────────────────▼──────────────────────────────────┐
│  Aplicación (casos de uso)                                   │
│  registro · catalogo · busqueda · pedidos · pagos · envios    │
│  reputacion · suscripciones · bot · admin                     │
└───────────────────────────┬──────────────────────────────────┘
                            │
┌───────────────────────────▼──────────────────────────────────┐
│  Dominio (Java puro, sin Spring)                             │
│  Entidades, value objects, reglas, eventos de dominio        │
└───────────────────────────┬──────────────────────────────────┘
                            │
┌───────────────────────────▼──────────────────────────────────┐
│  Adaptadores de salida                                       │
│  JPA/Postgres · Storage (S3/MinIO) · Pasarela · Correo/SMS   │
│  Mapa/rutas · LLM del bot                                    │
└──────────────────────────────────────────────────────────────┘
```

Regla de dependencia: el dominio **no** importa Spring, JPA ni HTTP. Los casos de uso
dependen de **puertos** (interfaces) que los adaptadores implementan.

### Estructura de paquetes (por módulo, no por capa técnica)

```
com.envios
 ├── shared/            (dinero, ids, tiempo, errores, eventos)
 ├── identidad/         (usuario, sesion, kyc, arco)
 ├── negocio/           (negocio, sucursal, horario, suscripcion)
 ├── catalogo/          (categoria, atributo, producto, articulo, precios)
 ├── busqueda/          (índice, filtros, orden)
 ├── pedido/            (carrito, pedido, estados, cancelación)
 ├── pago/              (pago, split, reembolso, conciliación)
 ├── envio/             (zona, asignación, otp, evidencia, repartidor)
 ├── confianza/         (calificación, disputa, antifraude)
 ├── bot/               (intención → filtros, cupo)
 ├── admin/             (planes, zonas, reportes, auditoría)
 └── infraestructura/   (config, seguridad, jdbc, correo, storage)
```

Cada módulo: `domain/`, `application/` (puertos y casos de uso), `adapter/in/`,
`adapter/out/`. Módulos se comunican por interfaces y eventos; **nunca** por acceso directo a
las tablas de otro módulo.

## 3. Front-end

- **Angular** con módulos por área y *lazy loading*.
- **PWA** con caché del catálogo (última vista), instalación y notificaciones web.
- Vistas del comprador: catálogo, búsqueda con filtros, ficha, carrito, checkout, mis pedidos,
  seguimiento, calificar, chat del bot con contador visible.
- Vistas del negocio: panel, productos, pedidos, límites del plan, facturación.
- Vistas admin: negocios, zonas (editor de polígonos), planes, pedidos, reportes, auditoría.
- Diseño mobile-first; el 80% del tráfico será celular.

## 4. Integraciones externas (adaptadores)

| Función | Opción | Nota |
|---|---|---|
| Mapas/geocodificación | Google Maps Platform (de pago) o MapLibre + OSM (gratis) | Revisar términos y costos por 1,000 cargas |
| Pagos | Mercado Pago / Stripe / Conekta | Empezar con la que apruebe la cuenta más rápido |
| Correo | SMTP propio o servicio transaccional | Evitar el correo del hosting |
| SMS/WhatsApp | Proveedor local | Solo para OTP al inicio |
| LLM del bot | API del proveedor elegido | Medir costo por mensaje antes de fijar cupo |
| Facturación | PAC o servicio de timbrado | Fase 2 |
| Almacenamiento de imágenes | MinIO en el VPS o S3 | MinIO evita costo temprano |

## 4 bis. Mapas, geocodificación y catálogos geográficos

| Necesidad | Decisión | Motivo |
|---|---|---|
| Dibujar mapa y cobertura | **MapLibre GL + tiles de OpenStreetMap** (o proveedor de tiles) | Sin costo por carga; suficiente para un municipio |
| Google Maps | Fase 2, solo si hace falta | Se cobra por uso/SKU; el tráfico puede salirse del presupuesto |
| Geocodificación (dirección → coordenadas) | Servicio con límite o geocodificación manual asistida del catálogo | Evita costo por dirección escrita |
| Catálogo de colonias | **SEPOMEX** (CP, colonia, municipio, coordenadas/shapefiles) | Fuente oficial y actualizada |
| Catálogo de municipios | **INEGI** (catálogo único de claves geoestadísticas) | Claves oficiales, sin nombres duplicados |

Regla: el mapa **no** decide la cobertura; la decide la tabla `zona_colonia`. El mapa solo la
muestra. Así una colonia nueva no rompe entregas ni tarifas.

Fuentes: https://www.correosdemexico.gob.mx/SSLServicios/ConsultaCP/CodigoPostal_Exportar.aspx ·
https://www.inegi.org.mx/servicios/catalogounico/ · https://maplibre.org/

## 5. Infraestructura MVP

```
VPS-2 de 8 GB (~€11/mes ≈ $236 MXN) — decisión 59
 ├── k3s (un nodo)
 │    ├── gateway (Spring Cloud Gateway)          ── único expuesto
 │    ├── identidad · catalogo · pedidos · envios · pagos · notificaciones
 │    ├── web (Angular compilado, servido por Nginx)
 │    ├── postgres (+ PostGIS)  ── red interna, nunca expuesto
 │    ├── minio (imágenes)
 │    └── observabilidad (logs y métricas) — se apaga en QA
 ├── QA: se enciende solo al probar (escala a cero)
 ├── Respaldos cifrados a almacenamiento externo (no al mismo VPS)
 └── Monitoreo externo (ping + alerta por correo/Telegram)

PC del dueño (i5-10400F, 16 GB): DEV y QA — ver doc 35
```

- TLS con Let's Encrypt.
- Entornos: `local`, `staging`, `produccion`. Nunca probar en producción.
- CI: compilar, pruebas y análisis en cada push; despliegue manual al inicio (con guion).
- Migraciones de base con Flyway o Liquibase, versionadas en el repositorio.

## 6. Riesgos técnicos y mitigación

| Riesgo | Mitigación |
|---|---|
| El bot cuesta más que el plan | **Ya medido** (doc 07 §12): $0.0019–$0.0458 por mensaje. Con cupo de 10 mensajes/día y respuesta corta, un cliente intensivo cuesta **menos del 1% del plan**. Guardarraíl: alerta si el costo del bot de un negocio supera el **5% de su mensualidad** |
| Búsqueda lenta al crecer | Índices adecuados; si hace falta, motor de búsqueda (OpenSearch) en fase 2 |
| Imágenes pesadas | Compresión al subir, 3 tamaños, CDN o Nginx cache |
| Zonas mal definidas | Editor de polígonos con validación y prueba con direcciones reales |
| Un negocio ve datos de otro | RLS + pruebas específicas de aislamiento |
| Pérdida de datos | Respaldo diario externo + restauración probadamensualmente |

## 7. Lo que **no** se construye (y por qué)

- **CQRS/event sourcing completo** y **service mesh**: complejidad sin usuarios que lo justifiquen.
  (Sí se usa outbox + eventos de dominio, que es lo mínimo para consistencia.)
- **Multi-región / alta disponibilidad geográfica**: un municipio no lo necesita.
- **Kafka**: se resolvió con tabla `outbox` + webhooks (ver doc 23 §5 bis).
- **Apps nativas**: la PWA cubre el MVP (fase 3).
- **Machine learning** para recomendaciones: primero hay que tener datos.
- **Terraform**: docker-compose y runbook; se reconsidera al segundo servidor.

---

## 🗣️ Comentarios del dueño

> «yo quiero microservicios desde el inicio y no pusiste nada de las arquitecturas que te había dicho»

## 🤖 Respuesta del agente (Hermes)

Este documento queda como análisis histórico del monolito. La arquitectura vigente (microservicios, hexagonal, clean code, patrones, entornos, k3s) está en el doc 27.

## 📌 Pendientes para cerrar este documento

- [ ] Nada: leer el 27 como la versión vigente.

---

## 🗣️ Comentarios del dueño (ronda 2)

**«Dices que el bot cuesta más que los planes; hay que validar eso para que no pase.»**
→ **Validado y corregido.** El costo real medido es **$0.0019–$0.0458 MXN por mensaje** (doc 07 §12):
un cliente que usa sus **10 mensajes diarios todos los días** cuesta entre **$0.29 y $13.74 al mes**,
muy por debajo del plan más barato. Lo que había antes ($0.50 por mensaje) era un supuesto mío y
estaba mal. Aun así queda el **guardarraíl**: si el bot de un negocio supera el **5% de su
mensualidad**, salta una alerta al admin.

## ✅ Cierre del documento (04-12-2026)

- **Corregidas las contradicciones**: ya no dice "no microservicios" ni "K8s solo con más de un
  servidor". Ahora apunta al doc 27 como fuente de verdad.
- Infraestructura actualizada al **VPS-2 de 8 GB** con k3s y QA bajo demanda, más la PC del dueño
  para DEV/QA (doc 35).
- El hexagonal se explica **dentro de cada servicio** (no del sistema completo).
- Riesgo del bot resuelto con números reales y alerta del 5%.

**Estado: ✅ CERRADO** (visto bueno final pendiente).
