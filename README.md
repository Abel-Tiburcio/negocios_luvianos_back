# Ruta Luvianos — plataforma de pedidos y entregas locales

**Nombre del proyecto:** Ruta Luvianos (decisión del dueño, 29-11-2026).
**Dominio:** `rutaluvianos.com` (principal) — `ruta-luvianos.com` se compra también y redirige.
**Mercado inicial:** Luvianos, Estado de México (rural).

> Documentación **previa** al código. Aquí no hay todavía ni una línea de implementación:
> primero se decide, se escribe y se aprueba; después se programa.

## Qué es

Una plataforma donde **negocios locales** publican sus productos y **clientes** los piden
a domicilio, con reparto dentro de **zonas** definidas por el administrador. El negocio
paga una **mensualidad** por estar en la plataforma; el cliente paga el producto y el envío.

Dos caras del mismo sistema:

1. **Catálogo + pedidos** (software, costo marginal casi cero) → se cobra por suscripción.
2. **Reparto de última milla** (operación física, costo variable por viaje) → se cobra por envío.

## Estado del proyecto

| Fase | Estado |
|---|---|
| Idea y requisitos | ✅ cerrados |
| Documentación | ✅ **64 documentos** · decisiones numeradas en `docs/14` |
| Microservicio `identidad` | ✅ dominio + casos de uso + PostgreSQL + API REST — **405 pruebas verdes** |
| Otros servicios (catálogo, pedidos, envíos, pagos) | ⏳ pendientes |
| Cuentas y conexiones (dominio, correo, pagos) | ⏳ ver `docs/58` (depende de trámites del dueño) |

### Auditoría

[Cumplimiento de arquitectura](docs/auditoria-arquitectura.md) — 10 reglas con salida real, actualizada en cada entrega.

### Versión de la API

Hoy: **`/v1`** — ver [CHANGELOG.md](CHANGELOG.md) y la política en `docs/63`.

### Pruebas

| Suite | Qué cubre | Cómo se corre |
|---|---|---|
| Núcleo | dominio + casos de uso (Java puro) | `./scripts/test-identidad.sh` |
| Persistencia | repositorios contra PostgreSQL real | `./scripts/test-persistencia.sh` |
| API | contrato HTTP, errores, CORS, traza | `./scripts/test-api.sh` |
| **Todo** | las tres anteriores | `./scripts/test-todo.sh` |

---

## Cómo levantar el proyecto

> **Puertos de este proyecto: PostgreSQL `5423` y API `8070`.**
> Los puertos `5434` y `8080` son del **otro proyecto** (Tortillerías, que ya corre ahí): por eso aquí se usan
> 10 menos. Si algo no responde, revisa primero que no estés mirando el puerto equivocado.

```bash
# 1) Base de datos (PostgreSQL 16, desechable para desarrollo)
docker compose -f infra/docker-compose.yml up -d

# 2) Clave privada que firma el token de acceso (RS256). Se genera UNA vez, FUERA del repo
#    (los *.pem están en .gitignore, pero aun así no la guardes dentro del proyecto)
mkdir -p ~/.rutaluvianos && openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 \
  -out ~/.rutaluvianos/jwt-privada.pem && chmod 600 ~/.rutaluvianos/jwt-privada.pem
export IDENTIDAD_JWT_CLAVE_PRIVADA_RUTA=~/.rutaluvianos/jwt-privada.pem

# 3) Aplicación
cd services/identidad && ./mvnw spring-boot:run      # API en http://localhost:8070

# 4) Comprobar que está viva
curl http://localhost:8070/actuador/salud
# → {"estado":"ok","base":"ok"}

# 4b) La clave PÚBLICA con la que otros servicios validan el token (JWKS, sin autenticación)
curl http://localhost:8070/.well-known/jwks.json

# 5) Registrarse de prueba
curl -i -X POST http://localhost:8070/v1/usuarios \
  -H 'Content-Type: application/json' \
  -d '{"nombre":"Ana","apellidos":"López","correo":"ana@correo.com",
       "telefono":"+527891234567","contrasena":"una frase muy larga 2026"}'
```

