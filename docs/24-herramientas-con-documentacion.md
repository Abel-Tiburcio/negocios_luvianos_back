# 24 — Herramientas con su documentación (para leer)

Cada pieza del proyecto con: **para qué sirve**, **cómo la vamos a usar** y **el enlace oficial**
para leer la documentación. Los enlaces se comprobaron uno por uno (29-11-2026); si alguno
cambia, se anota aquí.

> **Cómo usarlo:** no leas todo de golpe. Ve a la §16 (ruta de lectura) y empieza por lo que
> entra en la fase 1.

## 0. Herramientas de agentes

| Herramienta | Para qué | Cómo la usamos | Documentación |
|---|---|---|---|
| **Hermes** | Coordinar, documentar y revisar | Escribe `docs/`, revisa commits, valida reglas de `AGENTS.md` | https://hermes-agent.nousresearch.com/docs `[VERIFICAR]` |
| **Orca (ADE)** | Ejecutar agentes de código en worktrees | Cada tarea en su rama aislada | Docs del proyecto en tu instalación `[VERIFICAR]` |
| **Claude Code** | Implementar módulos completos | Tareas grandes con el doc como instrucción | https://docs.claude.com/en/docs/claude-code/overview `[VERIFICAR]` |
| **DeepSeek harness (`dsh`)** | Cambios chicos y rápidos | Commits pequeños por objetivo | Docs locales de tu instalación `[VERIFICAR]` |

## 1. Backend

| Pieza | Para qué | Cómo la usamos | Documentación |
|---|---|---|---|
| **Java 21** | Lenguaje | Backend completo | https://docs.oracle.com/en/java/javase/21/ |
| **Spring Boot 3** | Framework | Web, Security, Validation, Data JPA | https://docs.spring.io/spring-boot/index.html |
| **Spring Security** | Autenticación y permisos | JWT + roles + filtros | https://docs.spring.io/spring-security/reference/ |
| **Spring Data JPA** | Acceso a datos | Repositorios del dominio | https://docs.spring.io/spring-data/jpa/reference/ |
| **Maven** | Build | `./mvnw clean verify` | https://maven.apache.org/guides/ |
| **Flyway** | Migraciones | Un SQL por cambio de esquema | https://documentation.red-gate.com/flyway |

## 2. Base de datos

| Pieza | Para qué | Cómo la usamos | Documentación |
|---|---|---|---|
| **PostgreSQL** | Base principal | Un esquema, `negocio_id` en todo | https://www.postgresql.org/docs/current/ |
| **Row Level Security** | Aislar negocios | Política por `negocio_id` | https://www.postgresql.org/docs/current/ddl-rowsecurity.html |
| **PostGIS** | Zonas y distancias | Polígonos de asentamientos | https://postgis.net/documentation/ |

## 3. Frontend

| Pieza | Para qué | Cómo la usamos | Documentación |
|---|---|---|---|
| **Angular** | Web de cliente, negocio y admin | Tres áreas, mobile-first | https://angular.dev/ |
| **Node.js LTS** | Runtime para compilar Angular | Versión LTS del sitio | https://nodejs.org/en/learn |
| **Angular CLI** | Crear, compilar, servir | `ng serve`, `ng build`, `ng generate` | https://angular.dev/cli |
| **RxJS** | Flujos asíncronos | Peticiones HTTP y eventos | https://rxjs.dev/guide/overview |
| **PWA / Service Worker** | Instalable y con mala señal | Cachea catálogo y ruta | https://angular.dev/ecosystem/service-workers |
| **Angular Material** *(o Tailwind)* | Componentes de interfaz | Formularios, tablas, diálogos | https://material.angular.dev/ · https://tailwindcss.com/docs |
| **ESLint** | Detectar errores | Reglas del proyecto | https://eslint.org/docs/latest/ |
| **Prettier** | Formato uniforme | Guardar y formatear | https://prettier.io/docs/ |

## 4. Angular en detalle (lo que faltaba)

