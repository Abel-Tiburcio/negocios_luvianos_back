# 35 — Usar tu propia PC para DEV / QA / PROD (infraestructura casera)

> Documento pedido por el dueño (04-12-2026): *"tengo una PC con buen CPU, ¿por qué no montamos ahí las
> pruebas? solo que cuando se va la luz se cae, pero para ir iniciando sería bien; ahí sí podemos
> meter QA y PROD, ¿cómo ves? … y buscar cómo lo podemos hacer de manera segura"*.
>
> **No sustituye al VPS**: lo complementa. Aquí está qué se puede montar en casa, qué no, y qué hace
> falta para que no se convierta en un problema.

## 0. Resumen en una línea

**Sí a DEV y QA en tu PC (gratis y rápido). PROD en casa es posible pero caro y frágil:** la luz, el
internet y la falta de respaldo no se arreglan con software. Para arrancar, PROD en el VPS de ~$236.

## 1. Qué se monta en cada lugar

| Entorno | Dónde | Por qué |
|---|---|---|
| **DEV** (desarrollo) | **Tu PC** ✅ | Compilas, rompes y pruebas sin miedo. Si se cae, no afecta a nadie |
| **QA** (pruebas) | **Tu PC** ✅ (o el VPS, encendido solo al probar) | Es donde se valida antes de publicar. No atiende clientes reales |
| **PROD** (clientes reales) | **VPS en la nube** (recomendado) o tu PC *(con los requisitos del §4)* | Un cliente que no puede pedir a las 8 pm porque se fue la luz, no vuelve |

## 2. ¿La PC tiene Linux? (cómo lo comprobamos)

No puedo saberlo desde aquí: necesito que me digas qué máquina es o correr un comando en ella.

| Sistema que tenga | Sirve para… | Nota |
|---|---|---|
| **Linux nativo** (Ubuntu/Debian/Fedora) | **Todo**: DEV, QA y PROD | Es el caso ideal: Docker corre nativo |
| **Windows 10/11** | DEV y QA con **WSL2 + Ubuntu** | Bien para desarrollar; **no** recomendable para PROD (Docker Desktop, licencia, reinicios) |
| **macOS** | DEV y QA | Excelente para desarrollo, no para servir 24/7 |
| **Windows + Hyper-V / Proxmox** | Máquina virtual con Linux encima | Buena opción: la PC queda como "servidor casero" con Linux dentro |

**Comandos para saber qué tiene** (según lo que veas):

- Linux: `cat /etc/os-release` y `nproc` (núcleos) y `free -h` (RAM)
- Windows: `winver` (versión) y `systeminfo | findstr /C:"Total Physical Memory"`; y para ver si tiene
  WSL: `wsl --status`
- macOS: `sw_vers` y `sysctl -n hw.ncpu`

Mi recomendación si la PC es solo para este proyecto: **instalar Ubuntu Server 24.04 LTS** (sin
escritorio) o **Proxmox** si quieres además usarla como PC normal en una máquina virtual. Ojo: esto es
una decisión tuya y hay que respaldar lo que ya tengas en ella antes de instalar nada.

## 3. Cuánto cuesta de verdad tenerla prendida 24/7

| Consumo de la PC | kWh al mes | Costo eléctrico estimado |
|---|---|---|
| 60 W (equipo eficiente, sin pantalla) | 43 kWh | $65 a $173 |
| 100 W (equipo normal) | 72 kWh | $108 a **$288** |
| 150 W (equipo potente / con discos) | 108 kWh | $162 a $432 |

`[SUPUESTO]`: tarifa entre $1.5 y $4.0 por kWh según tarifa doméstica o DAC. **Compáralo con el
VPS: $236 al mes.** Con una PC de escritorio normal, la luz puede costar **lo mismo o más** que el
VPS, y aún así te falta la parte importante: respaldo eléctrico y de internet.

## 4. Si decides poner PROD en casa: requisitos **obligatorios**

Sin esto, no se pone. No es capricho: es lo que separa "servidor" de "computadora prendida".

| # | Requisito | Por qué | Costo aproximado |
|---|---|---|---|
| 1 | **UPS / no-break** para PC y módem | Que no se caiga con cada bajón de luz | $1,200–$2,500 una vez |
| 2 | **Internet con IP dinámica + túnel** (Cloudflare Tunnel o Tailscale Funnel) | No abrir puertos del módem ni exponer la casa | Gratis |
| 3 | **Nada de abrir puertos** en el módem | Evita que te escaneen y te tumben la red de casa | — |
| 4 | **Respaldo diario fuera de casa** (Backblaze B2 / S3, cifrado) | Si se quema el disco, no pierdes pedidos | $50–$100/mes |
| 5 | **Monitoreo con aviso** (UptimeRobot + aviso a tu correo/Telegram) | Enterarte a la primera, no porque un cliente se queja | Gratis |
| 6 | **Reinicio automático** (`restart: always` en Docker, autoarranque del sistema) | Que vuelva sola después de un corte | — |
| 7 | **Disco SSD + respaldo de la base** (`pg_dump` diario) | Corrupción por corte de luz | — |
| 8 | **Antivirus/parcheo y usuario sin privilegios** | Si entra alguien, no entra como admin | — |
| 9 | **Bitácora de caídas** (cuándo y por qué) | Para decidir con datos si aguanta | — |