| Si ves… | Suele ser |
|---|---|
| `Connection refused` en `5423` | El contenedor no está arriba: `docker compose up -d` |
| `Schema-validation: missing table` | Faltan las migraciones: Flyway corre al arrancar; revisa el log |
| `Port 8070 was already in use` | Otra instancia viva: `lsof -iTCP:8070` |
| Todo responde pero `base: error` | La base no contesta: `docker ps` y `docker logs rutaluvianos-postgres` |
| `Falta la clave privada de firma del JWT` al arrancar | No exportaste `IDENTIDAD_JWT_CLAVE_PRIVADA_RUTA` (paso 2): es obligatoria; debe ser un PEM PKCS#8 de RSA de 2048 bits o más |
| `La clave privada de firma del JWT es inválida` | El PEM está cifrado, es PKCS#1 (`BEGIN RSA PRIVATE KEY`) o es más corto de 2048 bits: genera otra con el comando del paso 2 |
| Un token de antes del cambio da 401 | Es lo esperado: al pasar a RS256 se cerraron todas las sesiones (decisión 255); hay que volver a iniciar sesión |

**Nada de credenciales en el repo:** las variables van en `.env` (copia `.env.example`). Ver `docs/60`.

## Cómo leer esta documentación

| # | Documento | Para qué sirve |
|---|---|---|
| 00 | [Plan de documentación](docs/00-plan-documentacion.md) | Qué documentos habrá, en qué orden y quién decide cada uno |
| 01 | [Revisión de tu idea](docs/01-revision-de-tu-idea.md) | Lo que pediste, huecos detectados, mejoras propuestas, contradicciones a resolver |
| 02 | [Visión y alcance](docs/02-vision-y-alcance.md) | Problema, propuesta de valor, alcance del MVP y lo que queda fuera |
| 03 | [Roles y permisos](docs/03-roles-permisos.md) | Quién es quién y qué puede ver/hacer cada uno |
| 04 | [Requisitos funcionales](docs/04-requisitos.md) | Historias y criterios de aceptación numerados (RF-xx) |
| 05 | [Catálogo y categorías](docs/05-catalogo-y-categorias.md) | Cómo un juguete y una comida tienen campos distintos sin caos |
| 06 | [Modelo de datos](docs/06-modelo-de-datos.md) | Entidades, relaciones y por qué una sola base y no una por negocio |
| 07 | [Monetización y precios](docs/07-monetizacion-y-precios.md) | Planes, límites, y cómo calcular precios con costos reales |
| 08 | [Envíos y logística](docs/08-envios-y-logistica.md) | Zonas, pesos, código de entrega, estados del pedido, repartidores |
| 09 | [Pagos y facturación](docs/09-pagos-y-facturacion.md) | Tarjeta, SPEI, efectivo, split, CFDI 4.0 |
| 10 | [Seguridad y confianza](docs/10-seguridad-y-confianza.md) | Identidad, antiffraude, reputación, disputas |
| 11 | [Legal México](docs/11-legal-mexico.md) | Datos personales (ley 2025), consumidor, fiscal, repartidores, marcas |
| 12 | [Arquitectura técnica](docs/12-arquitectura-tecnica.md) | Hexagonal, módulos, stack, base de datos, despliegue |
| 13 | [Roadmap del MVP](docs/13-roadmap-mvp.md) | Fases, entregables y criterio de "terminado" |
| 14 | [Decisiones pendientes](docs/14-decisiones-pendientes.md) | Lo que **tú** tienes que decidir antes de programar |
| 15 | [API pública](docs/15-api-publica.md) | Integración REST por negocio con API key: catálogo, stock, pedidos y webhooks |
| 16 | [Sincronización catálogo y stock](docs/16-sincronizacion-catalogo-stock.md) | Pasar productos a la plataforma y descontar stock en el sistema original |
| 17 | [Cotizador y cobro del envío](docs/17-cotizador-y-cobro-envio.md) | Fórmula por distancia, congelado de la cotización y cuándo se cobra |
| 18 | [Devoluciones y garantías](docs/18-devoluciones-y-garantias.md) | Retracto, garantía, quién paga el traslado y qué dice en los términos |
| 19 | [Calendario comercial](docs/19-calendario-comercial.md) | Eventos del año en México (fijos y movibles) para campañas y paquetes de temporada |
| 20 | [Pedidos programados](docs/20-pedidos-programados.md) | Pedir para otro día: pago anticipado y qué pasa si se agotaron los envíos del plan |
| 21 | [Fiscal y dinero de terceros](docs/21-fiscal-y-dinero-de-terceros.md) | Qué pasa con el SAT cuando el dinero entra a tu cuenta y luego va al negocio |
| 22 | [Fletes y transportistas](docs/22-fletes-y-transportistas.md) | Servicio aparte para cargas que no caben en moto (auto, camioneta, camión) |
| 23 | [Stack y recursos](docs/23-stack-y-recursos.md) | Stack completo con el para qué y el cómo: backend, base, imágenes, Kafka sí/no, CI/CD, Terraform, escalado, cuentas y **cuadro de precios** |
| 24 | [Herramientas con documentación](docs/24-herramientas-con-documentacion.md) | Cada herramienta con su para qué, cómo se usa y el enlace oficial para leer |
| 25 | [Operación: correo, respaldos y monitoreo](docs/25-operacion-correo-respaldos-monitoreo.md) | Lo del día a día: correos que sí llegan, respaldos que sí restauran, alertas que sí avisan |
| 26 | [Seguridad del servidor y accesos](docs/26-seguridad-servidor-accesos.md) | SSH con llaves, cortafuegos, secretos, 2FA y qué hacer si algo se compromete |
| 27 | [Microservicios, entornos, pruebas y Git](docs/27-microservicios-arquitecturas-entornos-pruebas.md) | Servicios, hexagonal/clean code, patrones, dev/qa/prod, Docker/k3s, pirámide de pruebas y GitFlow |
| 28 | [Promoción y registro de cambios](docs/28-promocion-entornos-y-registro.md) | PC → QA → PROD, manifiesto de release, migraciones, checklist y rollback |
| 29 | [Configuración, permisos y campañas](docs/29-configuracion-permisos-campanas.md) | Los 4 niveles de configuración, cómo se aplican los permisos y el modelo de campañas/paquetes de temporada |
| 30 | [Guía de la aplicación](docs/30-guia-de-la-aplicacion.md) | Qué hace, los 4 recorridos, cómo arranca en tu PC y cómo debe ser |
| 31 | [Manejo de errores](docs/31-manejo-de-errores.md) | Excepciones en Spring Boot: `ProblemDetail`, códigos, qué ve el usuario y qué se registra |
| 32 | [Plan de pruebas por funcionalidad](docs/32-plan-de-pruebas-por-funcionalidad.md) | Matriz C1–C9 aplicada a cada función: qué esperar, qué puede fallar, cómo validar |
| 33 | [Guía del usuario final](docs/33-guia-del-usuario-final.md) | Cómo se usa, en lenguaje simple: cliente, negocio y repartidor |
| 34 | [Venta y onboarding](docs/34-venta-y-onboarding-de-negocios.md) | Qué hace falta para vender la mensualidad: guion, objeciones y alta en 30 min |
| 35 | [Usar tu propia PC para DEV/QA/PROD](docs/35-infraestructura-casera.md) |
| 36 | [Planes por capacidad y varios servidores](docs/36-planes-por-capacidad-y-nodos.md) |
| 37 | [Cómo se conectan los nodos + métricas](docs/37-conectividad-entre-nodos.md) |
| 38 | [Nombres: dominio, apps, servicios y convenciones](docs/38-nombres-dominio-aplicaciones-servicios.md) |
| 39 | [Diseño de BD: identidad / usuario](docs/39-diseno-bd-identidad-usuario.md) |
| 40 | [Estructura del proyecto, cómo se anota y qué se valida (pruebas)](docs/40-estructura-del-proyecto-y-pruebas.md) |
| 41 | [Datos por tipo de usuario y pantallas](docs/41-datos-por-tipo-de-usuario-y-pantallas.md) |
| 42 | [Jerarquía de permisos y acceso a datos sensibles](docs/42-jerarquia-permisos-acceso-datos-sensibles.md) |
| 43 | [Especificación: usuarios, roles, acciones y pantallas](docs/43-especificacion-usuarios-roles-acciones.md) |
| 44 | [Perfiles configurables: plantillas y ajustes por persona](docs/44-perfiles-configurables-plantillas.md) |
| 45 | [Detalle por perfil (empezando por Dueño)](docs/45-perfiles-detalle-por-usuario.md) |
| 46 | [Diagramas por perfil (qué puede hacer y qué no ver)](docs/46-diagramas-por-perfil.md) |
| 47 | [Jerarquía, auditoría y acceso consentido](docs/47-jerarquia-auditoria-y-acceso.md) |
| 48 | [Pantalla de precios configurables](docs/48-pantalla-de-precios-configurables.md) |
| 49 | [Casos de prueba: índice por funcionalidad](docs/49-casos-de-prueba-indice.md) — primer archivo: [identidad/usuario](docs/casos/01-identidad-usuario.md) |
| 50 | [Modelo de dominio: Usuario](docs/50-modelo-de-dominio-usuario.md) |
| 51 | [Cómo se decide el rol: recorrido del usuario](docs/51-como-se-decide-el-rol-recorrido.md) |
| 52 | [Cómo entra el dueño de la plataforma (admin)](docs/52-como-entra-el-admin.md) |
| 53 | [Lista de verificación del agente revisor](docs/53-lista-de-verificacion-del-revisor.md) |
| 98 | [Control de cifras](docs/98-control-de-cifras.md) | Cada número con su estado: supuesto, calculado, verificado, medido o aprobado |
| 99 | [Registro de revisiones](docs/99-registro-de-revisiones.md) | Bitácora: qué se cambió, cuándo y por qué |

