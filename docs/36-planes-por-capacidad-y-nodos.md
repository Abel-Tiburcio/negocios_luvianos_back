# 36 — Planes por capacidad y arquitectura de varios servidores (PC + VPS)

> Documento pedido por el dueño (04-12-2026): *"al inicio no voy a tener negocios activos, ¿cómo me
> voy a mantener cobrando 200 al mes y dando todos los beneficios? Mi idea era usar mi PC, con planes
> más pequeños; entre más crezca, si alguien quiere un plan que mi PC no aguante, compro una VPS
> especial para ese negocio, y la PC y la VPS tienen que mandar los datos al mismo servidor para que
> todo esté en el mismo sitio."*

## 0. Veredicto en una línea

**La idea es correcta y es la que más te conviene al inicio** (el costo crece con el ingreso, no
antes). Pero hay **3 cosas que hay que corregir** para que no te salga caro ni te deje sin clientes.

## 1. Corrección 1: un negocio **no** consume RAM (tu PC aguanta más de lo que crees)

Dijiste "que mi PC aguante 3 o 5 negocios". La cuenta real:

| Qué consume un negocio | Cuánto | Comentario |
|---|---|---|
| **RAM** | **Casi nada** | El negocio son filas en la base; el peso lo lleva la plataforma, no cada tienda |
| **Disco (imágenes)** | 10 productos ≈ **3.5 MB** · 100 ≈ **35 MB** · 300 ≈ **105 MB** | Con imágenes ya reducidas a WebP |
| **CPU** | Solo mientras alguien navega | Un negocio chico casi no se nota |
| **Internet de tu casa** | Aquí sí hay límite | La subida de tu conexión es lo primero que se satura |

**Traducción:** con 16 GB, la plataforma usa ~4.9 GB y te quedan ~9.6 GB. En RAM caben **decenas** de
negocios pequeños (no 3 ni 5). Los límites reales son **el internet de tu casa, el disco de imágenes y
la luz** — no la memoria.

⚠️ Pero ojo con lo otro: **la PC se cae cuando se va la luz**. Un negocio que paga y pierde ventas por
un apagón no vuelve. Por eso el primer requisito antes de cobrarle a alguien es un **no-break**
($1,200–$2,500 una vez).

## 2. Corrección 2: "todo en el mismo sitio" no puede ser una sola base en dos máquinas

Esto es lo técnico más importante de todo el documento. **No se puede** tener la misma base de datos
en tu PC y en una VPS: si se corta el internet de tu casa, se cae la mitad; y sincronizar dos bases
escribiendo al mismo tiempo termina en datos incongruentes (doble venta, stock fantasma).

**Cómo SÍ se logra "todo en el mismo sitio" para el usuario, con servidores distintos:**

```
                ┌──────────────────────────────────────────────┐
   Cliente ───► │  PLANO DE CONTROL (nube, pequeño y siempre arriba) │
   Negocio ───► │  · login único   · catálogo agregado (índice)     │
                │  · buscador      · panel del admin                │
                └───────┬───────────────────────┬──────────────────┘
                        │                       │
              ┌─────────▼────────┐    ┌─────────▼──────────┐
              │  NODO CASA (PC)  │    │  NODO VPS (nube)   │
              │  base propia     │    │  base propia       │
              │  negocios 1..N   │    │  negocios Pro/Ultra│
              └──────────────────┘    └────────────────────┘
```

Reglas que hacen que funcione:

| # | Regla |
|---|---|
| 1 | **Cada negocio vive completo en UN solo nodo**: su catálogo, sus pedidos y su stock. Nunca repartido |
| 2 | El **plano de control** guarda solo un **índice del catálogo** (nombre, precio, foto, categoría, a qué nodo pertenece) para que el cliente vea **una sola tienda** |
| 3 | Cuando el cliente compra, el pedido se crea **en el nodo de ese negocio** (el índice solo sirve para buscar) |
| 4 | Los cambios de catálogo viajan por **eventos** (outbox + webhooks) al índice central: es lo que ya está diseñado en el doc 16 |
| 5 | **Mudar un negocio de un nodo a otro** es exportar su base + sus imágenes e importarlas: se hace de noche, con ~5 minutos de corte, y queda registrado |
| 6 | El admin ve **todo** desde un panel: qué negocios están en qué nodo, cuánto disco usan y cuánta carga llevan |
| 7 | Si un nodo se cae, los negocios de **ese** nodo se caen; los demás siguen. Por eso los que pagan más van a un nodo con UPS |

