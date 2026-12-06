# 22 — Fletes y transportistas (servicio aparte)

Idea del dueño: además del reparto normal (productos que caben en moto, hasta 10 kg), abrir un
apartado de **fletes** donde personas con **carro, camioneta o camión** puedan llevar cosas que
la moto no puede: un refrigerador, un mueble, materiales, una mudanza chica.

**No es lo mismo que el reparto normal**, y por eso se modela como un servicio distinto.

## 1. Diferencia entre reparto y flete

| | Reparto (productos) | **Flete** |
|---|---|---|
| Qué se lleva | Productos del catálogo | Carga descrita por el cliente |
| Límite | 10 kg / moto | Según el vehículo del transportista |
| Origen | Sucursal de un negocio | Dirección cualquiera |
| Destino | Domicilio o punto de recogida | Dirección cualquiera (dentro de cobertura) |
| Quién lo hace | Repartidor de la plataforma | **Transportista independiente** |
| Precio | Tarifa por banda (doc 17) | Cotización por distancia + vehículo + peso/volumen |
| Pago | Al pedir (o efectivo autorizado) | Al aceptar la cotización, antes del viaje |
| Responsabilidad | Del negocio por el producto | Del transportista por la carga (con seguro o acuerdo) |

## 2. Cómo funciona (flujo)

```
Cliente describe la carga
 ├─ Fotos, peso aproximado, medidas, si es frágil
 ├─ Origen y destino (mapa)
 └─ Fecha y ventana
Sistema cotiza (distancia + vehículo requerido + peso/volumen)
   └─ Muestra rango y tiempo estimado
Publica la solicitud (o el cliente elige transportista)
Transportistas disponibles ven la solicitud y aceptan (o cotizan)
   ├─ El cliente elige (si hay varias ofertas)
   └─ Paga (anticipado; el dinero queda retenido)
Viaje
   ├─ Código de entrega (OTP) igual que un pedido
   ├─ Foto de la carga al recoger y al entregar
   └─ Firma/OTP del cliente al recibir
Liberación
   ├─ Se paga al transportista menos la comisión
   └─ Si hay daño: disputa con evidencia
```

## 3. Requisitos del transportista

| Requisito | Por qué |
|---|---|
| Identificación (INE) y teléfono verificado | Confianza y trazabilidad |
| Vehículo declarado (tipo, capacidad, placas) | Que la cotización corresponda a lo que puede llevar |
| Licencia de conducir vigente | Legal y práctico |
| Aceptación de términos (responsabilidad por la carga) | Base para disputas |
| Calificación mínima sostenida | Se queda quien cumple |
| `[VERIFICAR]` seguro o carta responsiva | Definir con abogado qué se exige para daños |

## 4. Precio y comisión

```
precio_flete = base(vehículo) + (km × precio_km) + recargo_peso/volumen + recargo_horario
```

Ejemplo de tarifas [PROPUESTA]:

| Vehículo | Base | Por km | Capacidad |
|---|---|---|---|
| Moto (flete chico) | $40 | $7 | hasta 10 kg |
| Auto | $120 | $9 | hasta 100 kg / volumen de cajuela |
| Camioneta | $250 | $12 | hasta 500 kg |
| Camión 3.5 t | $600 | $16 | hasta 3.5 t |

Modelo de ingreso (elegir uno por transportista):
- **Comisión** del 12–15% del flete (recomendado: no pagas si no hay viaje).
- **Suscripción** mensual del transportista (si prefiere cuota fija).

## 5. Riesgos y cómo se manejan

| Riesgo | Mitigación |
|---|---|
| Daño a la carga | Fotos al recoger y entregar; acuerdo de responsabilidad; disputa con evidencia |
| Robo o pérdida | Verificación de identidad, historial, calificación; en fletes grandes, anticipo y comprobante |
| "Por fuera" (que se arreglen sin la plataforma) | Comisión baja y beneficios reales: clientes, cobro garantizado, evidencia, seguro |
| Vehículo no apto | Validación de capacidad vs. carga declarada; rechazo del sistema si no cuadra |
| Trabajo laboral encubierto | Transportistas **independientes** con contrato de prestación de servicios y sin exclusividad `[VERIFICAR con abogado]` |