> **Tus notas:** escribe lo que se te ocurra en [NOTAS-DEL-DUENO.md](NOTAS-DEL-DUENO.md) y yo
> lo paso a los documentos.

## Reglas de trabajo

- Nada se implementa sin documento aprobado.
- Toda decisión técnica se registra con su motivo (no solo el "qué").
- Los costos y precios se calculan con **números reales medidos**, no con supuestos; los
  ejemplos de esta documentación van marcados como **[EJEMPLO]**.
- Nada legal se da por cierto sin fuente citada (ver `docs/11-legal-mexico.md`).

---

## 🗣️ Comentarios del dueño

> 1) «aquí debería ir todo esto o debe ir la explicación de la aplicación, cómo levanta y cómo debería de ser?»
> 2) «falta el manejo de excepciones en Spring Boot»
> 3) «cada prueba debe hacerse con todo lo esperado… necesito un documento con las pruebas por cada cosa»

## 🤖 Respuesta del agente (Hermes)

1. El **README es el índice**; la explicación funcional (recorridos, cómo arranca, cómo debe ser) quedó en el **doc 30**.
2. El manejo de excepciones quedó completo en el **doc 31** (`ProblemDetail`, catálogo de códigos y pruebas).
3. El plan de pruebas por funcionalidad quedó en el **doc 32** con la matriz C1–C9 (camino feliz, datos inválidos, extremos, duplicados, permisos, límites, red caída, concurrencia, volumen).

## 📌 Pendientes para cerrar este documento

- [ ] Leer el doc 30 antes de leer los técnicos (es el más corto y explica el conjunto).
- [ ] Revisar el catálogo de errores (doc 31) y decir si falta alguno.
- [ ] Validar la matriz de pruebas (doc 32) y agregar casos propios de Luvianos.

## 📚 Cómo revisar los documentos

Cada documento termina con este mismo bloque: **🗣️ tus comentarios** → **🤖 mi respuesta** → **📌 pendientes**. Si algo no está respondido ahí, es porque falta que me lo digas.

## Ramas de desarrollo
| Rama | Qué hace |
|---|---|
| main | Producción |
| dev | Desarrollo |

