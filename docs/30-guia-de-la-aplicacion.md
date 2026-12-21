# 30 — Guía de la aplicación: qué hace, cómo funciona y cómo arranca

Respuesta a tu comentario: *"¿aquí debería ir todo esto o debe ir la explicación de la aplicación,
cómo levanta y cómo debería de ser?"* → **El README es el índice. La explicación funcional va
aquí.**

## 1. Qué es, en un párrafo

Una plataforma donde **negocios de Luvianos** publican productos y **clientes** los piden a
domicilio. El reparto lo hace la plataforma (moto, hasta 10 kg) dentro de las colonias y
localidades habilitadas. El negocio paga un plan mensual (o comisión, según el plan); el cliente
paga producto + envío; el dinero del producto se le liquida al negocio después de la entrega
confirmada con código.

## 2. Los cuatro recorridos (lo que el usuario ve)

### 2.1 Cliente pide algo
```
1. Entra a rutaluvianos.com (sin cuenta puede ver catálogo)
2. Busca o escribe en el bot ("busca refrescos") → el bot llena los filtros
3. Ve productos con precio, fotos y calificación; agrega al carrito
4. Pone su dirección → el sistema detecta colonia y calcula el envío
5. Elige ventana de entrega (hoy o programada)
6. Paga por transferencia, o elige efectivo si se lo ganó (la tarjeta llega después del MVP, decisión 215)
7. Recibe folio y avisos: pagado → en ruta → código de entrega
8. Al recibir, da el código al repartidor y califica
```

### 2.2 Negocio publica y vende
```
1. Se registra (datos del negocio, ubicación con pin, horario)
2. Carga productos (10 en plan gratis) con fotos, peso y medidas
3. Recibe pedidos pagados en su panel
4. Acepta, prepara y marca "listo"
5. Ve su corte mensual: ventas, comisión, envíos, neto
```

### 2.3 Repartidor entrega
```
1. Entra con su usuario y ve solo sus entregas asignadas
2. Ve la hoja de ruta: origen, destino, pin, referencia y teléfono
3. Marca "en ruta" y "llegué"
4. Pide el código al cliente, lo valida, sube foto
5. Si es efectivo, registra el cobro
```

### 2.4 Administrador configura
```
1. Habilita municipios, colonias/localidades y zonas con tarifas
2. Crea planes y límites
3. Revisa negocios y los activa
4. Asigna pedidos a repartidores
5. Ve reportes: pedidos, ingresos, entregas fallidas, comisiones
6. Carga eventos del año y publica campañas
```

## 3. Cómo está construido (resumen técnico)

- **Microservicios** (doc 27): gateway, identidad, catalogo, pedidos, envios, pagos,
  notificaciones.
- **Java 21 + Spring Boot 3**, hexagonal por servicio; **PostgreSQL** con RLS; **Angular PWA**.
- **Docker + k3s** en el VPS; **GitHub Actions** para CI/CD (doc 28).
- Entornos: **dev en tu PC**, **qa** y **prod** en el VPS (doc 27 §6).

## 4. Cómo arranca en tu PC (dev)

### Requisitos previos
| Herramienta | Versión |
|---|---|
| Java (JDK) | 21 |
| Node.js | LTS |
| Docker Desktop | con Compose v2 |
| Git | cualquiera reciente |

### Pasos (una sola vez)
```bash
git clone <repo> rutaluvianos && cd rutaluvianos
cp deploy/env/dev.env.example .env        # ajusta valores locales
docker compose -f deploy/compose/dev.yml up -d postgres redis minio
./mvnw -q -pl servicios/identidad spring-boot:run
```

### Con k3s (qa/prod no se corren en la PC)
```bash
kubectl -n qa get pods
kubectl -n qa logs deploy/catalogo --tail=100
```

### Comprobar que está vivo
| Qué | Cómo |
|---|---|
| Backend | `curl localhost:8080/api/salud` → `{"status":"UP"}` |
| Base | `docker exec -it postgres psql -U envios -c "\dt"` |
| Frontend | `npm start` en `frontend/` → `http://localhost:4200` |
| Migraciones | Arrancan solas con Flyway al iniciar cada servicio |

### Datos de prueba
Cada servicio trae un `seed` de desarrollo: 1 admin, 2 negocios, 20 productos, 3 repartidores y 5
pedidos en distintos estados. **Nunca** se cargan en qa ni en prod.

## 5. Cómo debería ser (principios que no se negocian)

1. **Nada de precios, límites u horarios escritos en el código**: van en `configuracion` (doc 29).
2. **Ningún servicio lee datos de otro**: API o eventos.
3. **Ningún pedido se entrega sin código** (OTP) y sin evidencia.
4. **El dinero del producto no es de la plataforma**: se documenta y se liquida (doc 21).
5. **Todo despliegue por CI/CD**, nada a mano en el servidor (doc 28).
6. **Todo error se explica al usuario y se registra con un id** (doc 31).
7. **Cada funcionalidad tiene sus pruebas escritas antes de darse por terminada** (doc 32).

## 6. Qué NO es esta guía

- No es el manual de instalación de producción (eso es el runbook del doc 26/28).
- No es documentación de API (eso es OpenAPI del doc 15).
- No repite reglas de negocio: cada una vive en su documento.

---

## 🗣️ Comentarios del dueño

> «¿aquí debería ir todo esto o la explicación de la aplicación, cómo levanta y cómo debería ser?»

## 🤖 Respuesta del agente (Hermes)

Este documento responde: recorridos de cliente, negocio, repartidor y admin; arquitectura en resumen; y cómo arranca en tu PC paso a paso.

## 📌 Pendientes para cerrar este documento

- [ ] Nada: es el documento para leer primero junto con el README.