## 6. Fases

| Fase | Qué se construye |
|---|---|
| **Ahora** | Solo se documenta y se deja el modelo de datos preparado (`servicio`, `solicitud_flete`, `transportista`). El MVP sigue siendo reparto en moto |
| **Fase 2** | Publicación de solicitudes y que un transportista conocido (tú mismo con camioneta prestada) las tome |
| **Fase 3** | Varios transportistas, ofertas, calificaciones, seguro |

**Por qué dejar fletes para después:** el reparto normal todavía no está probado. Abrir dos
servicios a la vez es la forma más rápida de no terminar ninguno. Pero el modelo de datos sí se
deja listo para no rehacerlo.

## 7. Requisitos (cuando se construya)

| ID | Requisito | Criterio |
|---|---|---|
| RF-S01 | Solicitud de flete | Carga, fotos, peso/medidas, origen, destino, ventana |
| RF-S02 | Cotización por vehículo | El sistema sugiere el vehículo mínimo necesario y el precio |
| RF-S03 | Publicación y aceptación | El transportista ve la solicitud y la acepta; el cliente confirma |
| RF-S04 | Pago anticipado y liberación | Igual que un pedido: retenido hasta entrega con OTP |
| RF-S05 | Evidencia doble | Foto al recoger y al entregar, con coordenadas |
| RF-S06 | Comisión del transportista | Se descuenta en la liquidación, visible |
| RF-S07 | Disputa por daño | Con fotos, descripción y resolución del admin |
| RF-S08 | Verificación | INE, licencia, vehículo y términos aceptados antes de tomar viajes |

---

## 🗣️ Comentarios del dueño

> «¿podemos hacer un apartado como fletes para otros clientes con carros o motos?»

## 🤖 Respuesta del agente (Hermes)

Aplicado: servicio aparte en fase 2, con transportistas independientes, tarifas por vehículo y comisión 12–15%. El modelo de datos ya queda preparado.

## 📌 Pendientes para cerrar este documento

- [x] **Seguro o carta responsiva** (04-12-2026): regla provisional → el transportista **declara
      responsabilidad** en los términos y su pago **se retiene hasta el OTP**; en daño se abre disputa
      con las fotos. **Sin seguro de plataforma en fase 2** (el dueño no puede absorber un siniestro).
      `[VERIFICAR con abogado]` el tope de responsabilidad y si se exige póliza en fletes grandes.

---

## 🗣️ Comentarios del dueño (ronda 2)

> «Parato tambien se tiene que calificar a los que presten su carro para fletes, porque puede pasar que queden el precio y al final por alguna razon se cancele pues esta bine pero si lo hacen varias veces puede ser que queden por fuera pero usando la aplicacion?»

## 🤖 Respuesta del agente

Sí: **el transportista se califica igual que un repartidor** (1–5 estrellas, doble ciego), y su
calificación afecta qué viajes ve. Pero tu preocupación es otra y es la correcta: **el que se
"queda por fuera"** (acuerda el viaje y luego se cancela, o cierra el trato fuera de la app).

### Reglas propuestas

| Conducta | Consecuencia |
|---|---|
| Cancela después de aceptar (1.ª vez) | Aviso + registro |
| Cancela 2 de cada 5 viajes | Se le bajan los viajes asignados |
| Cancela 3 de cada 5 o no se presenta | Suspensión temporal |
| Repite "quedamos por fuera" (acuerda y desaparece) | Suspensión y revisión manual |
| Calificación < 4.0 con ≥5 viajes | No recibe viajes nuevos |
| Viaje sin OTP ni evidencia | No se le libera el pago |

