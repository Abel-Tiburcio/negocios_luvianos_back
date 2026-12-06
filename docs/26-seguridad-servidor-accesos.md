# 26 — Seguridad del servidor y accesos

Endurecer el VPS y controlar quién entra. La mayoría de los incidentes no son ataques
sofisticados: es un servidor con contraseña débil y el puerto 22 abierto al mundo.

## 1. Acceso al servidor (SSH)

| Regla | Cómo se hace | Por qué |
|---|---|---|
| **Solo llaves, sin contraseña** | `PasswordAuthentication no` | Un robot prueba miles de contraseñas por hora |
| **Sin login de root** | `PermitRootLogin no` | Root es el usuario que todos intentan |
| **Usuario propio con sudo** | `adduser abel && usermod -aG sudo abel` | Cada acción queda atribuida a una persona |
| **Puerto 22 cerrado a internet** *(opcional)* | Cambiar puerto o limitar por IP | Reduce el ruido de escaneos |
| **fail2ban** | 5 intentos fallidos → bloqueo 1 h | Corta la fuerza bruta |
| **Llave con passphrase** | `ssh-keygen -t ed25519 -a 100` | Si te roban la llave, no entran |
| **Guarda la llave de respaldo** | Copia cifrada fuera de la laptop | Si pierdes la llave, pierdes el servidor |

Configuración mínima en `/etc/ssh/sshd_config`:

```
PermitRootLogin no
PasswordAuthentication no
PubkeyAuthentication yes
MaxAuthTries 3
ClientAliveInterval 300
ClientAliveCountMax 2
```

Después: `sudo systemctl restart sshd` **con la sesión actual abierta** (si cierras antes de
probar la llave nueva, te quedas fuera).

Documentación: `sshd_config` https://man7.org/linux/man-pages/man5/sshd_config.5.html ·
Guía de Ubuntu Server https://ubuntu.com/server/docs · fail2ban
https://github.com/fail2ban/fail2ban/wiki

## 2. Cortafuegos y actualizaciones

| Pieza | Configuración |
|---|---|
| **UFW** | `ufw default deny incoming` · `ufw allow 22/tcp` · `ufw allow 80,443/tcp` · `ufw enable` |
| **Actualizaciones automáticas** | `unattended-upgrades` activado para parches de seguridad |
| **Zona horaria y hora** | `timedatectl set-timezone America/Mexico_City`, NTP activo |
| **Docker** | Contenedores sin `--privileged`; sin montar `/var/run/docker.sock`; usuario no root dentro del contenedor |
| **Puertos de servicios** | PostgreSQL y MinIO **no** se publican a internet; solo red interna de Docker |

Verificación rápida:
```bash
sudo ufw status verbose
ss -tulpn                      # qué escucha y en qué interfaz
sudo fail2ban-client status sshd
```

Documentación: UFW https://help.ubuntu.com/community/UFW ·
seguridad de Docker https://docs.docker.com/engine/security/

## 2 bis. Red del nodo: **sin puertos abiertos** (aplica al VPS y a la PC de casa)

Con la arquitectura de nodos (doc 37), ningún servidor recibe conexiones de internet: **todo sale
hacia afuera** por un túnel. Eso cambia las reglas del cortafuegos:

| Regla | Nodo VPS | Nodo casa (tu PC) |
|---|---|---|
| Puertos entrantes abiertos | **Ninguno** (ni 80/443: los sirve el túnel) | **Ninguno** |
| SSH desde internet | ❌ No: solo por **Tailscale** o el túnel | ❌ No aplica |
| Salida permitida | 443 (túnel, GitHub, respaldos, pasarela) | Igual |
| Base de datos | Solo red interna de Docker | Solo red interna de Docker |
| Servicios publicados | Solo el gateway, y **solo al túnel** | Igual |

```
ufw default deny incoming
ufw default allow outgoing
ufw allow in on tailscale0        # administración solo por Tailscale
ufw enable
```

**Consecuencia:** `fail2ban` deja de ser la defensa principal (no hay SSH público que atacar) y pasan
a importar más: **tokens de nodo**, **mTLS** hacia el plano de control y las actualizaciones
automáticas.

## 2 ter. Endurecer **la PC de casa** (es un servidor más, y está en tu casa)