### Lo que sigue siendo cierto aunque cumplas todo

| Riesgo | VPS en la nube | PC en casa |
|---|---|---|
| Corte de luz en tu colonia | ❌ no afecta | ⚠️ con UPS aguantas ~30–60 min |
| Corte de internet | ❌ no afecta | ⚠️ te caes (puedes usar datos móviles de respaldo) |
| Robo / inundación / calor | ❌ no aplica | ⚠️ real |
| Mantenimiento del sistema operativo | lo haces tú | también tú |
| Costo mensual | $236 | luz ($108–$288) + respaldos ($50–$100) |

**Cuenta honesta:** en casa **no ahorras**, y asumes más riesgo. La ventaja real es que **ya la tienes**
y te sirve para aprender sin gastar.

## 5. Cómo lo hacemos seguro (si algún día PROD en casa)

```
Cliente  ──HTTPS──►  Cloudflare (túnel, WAF, TLS)  ──►  PC en casa (solo salida, sin puertos abiertos)
                                                        ├─ Nginx / Traefik
                                                        ├─ Docker: servicios
                                                        └─ PostgreSQL (solo red interna)
```

Reglas duras:

1. **Ningún puerto abierto** en el módem; todo por túnel de salida.
2. **Base de datos nunca expuesta**: solo escucha en la red interna de Docker.
3. **Backups cifrados** y **probados** (restaurar una vez al mes, no solo generarlos).
4. **Secretos fuera del repositorio** (variables de entorno o gestor de secretos).
5. **Acceso administrativo solo por túnel** con 2 pasos.
6. **Un solo servicio público** (el gateway); lo demás por dentro.
7. **Actualizaciones automáticas** de seguridad del sistema operativo.
8. **Plan de mudanza**: si esto crece, mover a VPS debe ser copiar volúmenes + restaurar respaldo
   (por eso todo va en Docker desde el día 1).

## 6. Recomendación final

| Etapa | Montaje |
|---|---|
| **Ahora (documentación)** | Nada encendido |
| **Al empezar a programar** | DEV + QA en tu PC (Linux nativo o WSL2), datos de prueba |
| **Antes de abrir al público** | PROD en **VPS-2 de 8 GB (~$236)**; QA se enciende solo al probar |
| **Si más adelante quieres experimentar** | Un segundo entorno de pruebas en tu PC, nunca PROD |

## 7. Ficha del equipo (datos del dueño, 04-12-2026)

| Componente | Dato | Comentario |
|---|---|---|
| **CPU** | Intel **Core i5-10400F** | 6 núcleos / **12 hilos**, 2.9 GHz (4.3 turbo). Sin gráficos integrados (la "F") |
| **RAM** | **16 GB** | Da para **2 proyectos** con QA; para un tercero hay que ampliar |
| **Disco 1** (Linux) | **SSD** (confirmado 21-12-2026) · tamaño `[FALTA]` | Aquí va lo de los proyectos. Bueno para las bases de datos |
| **Disco 2** | **2 TB con Windows** | Se deja intacto; no se toca |
| **Gráfica** | 4 GB dedicada | No se usa para servir; solo video |
| **Linux** | Instalado y **vacío** | Punto de partida limpio, ideal |
| **No-break** | ❌ No tiene (confirmado 21-12-2026) | Necesario para PROD aquí: **hasta tenerlo, solo DEV y QA** (decisión 213) |
| **Uso** | Solo servidor; nadie más la usa (21-12-2026) | Se puede dejar prendida 24/7 y sin sesión de escritorio |

**Consumo estimado del i5-10400F:** 45–60 W en reposo, 100–125 W con carga. Traducido: **~$108 a
$288 al mes** de luz si se queda prendida 24/7 (§3).

**Capacidad real con 16 GB:** el proyecto de envíos necesita **~4.9 GB** para PROD completo y
**~2.9 GB** para QA. Con el sistema operativo (~1.5 GB) quedan libres unos 11 GB útiles → **2
proyectos con margen justo**, o 3 si QA se enciende solo al probar. Para crecer: **32 GB (2×16)
~$1,200–$1,800** y listo.

## 8. Varios proyectos en la misma máquina, cada uno aislado

Petición del dueño: *"ahí podemos poner varios proyectos que tengo, separados cada uno en su propio
entorno, que no estén en el mismo lugar"*. Sí se puede. Dos formas:

### Opción 1 — Docker por proyecto (recomendada para empezar)