### Cómo se detecta el "por fuera"
- **Mensajes con teléfonos** en el chat de la app → se bloquean y se avisa.
- **Patrón**: acepta → cancela → el cliente vuelve a publicar con otro transportista.
- **Viajes sin evidencia**: no se libera el pago (no cobra sin prueba de entrega).
- Encuesta al cliente después del viaje: "¿el transportista te pidió cerrar por fuera?"

La regla de oro: **el que cumple cobra rápido; el que cancela deja de ver viajes**. No hace falta
perseguirlo.

## 📌 Pendientes para cerrar

- [x] **Cancelaciones**: se suspende al llegar a **3 cancelaciones de cada 5 viajes aceptados** o al
      no presentarse; la 1.ª solo avisa. Queda registrado por transportista.
- [x] **Anticipo del flete**: **100% antes del viaje**, retenido hasta que el código de entrega se
      valide. Igual que un pedido: no se paga al transportista sin prueba de entrega.

---

## 8. Cierre y reglas definitivas (04-12-2026)

### 8.1 Lo que queda fijo para cuando se construya (fase 2)

| Tema | Regla |
|---|---|
| Cancelaciones | 1.ª: aviso · **3 de cada 5**: suspensión temporal · no presentarse: suspensión y revisión |
| Calificación | El transportista se califica como un repartidor, **anónimo** y **solo lo ve el admin** (doc 09 §13) |
| Anticipo | **100% antes del viaje**, retenido hasta el OTP |
| Pago al transportista | Se libera **solo** con OTP + foto al recoger + foto al entregar |
| Comisión | **12–15%** del flete, visible en la liquidación |
| Pasarela | La comisión de la pasarela sigue la **decisión 44** (pendiente) |
| Responsabilidad por daño | Del transportista; **sin seguro de plataforma** en fase 2; disputa con evidencia |
| "Por fuera" | Bloqueo de teléfonos en el chat, patrón aceptar→cancelar, viaje sin evidencia no se paga, y encuesta al cliente |

### 8.2 Lo que el sistema debe tener listo desde el día 1 (aunque no se use)

Aunque los fletes sean fase 2, el modelo de datos se crea desde el inicio para no rehacerlo:

```
servicio          (id, tipo: REPARTO|FLETE, activo)
transportista     (id, usuario_id, ine_verificada, licencia, estado, calificacion_interna)
vehiculo          (id, transportista_id, tipo, capacidad_kg, placas, activo)
solicitud_flete   (id, cliente_id, origen, destino, descripcion, peso_kg, medidas,
                   fragilidad, fotos[], ventana, estado, precio_cotizado, vehiculo_id)
oferta_flete      (id, solicitud_id, transportista_id, precio, estado, creada_en)
viaje             (id, solicitud_id, transportista_id, otp, recogido_en, entregado_en,
                   evidencia[], incidencias)
```

Con esto, activar fletes después es **encender un módulo**, no rehacer la base.

### 8.3 Tarifas: coherencia con el reparto normal

| Servicio | Base | Por km | Nota |
|---|---|---|---|
| **Reparto moto (bandas A–D)** | $35–$80 | $4–$6 extra | Doc 17 §5 |
| **Flete moto** | $40 | $7 | Solo cuando el cliente contrata el servicio de flete, no el reparto normal |
| Flete auto | $120 | $9 | Hasta 100 kg |
| Flete camioneta | $250 | $12 | Hasta 500 kg |
| Flete camión 3.5 t | $600 | $16 | Hasta 3.5 t |

`[PROPUESTA]`: estas tarifas se aprueban junto con la **decisión 43** (cifras finales).

## ✅ Cierre del documento

- Se eliminó una sección de "dudas" vacía que quedó a medias.
- Los **3 pendientes quedaron cerrados** con regla escrita (seguro provisional, cancelaciones 3 de 5,
  anticipo 100%).
- Se agregó el **modelo de datos de fletes** para que se cree desde el inicio.
- Tarifas de flete separadas de las bandas de reparto, para que no se mezclen.

**Estado: ✅ CERRADO** (visto bueno final pendiente) — el tope de responsabilidad por daño queda para
el abogado.