| Riesgo | Medida |
|---|---|
| Se va la luz | **No-break** antes del primer cliente de pago; autoarranque del sistema al volver |
| Alguien la toca | Cuenta sin privilegios, sesión bloqueada, sin pantalla de login con tu usuario |
| Disco extraído o robado | Cifrado de disco (LUKS) **solo si no complica el arranque automático**; si se cifra, hay que probar el reinicio |
| Actualizaciones | `unattended-upgrades` activo; reinicio programado a las 4 am |
| Fugas de datos | El disco de Windows queda **fuera**: los datos del proyecto solo en el disco Linux |
| Acceso remoto | Solo por túnel/Tailscale con 2 pasos; **nunca** abrir puertos en el módem |
| Respaldo | Diario fuera de casa (si se quema el disco, el negocio sigue) |
| Calor/polvo | Limpieza periódica; el i5 con uso bajo no debería calentarse |

## 3. Secretos y configuración

| Regla | Bien | Mal |
|---|---|---|
| Contraseñas de base | En `.env` con permisos `600`, fuera del repo | En `application.properties` del repo |
| Llaves de API | Variables de entorno del contenedor | En el código o en un chat |
| Llave de pasarela | Rotable y guardada con acceso mínimo | Compartida por WhatsApp |
| Respaldos | Cifrados con `restic` | `.sql` en el escritorio |
| `.env.example` | Sí, sin valores reales | `.env` versionado |

Además: el usuario de PostgreSQL de la app **no** es `postgres`; se crea uno con permisos solo
sobre su base (`envios_user`). Nada de `GRANT ALL` innecesario.

## 4. Accesos de las personas y las cuentas

| Cuenta | Control |
|---|---|
| GitHub (repo) | **2FA obligatorio**, llave SSH por dispositivo |
| Registrador del dominio | 2FA + bloqueo de transferencia |
| OVHcloud | 2FA; API keys solo si se automatiza |
| Pasarela de pagos | 2FA; permisos separados (quien cobra no administra) |
| Correo del dominio | 2FA |
| Panel de admin de la app | 2FA obligatorio (doc 10) |
| Base de datos de producción | Sin acceso directo desde laptops; solo vía túnel |

Regla: **ninguna cuenta de cliente o negocio puede entrar al panel de admin**, y el acceso de
soporte es de solo lectura salvo autorización expresa.

## 5. HTTPS y cabeceras

| Elemento | Valor |
|---|---|
| Protocolo | TLS 1.2+ (ideal 1.3), HTTP/2 |
| Certificado | Let's Encrypt, renovación automática, **alerta si quedan < 15 días** |
| HSTS | `Strict-Transport-Security` con `max-age` largo |
| CSP | Content-Security-Policy restrictiva (solo tu dominio y la pasarela) |
| Otros | `X-Content-Type-Options: nosniff`, `Referrer-Policy`, `Permissions-Policy` |
| Redirección | HTTP → HTTPS y `ruta-luvianos.com`/`www` → `rutaluvianos.com` (301) |

Configuración de referencia: generador de Mozilla https://ssl-config.mozilla.org/ ·
revisión de cabeceras https://securityheaders.com/ (bloquea bots, pero funciona en el navegador).

## 6. Auditoría y vigilancia

- **Registro de auditoría** de acciones sensibles (doc 06: tabla `auditoria`).
- Logs de acceso SSH (`/var/log/auth.log`) revisados por fail2ban; alerta si hay muchos intentos.
- **Alerta al iniciar sesión**: el servidor manda un mensaje a Telegram en cada login SSH.
- Revisión trimestral de usuarios y llaves autorizadas (`~/.ssh/authorized_keys`).

## 7. Qué hacer si algo se compromete

1. **Aislar**: cortar el acceso. En un nodo: **revocar su token**, cerrar el túnel y, si es la PC,
   desconectarla de la red. En el plano de control: modo mantenimiento (nivel 1 del botón de pánico).
2. **Rotar** todas las contraseñas y llaves (base, pasarela, correo, API del bot).
3. **Investigar** con logs: qué entró, cuándo, qué tocó.
4. **Restaurar** desde respaldo verificado si hubo modificación de datos.
5. **Avisar** a los afectados si hubo datos personales involucrados (obligación legal, doc 11).
6. **Documentar** el incidente y la acción correctiva.

Tener esto escrito antes de necesitarlo es lo que separa un susto de un desastre.

## 8. Checklist de endurecimiento (para el día que se contrate el VPS)

- [ ] Usuario propio con sudo; root deshabilitado.
- [ ] Solo llaves SSH; contraseñas deshabilitadas.
- [ ] Llave de respaldo guardada cifrada.
- [ ] UFW activo: solo 22, 80, 443.
- [ ] fail2ban activo en SSH.
- [ ] `unattended-upgrades` activo.
- [ ] Zona horaria y NTP correctos.
- [ ] PostgreSQL y MinIO **sin** puerto público.
- [ ] `.env` con permisos 600 y fuera de Git.
- [ ] Usuario de base dedicado (no `postgres`).
- [ ] 2FA en GitHub, registrador, OVH, pasarela y correo.
- [ ] HTTPS con renovación automática y alerta de vencimiento.
- [ ] Cabeceras de seguridad configuradas.
- [ ] Alerta de login SSH a Telegram.
- [ ] Respaldo diario + prueba de restauración mensual (doc 25).
- [ ] Este documento revisado y firmado por ti.