```
PC Linux
├─ Traefik (solo él abre 80/443)  ──►  proyectoA.tudominio.com
│                                  ──►  proyectoB.tudominio.com
├─ /srv/proyecto-a/  → docker-compose propio + red propia + base propia + usuario Linux propio
└─ /srv/proyecto-b/  → docker-compose propio + red propia + base propia + usuario Linux propio
```

| Ventaja | Desventaja |
|---|---|
| Ligero: no reserva RAM que no se usa | Comparten el mismo kernel (el aislamiento es "fuerte pero no total") |
| Fácil de respaldar y mover | Un proyecto ruidoso puede comer CPU si no se ponen límites |

Reglas: **un usuario de Linux por proyecto**, red de Docker propia, **límites de CPU y memoria**
por servicio, **volumen de disco separado** con cuota, y **solo 80/443** expuestos por Traefik.

### Opción 2 — Proxmox VE con un contenedor (LXC) por proyecto

| Ventaja | Desventaja |
|---|---|
| Aislamiento casi total: cada proyecto con su sistema | Más pesado en RAM (300–500 MB por contenedor) |
| Respaldos y copias instantáneas por proyecto | Más administración para ti |

**Mi recomendación:** empezar con **Opción 1** y mudar a Proxmox solo si algún proyecto lo necesita
(por ejemplo, si uno requiere otra versión de sistema operativo).

### Lo que hace falta para varios proyectos

| # | Necesidad | Nota |
|---|---|---|
| 1 | **Dominio con subdominios** por proyecto | `rutaluvianos.com` y `proyectob.rutaluvianos.com` o dominios aparte |
| 2 | **Cloudflare Tunnel** (uno por proyecto o uno con varios hostnames) | Sin abrir puertos del módem |
| 3 | **IP fija en la red local** (reserva DHCP) | Para que el túnel siempre encuentre la máquina |
| 4 | **Usuario y carpeta por proyecto** (`/srv/<proyecto>`) con permisos 750 | Que un proyecto no lea los datos de otro |
| 5 | **Límites de CPU/RAM por contenedor** | Evita que uno tumbe a los demás |
| 6 | **Base de datos por proyecto** (instancia o esquema separado, con su contraseña) | Nada compartido |
| 7 | **Respaldo por proyecto** (`restic`/`rclone` a Backblaze B2, cifrado) + **prueba de restauración mensual** | Lo único que no se puede improvisar |
| 8 | **Monitoreo** (Uptime Kuma) con aviso por correo/Telegram por proyecto | Enterarte antes que el cliente |
| 9 | **UPS / no-break** si alguno atiende clientes reales | Sin esto, un corte apaga todo |
| 10 | **Disco SSD para las bases de datos** | `[FALTA]` saber si el disco de Linux es SSD |
| 11 | **Runbook por proyecto**: arrancar, parar, respaldar, restaurar | Una hoja por proyecto |

### Lo que todavía hay que averiguar (queda pendiente para el final)

1. **Tamaño y tipo del disco de Linux** (SSD o HDD) y cuánto está libre.
2. Si el arranque es **UEFI** y cuánto espacio tiene la partición raíz.
3. Si se instalará **Ubuntu Server** o **Proxmox** encima (hay que decidirlo antes de configurar).
4. **Consumo real** con un medidor de enchufe (para saber cuánto suma a la luz).
5. Confirmar con el contador si el gasto de luz y del no-break se puede deducir `[VERIFICAR]`.

Costo aproximado de arranque: **$0** (ya tienes el equipo) + **$1,200–$2,500** de no-break si se
quiere PROD + **$50–$100/mes** de respaldo en la nube.

## 🗣️ Comentario del dueño

> «Tengo una PC con buen CPU, ¿por qué no montamos ahí las pruebas? Solo que cuando se va la luz se
> cae, pero para ir iniciando sería bien. Ahí sí podemos meter QA y PROD, ¿cómo ves? Y buscar cómo lo
> podemos hacer de manera segura, y ¿tiene Linux?»

## 🤖 Respuesta

- **DEV y QA en tu PC: sí, de acuerdo**, es lo más práctico y no cuesta nada.
- **PROD en tu PC: se puede, pero no lo recomiendo** en esta etapa: la luz y el internet no se
  arreglan con software, y la luz de tenerla prendida puede costar **lo mismo que el VPS** (§3).
- Si decides hacerlo, quedan los **9 requisitos del §4** y el esquema del §5.
- **¿Tiene Linux?** Sí, el dueño confirmó: **i5-10400F, 16 GB, disco aparte con Linux vacío y un
  disco de 2 TB con Windows** (ver ficha del §7). Falta el tamaño del disco de Linux y si es SSD.
- **Varios proyectos aislados:** el diseño está en el **§8** (Docker por proyecto + Traefik con
  subdominios, o Proxmox con un contenedor por proyecto).

**Estado: 🟡 ABIERTO** — ficha del equipo hecha (§7); faltan 5 datos del §8 y la investigación final
de instalación.