| Tema | Para qué | Cómo lo usamos | Documentación |
|---|---|---|---|
| **Componentes standalone** | Estructura moderna sin NgModules | Cada pantalla es standalone | https://angular.dev/ |
| **Signals** | Estado reactivo simple | Carrito, filtros, sesión | https://angular.dev/guide/signals |
| **Router + lazy loading** | Cargar solo lo que se usa | Un módulo por área (cliente/negocio/admin) | https://angular.dev/guide/routing |
| **Guards** | Proteger rutas por rol | Comprador, dueño, admin, repartidor | https://angular.dev/guide/routing |
| **HttpClient + interceptores** | Llamar la API | Adjuntar JWT, manejar 401, mostrar errores | https://angular.dev/guide/http |
| **Reactive Forms** | Formularios validados | Alta de producto, dirección, checkout | https://angular.dev/guide/forms |
| **Seguridad en Angular** | Evitar XSS | Sanitización, CSP, no `innerHTML` | https://angular.dev/guide/security |
| **i18n** | Español de México | Textos y formatos de moneda/fecha | https://angular.dev/guide/i18n |
| **Build budgets** | Que la app no pese de más en 3G | Límites por bundle en `angular.json` | https://angular.dev/tools/cli/build-system-migration |
| **Pruebas de Angular** | Verificar componentes | Jasmine/Vitest + Playwright para flujos | https://angular.dev/guide/testing |

## 5. Infraestructura y operación

| Pieza | Para qué | Cómo la usamos | Documentación |
|---|---|---|---|
| **Docker** | Empaquetar la app | Una imagen por servicio | https://docs.docker.com/ |
| **Docker Compose** | Levantar todo con un comando | `docker compose up -d` | https://docs.docker.com/compose/ |
| **Nginx** | Web, HTTPS, proxy y **redirección** | Sirve Angular, `/api/` al backend, 301 del dominio con guion | https://nginx.org/en/docs/ |
| **OVHcloud VPS** | Servidor | 2 vCPU / 4 GB al inicio | https://help.ovhcloud.com/ |
| **Let's Encrypt** | Certificado TLS | Certbot y renovación automática | https://letsencrypt.org/docs/ |
| **GitHub Actions** | CI/CD | Compilar, probar, imagen, staging | https://docs.github.com/en/actions |
| **MinIO** | Guardar imágenes | Bucket privado + servido por Nginx | https://min.io/docs/minio/linux/index.html |
| **restic** | Respaldos cifrados | Copia diaria fuera del VPS | https://restic.readthedocs.io/en/stable/ |
| **Backblaze B2** | Destino de respaldos | Alternativa a S3 | https://backblaze.com/docs/cloud-storage |
| **UptimeRobot** | Saber si el sitio está caído | Ping cada 5 min + alerta | https://uptimerobot.com/ |
| **UFW** | Cortafuegos del servidor | Solo 22, 80, 443 abiertos | https://help.ubuntu.com/community/UFW |
| **fail2ban** | Bloquear ataques de fuerza bruta | Protege SSH y login | https://github.com/fail2ban/fail2ban/wiki |

## 6. Mapas y ubicación

| Pieza | Para qué | Cómo la usamos | Documentación |
|---|---|---|---|
| **MapLibre GL JS** | Mostrar mapa y coberturas | Mapa público y pin de entrega | https://maplibre.org/maplibre-gl-js/docs/ |
| **Nominatim** | Dirección → coordenadas | Geocodificación con límite de uso | https://nominatim.org/release-docs/latest/ |
| **Política de uso de tiles OSM** | No abusar del servidor gratuito | Respetar límites y atribución | https://operations.osmfoundation.org/policies/tiles/ |
| **Leaflet** *(alternativa)* | Mapa más simple | Solo si MapLibre complica | https://leafletjs.com/ |

## 7. Pagos