---

## 🗣️ Comentarios del dueño

> Sin comentarios específicos del dueño en este documento.

## 🤖 Respuesta del agente (Hermes)

Checklist de 16 puntos listo para el día que se contrate el VPS.

## 📌 Pendientes para cerrar este documento

- [ ] Ejecutar el checklist al contratar el servidor.

---

## 🗣️ Comentarios del dueño (ronda 2)

> «Hay que ir pensando en algun scrip para cortar todo desde un lugar,, es decir, esta pasando algo lo ejecuto y se apga todo, vps y que mas podria ser?»

## 🤖 Respuesta del agente

Sí: se llama **botón de pánico** (kill switch) y conviene tenerlo escrito **antes** de necesitarlo.
No es "apagar el VPS": si apagas el servidor, los cargos programados pueden seguir y pierdes la
evidencia. Se hace por niveles:

| Nivel | Qué hace | Cuándo se usa |
|---|---|---|
| **1. Modo mantenimiento** | Nginx responde una página "volvemos en un rato" (503); nadie puede comprar | Falla grave o migración riesgosa |
| **2. Congelar dinero** | Se desactivan cobros y liberaciones (feature flag) | Duda de fraude o error en pagos |
| **3. Pausar reparto** | No se asignan envíos nuevos; los que están en ruta siguen | Accidente, clima extremo |
| **4. Escalar a cero** | `kubectl scale --replicas=0` en los servicios | Ataque o compromiso |
| **5. Aislar el servidor** | UFW cierra todo salvo tu IP; se revocan llaves | Compromiso confirmado |
| **6. Restaurar** | Desde respaldo verificado (doc 25) | Después del incidente |

Script único `deploy/scripts/emergency.sh <nivel>` con confirmación por texto, que **registra en
`auditoria`** y avisa por Telegram. Y un `emergency-off.sh` para volver a operar.

Lo que **no** se hace: apagar el VPS desde el panel del proveedor (no deja rastro, no avisa a
nadie y puede cortar la base a media escritura).

## 📌 Pendientes para cerrar

- [ ] Escribir el script `emergency.sh` con los 6 niveles cuando exista el VPS.

---

## 🗣️ Comentarios del dueño (ronda 3) y cierre

Revisión del 04-12-2026 con la arquitectura de nodos ya definida (doc 37):

| Problema encontrado | Corrección |
|---|---|
| El documento asumía **SSH público con puerto 22** y UFW abriendo 80/443 | Nuevo **§2 bis**: ningún puerto entrante; administración solo por **Tailscale**; la base solo en red interna |
| No decía nada de **la PC de casa**, que ahora también es servidor | Nuevo **§2 ter** con los riesgos físicos y eléctricos de tenerlo en casa |
| Los incidentes solo contemplaban el VPS | Se agregó **revocar el token del nodo** y cerrar su túnel |
| Había un **punto vacío** en el checklist | Eliminado |
| El **botón de pánico** solo hablaba del VPS | Se extiende a todos los nodos: `emergency.sh <nivel> [--nodo casa|vps-1|todos]` |

### Botón de pánico, versión multi-nodo

| Nivel | Qué hace | Alcance |
|---|---|---|
| 1. Mantenimiento | Página 503; nadie compra | Todos |
| 2. Congelar dinero | Se apagan cobros y liberaciones | Todos |
| 3. Pausar reparto | No se asignan envíos nuevos | Todos |
| 4. Escalar a cero | Servicios con 0 réplicas | Un nodo o todos |
| 5. Aislar nodo | Se revoca el token y se cierra el túnel | Un nodo |
| 6. Restaurar | Desde respaldo verificado | Un nodo |

Cada ejecución **deja registro en `auditoria`** y avisa por Telegram con quién, qué nivel y a qué nodo.

## 📌 Pendientes para cerrar este documento

- [ ] **Ejecutar el checklist** el día que se instale el nodo casa y cuando se contrate el VPS
      (no bloquea la documentación).
- [ ] Escribir `emergency.sh` y `emergency-off.sh` cuando exista el primer nodo real.
- [ ] Decidir si el disco del nodo casa se cifra con LUKS (implica probar el arranque automático).

**Estado: ✅ CERRADO** (visto bueno final pendiente).