**Por qué así y no una base central:** una base central obligaría a que el internet de tu casa esté
perfecto 24/7 para todo el mundo, y no lo está.

## 3. Corrección 3: el precio debe pagar el nodo **antes** de comprarlo

Una VPS-2 cuesta **~$183/mes**. Si vendes un plan de **$170** y le compras VPS propia, **pierdes
$13 antes de empezar**. Por eso el nodo dedicado **no arranca** hasta el plan Pro.

| Plan | Dónde corre | Infraestructura necesaria |
|---|---|---|
| Gratis | Nodo casa | $0 (ya está) |
| Básico $170 | Nodo casa | $0 (ya está) |
| Intermedio $320 | Nodo casa | $0 (ya está) |
| **Pro $520** | **Nodo VPS compartido** (hasta 3 negocios Pro por VPS-2) | $183 ÷ 3 = **$61 por negocio** |
| **Ultra $900** | **VPS propia** | **$183** (y aun así deja margen) |

Así el nodo **nunca** se compra antes de que el cliente lo pague: se compra cuando el negocio ya está
pagando y su plan cubre el costo.

## 4. Límites reales por plan (porque 10 y 15 de stock es muy poco)

Tienes razón: una tienda real maneja más de 10 unidades. Además, "una imagen por stock" no aplica: las
imágenes son **por producto** (1 a 5), y el stock es **unidades**.

✅ **Aprobado el 04-12-2026 (opción A)** — estos son los límites vigentes:

| | Gratis | Básico | Intermedio | Pro | Ultra |
|---|---|---|---|---|---|
| **Precio (lista 1 mes)** | $0 | **$170** | **$320** | **$520** | **$900** |
| Comisión sobre venta | 8% | 5% | 4% | 2% | 0% |
| **Productos** | 10 | **40** | **100** | **300** | Sin límite |
| **Unidades en stock (total)** | **50** | **500** | **1,500** | **5,000** | Sin límite |
| **Imágenes por producto** | 1 | 3 | 5 | 5 | 5 |
| Envíos incluidos/mes | 1 (primer mes) | 2 | 6 | 12 | 25 |
| **Bot** | 10 msgs | ❌ | ✅ 200 msgs | ✅ 500 msgs | ✅ 2,000 msgs |
| Zonas | 1 | 2 | 3 | Todas | Todas |
| API | ❌ | ❌ | ❌ | ✅ | ✅ |
| Nodo | casa | casa | casa | **VPS compartida** | **VPS propia** |
| Prepago 12 meses (−20%) | — | $136/mes | $256/mes | $416/mes | $720/mes |

> **Nota (decisión 236):** estos valores son los **iniciales y se pueden cambiar** desde el panel del admin, sin tocar el código.
>
> **Nota (decisión 239):** las columnas «Nodo» (casa, VPS compartida, VPS propia) son para **después del MVP**: hoy hay un solo servidor (tu PC) y no se ofrece VPS.

> El "Gratis con 50 unidades" es para que se vea que sí funciona: con 10 unidades nadie puede probar
> una tienda de verdad. Y el Básico con 500 unidades (no 15) porque si no, no vende.

## 5. Márgenes con esta estructura

| Plan | Precio | Infra | Bot | Envíos (gasolina) | Pasarela | **Margen** | Negocios para cubrir los fijos de la PC |
|---|---|---|---|---|---|---|---|
| Básico | $170 | $0 | — | $40 | $10 | **$120** | — |
| Intermedio | $320 | $0 | $3.35 | $120 | $16 | **$181** | — |
| Pro | $520 | $61 | $3.35 | $240 | $23 | **$193** | — |
| Ultra | $900 | $183 | $3.35 | — | $36 | **$678** | — |

**Fijos con la PC en casa:** luz $180 + dominio $21 + correo $100 = **$301/mes**.
Con **2 negocios Básico** ($240) casi los cubres; con **2 Intermedio** ($362) los pasas.

Comparado con arrancar en VPS ($433/mes de fijos): **arrancar en la PC baja el punto de equilibrio de
4 negocios a 2**. Esa es la ventaja real de tu idea.

## 6. Cómo crece sin romperse