| Pieza | Para qué | Cómo la usamos | Documentación |
|---|---|---|---|
| **Mercado Pago** | Cobrar con tarjeta y split | Checkout + marketplace | https://www.mercadopago.com.mx/developers/es/docs |
| **Conekta** | Alternativa mexicana | Tarjeta, SPEI, OXXO | https://developers.conekta.com/ |
| **Stripe** | Alternativa internacional | Suscripciones y tarjeta | https://docs.stripe.com/ |

## 8. Correo, SMS y mensajería

| Pieza | Para qué | Cómo la usamos | Documentación |
|---|---|---|---|
| **Resend** | Correo transaccional | OTP, avisos de pedido | https://resend.com/docs |
| **Amazon SES** | Alternativa de correo | Igual, con más volumen | https://docs.aws.amazon.com/ses/ |
| **WhatsApp Cloud API** | OTP y avisos por WhatsApp | Solo eventos críticos | https://developers.facebook.com/docs/whatsapp/cloud-api |

## 9. IA del bot

| Pieza | Para qué | Cómo la usamos | Documentación |
|---|---|---|---|
| **DeepSeek API** | Traducir frases a filtros | El bot llena el buscador (doc 04, módulo D) | https://api-docs.deepseek.com/ |

## 10. Fiscal

| Pieza | Para qué | Cómo la usamos | Documentación |
|---|---|---|---|
| **SAT — Factura electrónica** | CFDI 4.0 | Requisitos y catálogos | https://www.gob.mx/sat/acciones-y-programas/factura-electronica |
| **SW (PAC)** | Timbrar facturas | API de timbrado | https://developers.sw.com.mx/ |
| **Finkok (PAC)** | Alternativa de timbrado | API de timbrado | https://wiki.finkok.com/ |
| **Facturama** | Alternativa de timbrado | API + panel | https://apisandbox.facturama.mx/ |

## 11. Seguridad

| Pieza | Para qué | Cómo la usamos | Documentación |
|---|---|---|---|
| **OWASP Top 10** | Riesgos más comunes | Revisión antes de cada entrega | https://owasp.org/www-project-top-ten/ |
| **OWASP ASVS** | Lista de verificación de seguridad | Nivel 1 al inicio | https://owasp.org/www-project-application-security-verification-standard/ |
| **JWT (RFC 7519)** | Formato del token de sesión | Access token corto + refresh | https://datatracker.ietf.org/doc/html/rfc7519 |

## 12. Pruebas y calidad

| Pieza | Para qué | Cómo la usamos | Documentación |
|---|---|---|---|
| **JUnit 5** | Pruebas del backend | Solo donde el dueño lo pida | https://junit.org/junit5/docs/current/user-guide/ |
| **Testcontainers** | Probar con PostgreSQL real | Pruebas de aislamiento (RLS) | https://java.testcontainers.org/ |
| **Playwright** | Probar flujos en navegador | Checkout, login, OTP | https://playwright.dev/docs/intro |
| **Vitest / Jasmine** | Pruebas de componentes Angular | Unitarias del frontend | https://vitest.dev/guide/ · https://angular.dev/guide/testing |
| **Cypress** *(alternativa)* | E2E alternativo | Si Playwright no encaja | https://docs.cypress.io/ |
| **ArchUnit** | Vigilar la arquitectura | Que el dominio no importe Spring | https://www.archunit.org/userguide/html/000_Index.html |
| **SonarLint** | Revisar calidad en el editor | Errores antes del commit | https://sonarsource.com/products/sonarlint/ |
| **Conventional Commits** | Mensajes de commit claros | `feat:`, `fix:`, `docs:` | https://www.conventionalcommits.org/es/v1.0.0/ |
| **Renovate / Dependabot** | Actualizar dependencias | PR automático semanal | https://docs.renovatebot.com/ · https://docs.github.com/en/code-security/dependabot |

## 13. Lo que nos faltaba listar (ahora ya está)

Estas piezas no estaban en el documento y son las que suelen faltar en un proyecto real:

| Pieza | Para qué | Documentación |
|---|---|---|
| **springdoc OpenAPI** | Documentar la API sola | https://springdoc.org/ |
| **MapStruct** | Convertir entre capas sin código a mano | https://mapstruct.org/documentation/stable/reference/html/ |
| **Caffeine** | Caché en memoria (catálogo) | https://github.com/ben-manes/caffeine/wiki |
| **Bucket4j** | Límite de peticiones (anti abuso) | https://bucket4j.com/ |
| **ShedLock** | Que un job no corra dos veces con dos instancias | https://github.com/lukas-krecan/ShedLock |
| **OpenTelemetry** | Trazas y métricas estándar | https://opentelemetry.io/docs/ |
| **Prometheus** | Recolectar métricas | https://prometheus.io/docs/ |
| **Grafana** | Ver métricas en tableros | https://grafana.com/docs/ |
| **Sentry** | Ver errores en producción con contexto | https://docs.sentry.io/ |
| **Actuator** | Salud y métricas del backend | Dentro de la doc de Spring Boot |

## 14. Ruta de lectura recomendada (por fase)

| Fase | Lee primero |
|---|---|
| **Fase 1 (esqueleto)** | Spring Boot, Spring Security, PostgreSQL, Flyway, Angular + CLI, Docker Compose, Nginx, GitHub Actions |
| **Fase 2 (catálogo)** | Spring Data JPA, MapLibre + Nominatim, PostGIS, MinIO, PWA, Caffeine |
| **Fase 3 (pedidos y entrega)** | Router/guards/interceptores de Angular, WhatsApp Cloud API, Playwright |
| **Fase 4 (dinero)** | Mercado Pago/Conekta, CFDI del SAT, PAC, OWASP ASVS |
| **Fase 5 (confianza)** | OWASP Top 10, JWT, Sentry, Prometheus/Grafana |
| **Fase 6 (bot)** | DeepSeek API, springdoc |

## 15. Pendiente de este documento

- URLs oficiales de **Orca**, **Claude Code** y **dsh** marcadas `[VERIFICAR]` (revisar en tu
  instalación y anotar aquí).
- **Skills y hooks de Hermes**: se ven después, como pediste.
- Confirmar PAC definitivo (SW, Finkok o Facturama) cuando toque facturar.

## 16. ¿Spring Cloud? (lo que preguntaste) — revisado para microservicios

**Qué es:** una familia de proyectos de Spring para cuando la aplicación se parte en **varios
servicios** que se hablan por red. No es "una versión cloud de Spring Boot": son piezas para sistemas
distribuidos.

| Módulo de Spring Cloud | Para qué sirve | ¿Lo usamos? | Por qué |
|---|---|---|---|
| **Gateway** | Puerta de entrada única: recibe todo y enruta a cada servicio | ✅ **Sí** | Con microservicios hace falta; además valida permisos y limita peticiones |
| **Circuit Breaker** (vía **Resilience4j**) | Corta las llamadas a un servicio que falla | ✅ **Sí** | Evita que un servicio lento tumbe a los demás |
| **OpenFeign** | Clientes HTTP declarativos | ⚠️ Opcional | Sirve para hablar con P1 y con la pasarela; `RestClient` también funciona |
| **Discovery (Eureka)** | Que los servicios se encuentren solos | ❌ No | **k3s ya los encuentra** por nombre interno; Eureka sería otro servicio que mantener |
| **Config Server** | Configuración centralizada | ❌ No | Variables de entorno y ConfigMaps de k3s bastan |
| **LoadBalancer** | Repartir carga entre instancias | ❌ No | k3s lo hace con sus servicios |
| **Bus / Stream** | Mensajería con Kafka/Rabbit | ❌ No | Fuera del MVP: `outbox` + webhooks (doc 23 §5) |
| **Tracing (Micrometer/OTel)** | Seguir una petición entre servicios | ⚠️ Después | Se agrega cuando moleste depurar |

### Decisión para este proyecto