| Cuándo | Qué se hace |
|---|---|
| 1–10 negocios chicos | Todo en la PC. Sin VPS |
| Primer negocio **Pro** | Se contrata **una VPS-2** para Pro/Ultra; ese negocio paga $520 y el nodo cuesta $183 → **la VPS sale de su plan** |
| 4.º negocio Pro | La VPS-2 ya no aguanta uno más → se abre la **segunda VPS** o se sube a una más grande (`b3-16`) `[VERIFICAR precio]` |
| Un nodo pasa de 70% de disco o CPU | Se abre nodo nuevo **antes** de que se sienta |
| Un negocio crece de Básico a Pro | Se **muda de nodo** (exportar/importar, de noche) y se avisa con 48 h |
| La PC se queda sin internet | Los negocios de la PC ven el aviso "sin conexión"; los de VPS siguen. El plano de control lo muestra en el panel |

## 7. Riesgos que asumo al arrancar en la PC (y cómo los bajo)

| Riesgo | Mitigación |
|---|---|
| Corte de luz | **No-break** antes del primer cliente que paga + reinicio automático |
| Internet de casa cae | Túnel con reconexión automática; respaldo con datos móviles del celular; aviso al admin |
| Robo o falla del disco | Respaldo **diario fuera de casa** (B2/S3) y prueba de restauración mensual |
| Un negocio Pro comparte VPS y otro consumir mucho | Límites de CPU/RAM/disco **por negocio** (cuotas) |
| Que se te olvide que es producción | El panel marca "NODO CASA — sin UPS" en rojo hasta que haya no-break |

## 9. ¿El cliente ve todos los negocios juntos? **Sí** (así funciona el buscador)

Pregunta del dueño: *"si tengo 4 negocios en mi PC, 2 en una VPS y 2 más cada uno en su VPS, cuando un
cliente entre a buscar algo, ¿va a salir todo lo de todos los negocios?"* → **Sí.** El cliente **nunca**
sabe en qué servidor está cada negocio: ve **una sola tienda** con todos los productos.

### 9.1 Qué guarda el índice central

Tabla en el plano de control (nube, pequeña y rápida):

```
indice_producto (
  id, negocio_id, nodo_id, producto_id, articulo_id,
  nombre, categoria, atributos_busqueda, precio, moneda,
  imagen_miniatura_url, stock_aproximado, zona_ids[],
  estado (ACTIVO|PAUSADO|SIN_CONEXION), actualizado_en
)
```

Reglas:

| # | Regla |
|---|---|
| 1 | El índice **no** es la verdad: es la **copia para buscar**. La verdad está en el nodo del negocio |
| 2 | Se actualiza por **eventos** (`producto.creado/actualizado`, `precio.cambiado`, `stock.cambiado`) que el nodo empuja (outbox, doc 16) |
| 3 | **Al buscar, el cliente pega en el índice**: una sola consulta, responde en milisegundos, aunque haya 8 nodos |
| 4 | **Al confirmar el pedido se revalida** contra el nodo dueño: precio y stock reales. Si cambiaron, se avisa antes de cobrar (nunca se cobra con dato viejo) |
| 5 | El índice se filtra por **zona de cobertura**: si el negocio no entrega en la zona del cliente, no aparece |
| 6 | Cada nodo manda un **latido** (heartbeat) cada 30 s. Si no llega en 2 minutos, el nodo se marca caído |

### 9.2 Ejemplo con tu caso (4 + 2 + 1 + 1)

```
Cliente busca "refresco" en la app
        │
        ▼
ÍNDICE CENTRAL  ──► 37 resultados de 8 negocios, con precio, foto y "llega a tu zona"
        │
        ├── 22 productos vienen de los 4 negocios del NODO CASA
        ├── 9 productos de los 2 negocios del NODO VPS-1
        ├── 3 del NODO VPS-2
        └── 3 del NODO VPS-3
        │
Cliente elige uno de un negocio que vive en VPS-2
        │
        ▼
Gateway pide al NODO VPS-2: "¿sigue en $32 y hay stock?"
        ├── Sí  → se crea el pedido EN ESE NODO y se cobra
        └── No  → se avisa: "el precio cambió / ya no hay" antes de pagar
```

**El cliente no nota nada:** para él es una tienda con 8 negocios.

### 9.3 Qué pasa si un nodo se cae

| Situación | Qué ve el cliente | Por qué |
|---|---|---|
| **Nodo casa sin luz/internet** | Sus productos **se ocultan** del buscador a los 2 min sin latido | Mostrar algo que no se puede comprar genera pedidos que fallan |
| Nodo VPS caído | Igual: se ocultan sus productos | Los demás nodos siguen funcionando |
| Vuelve el nodo | El índice se resincroniza y los productos reaparecen solos | El heartbeat y los eventos se reenvían |
| Negocio con plan Gratis/Básico (nodo casa) | Acepta que un apagón deja su tienda fuera | Está escrito en sus términos: los planes Pro/Ultra tienen nodo con UPS |