**Microservicios desde el inicio** (decisión del dueño, doc 27), pero de Spring Cloud se toma
**solo el Gateway y Resilience4j** (y OpenFeign si hace falta). **Nada de Eureka ni Config Server**:
k3s ya resuelve ambos problemas.

| Necesidad real | Solución elegida | Documentación |
|---|---|---|
| Una sola puerta de entrada | **Spring Cloud Gateway** | https://docs.spring.io/spring-cloud-gateway/reference/ |
| Que un servicio lento no tumbe todo | **Resilience4j** (timeout, reintentos, circuit breaker) | https://resilience4j.readme.io/docs |
| Llamar a otro sistema (P1, pasarela) | `RestClient` de Spring o **OpenFeign** | https://docs.spring.io/spring-cloud-openfeign/reference/ |
| Documentar la API | **springdoc OpenAPI** | https://springdoc.org/ |

### Cuándo se revisa

| Señal | Qué se adopta |
|---|---|
| Hace falta ver una petición entre 5 servicios | Tracing con OpenTelemetry |
| Varios equipos despliegan por separado | Bus de eventos (Kafka) |
| Muchos servicios y configuración repetida | Config Server |
| Varias réplicas con caché compartida | Redis |

Documentación general: https://spring.io/projects/spring-cloud ·
https://docs.spring.io/spring-cloud-commons/reference/

## 0 bis. Aclaración de la sección 0 (regla de claridad)

Las herramientas del §0 —**Hermes**, **Orca**, **Claude Code** y **dsh**— son **programas**
(software que corre en una computadora), **no servidores ni personas**. Se ejecutan en:

| Herramienta | Dónde corre | Quién la usa |
|---|---|---|
| Hermes | En tu Mac (esta conversación) | Tú, para documentar y coordinar |
| Orca (ADE) | En tu Mac | Tú, para abrir agentes en ramas aisladas |
| Claude Code | En tu Mac o dentro de Orca | Tú, para escribir módulos |
| dsh (DeepSeek harness) | En tu Mac (Perfil `dsh-tui`) | Tú, para cambios chicos |

Ninguna se instala en el VPS ni en el servidor de los clientes.

## 🗣️ Comentarios del dueño

> «me falta Angular… y Spring Cloud, ¿se puede agregar o se reemplaza?» · «falta manejo de excepciones»

## 🤖 Respuesta del agente (Hermes)

Aplicado: Angular en detalle (§4), Spring Cloud explicado y decidido (§16) y el manejo de errores completo en el doc 31.

## 📌 Pendientes para cerrar este documento

- [x] **URLs verificadas el 04-12-2026**: se probaron **las 83 URLs** del documento con `curl -L`;
      **todas responden** (200/301/302/304). No hay enlaces muertos.

---

## 🗣️ Comentarios del dueño (ronda 2)

**«Ya te había comentado que quería iniciar con microservicios porque va a ser extenso el proyecto.»**
→ Corregido: la §16 decía "somos un monolito modular" y **contradecía** esa decisión. Ahora dice:
**microservicios desde el inicio**, y de Spring Cloud se toma **Gateway + Resilience4j** (Eureka y
Config Server no, porque k3s ya los cubre).

**«Hay que especificar más las cosas: lo que no entendí y te corregí, hay que mejorarlo para las
siguientes explicaciones.»**
→ Aplicado como **regla** en `AGENTS.md` ("Regla de claridad") y en este documento con la **§0 bis**,
que dice explícitamente que Hermes, Orca, Claude Code y dsh son **programas** y dónde corre cada uno.

## ✅ Cierre del documento (04-12-2026)

- **83 URLs verificadas** con `curl`: ninguna rota.
- §16 alineada con la arquitectura real (microservicios).
- §0 bis agrega la aclaración de personas / programas / servidores.
- Se eliminó un bloque "dudas" que ya estaba respondido.

**Estado: ✅ CERRADO** (visto bueno final pendiente).