**Alternativa** `[POR DECIDIR]`: en vez de ocultarlos, mostrarlos con la etiqueta *"tienda sin conexión
por ahora"*. Es más honesto con el negocio, pero puede frustrar al cliente. Mi recomendación: **ocultar
en la búsqueda y mostrar "sin conexión" solo en la ficha**, si el cliente ya la tenía abierta.

### 9.4 Las fotos: hay que replicarlas al centro (si no, se ve roto)

Si la imagen se sirve **desde el nodo**, cuando ese nodo se cae el catálogo queda con huecos. Por eso:

| Qué | Dónde vive | Cómo se sirve |
|---|---|---|
| Original y 3 tamaños | Nodo del negocio (MinIO) | — |
| **Miniatura (200 px) y tarjeta (600 px)** | **Replicadas al almacenamiento central** | Desde el plano de control (rápido y siempre disponible) |
| Detalle (1,200 px) | Nodo | Se pide al abrir la ficha; si el nodo está caído, se usa la de 600 px |

Costo: la miniatura pesa ~20 KB y la tarjeta ~60 KB. **1,000 productos ≈ 80 MB** en el almacenamiento
central. Es nada.

### 9.5 Lo que hay que construir para que esto funcione

| Pieza | Para qué |
|---|---|
| `indice_producto` + buscador | Que el cliente vea todo en un solo lugar |
| Emisor de eventos en cada nodo | Mantener el índice al día sin consultar nodo por nodo |
| **Latido (heartbeat)** por nodo | Detectar caídas en 2 minutos |
| Endpoint de **revalidación** en cada nodo | Confirmar precio y stock antes de cobrar |
| Replicación de miniaturas | Que el catálogo no se vea roto |
| Panel de nodos | Ver negocios por nodo, disco, carga y estado |

## 8. Lo que necesito que decidas

1. **Límites por plan** de la §4 (sobre todo las unidades de stock: 50 / 500 / 1,500 / 5,000).
2. Si el **bot** arranca en el plan Intermedio ($320) o antes.
3. Si aceptas el modelo de **"un negocio = un nodo"** con plano de control (es lo que permite mezclar
   PC y VPS sin perder "todo en el mismo sitio").
4. Comprar el **no-break** antes del primer cliente de pago (no antes).

## 🗣️ Comentario del dueño

> «Al inicio no voy a tener negocios activos, entonces ¿cómo me voy a mantener cobrando 200 al mes y
> dándole todos los beneficios? Lo que tenía pensado era usar mi PC… y hacer planes diferentes: ir
> dando los planes más pequeños, y entre más crezca, si alguien quiere un plan más grande que mi PC no
> aguante, comprar una VPS especial para ese negocio o 2, pero que ya cubra la VPS para que salga, y
> que la PC y la VPS manden los datos al mismo servidor para que todo esté en el mismo lugar… el gratis
> con 10 stock y 10 imágenes es para que el cliente vea cómo funciona; el básico 15 stock y 15 imágenes
> a $170 sigue en mi PC; el siguiente agrega bot y envíos a $320; y el Pro a $520 ya puede tener una
> VPS para ese negocio… El plan ultra sería una VPS específica con más cosas. ¿Cómo ves la idea?»

## 🤖 Respuesta

- **La idea es buena**: el costo crece con el ingreso y arrancas sin fijos altos. Bajas el punto de
  equilibrio de **4 a 2 negocios**.
- **Corrección 1:** la PC aguanta **muchos** negocios chicos; el límite es el internet y el disco, no
  la RAM. El número "3 o 5 negocios" era pesimista.
- **Corrección 2:** "todo en el mismo sitio" se logra con **plano de control + un nodo por negocio**,
  no con una sola base en dos máquinas (eso no funciona).
- **Corrección 3:** un plan de $170 **no** puede pagar una VPS de $183. El nodo dedicado arranca en
  **Pro $520**, donde la VPS se reparte entre 3 negocios ($61 cada uno).
- **Límites:** 10 y 15 de stock son muy poco; propuesta en la §4 (50 / 500 / 1,500 / 5,000 unidades).

**Estado: 🟡 ABIERTO** — espera tu aprobación de límites y del modelo de nodos.
