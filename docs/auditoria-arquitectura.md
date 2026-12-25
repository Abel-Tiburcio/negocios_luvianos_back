# Auditoría de arquitectura — `services/identidad`

> **Qué es este archivo.** La tabla de cumplimiento que exige el prompt (`docs/prompts/01-…txt`, bloque
> `CUMPLIMIENTO OBLIGATORIO`). Se actualiza **al final de cada entrega**, con la salida real de los comandos.
>
> Una ✅ sin la salida del comando no cuenta. Una ❌ sin plan concreto no se acepta.

**Fecha:** 06-12-2026 (entrega **7b-1**: JWT + Spring Security) · **Commit:** pendiente de sello · **Quien audita:** el coordinador

---

## Tabla de cumplimiento

| # | Regla | Comando | Salida real (resumen) | ✅/❌ | Si ❌: qué falta y en qué paso |
|---|---|---|---|---|---|
| 1 | Árbol real | `find . -type d \| sort` | `bootstrap/` · `domain/{modelo,valor,estado,politica,instantanea,error,evento}` · `application/{port/entrada,port/salida,caso,dto,soporte}` · `adapter/in/rest{dto,seguridad}` · `adapter/out/persistencia/{entidad,mapeo,repositorio,soporte}` + `adapter/out/seguridad` y 6 adaptadores más | ✅ | — |
| 2 | Tamaño por paquete | `find … \| wc -l` + `cat … \| wc -l` | **138 fuentes / 8 592 líneas**. `domain`: 51 / 2 742 · `application`: 36 / 1 701 · `adapter/in/rest`: 25 / 1 574 · `persistencia`: 13 / 1 815 · `adapter/out/seguridad`: 4 / 378 · `bootstrap`: 2 / 174 | ✅ | — |
| 3 | Cero imports del borde en el núcleo | `grep -rl "adapter\." domain/ application/` | **vacío** | ✅ | — |
| 4 | Cero frameworks en el núcleo | `grep -rn "@Entity\|org.springframework\|jakarta.persistence\|java.sql\|@Autowired" domain/ application/` | **vacío** | ✅ | — |
| 5 | Transacciones solo en el borde | `grep -rn "@Transactional" application/ domain/` | **vacío** | ✅ | — |
| 6 | Entidades con nombre de fila | `grep -rl "@Entity" adapter/out/persistencia/entidad/` | `CodigoAccesoFila` · `IntentoLoginFila` · `SesionFila` · `UsuarioFila` | ✅ | — |
| 7 | Vocabulario limpio en el dominio | `grep -rni "tabla\|columna\|persistid\|\bRow\b" domain/` | **vacío** | ✅ | — |
| 8 | Java 21 | `./scripts/check-java21.sh` | **exit 0** · 0 violaciones · 0 avisos | ✅ | — |
| 9 | Arquitectura | `./scripts/check-arquitectura.sh --estricto` | **exit 0** · **10/10 reglas** (incluye nombres y vocabulario) | ✅ | — |
| 10 | Pruebas | `./scripts/test-todo.sh` | **exit 0** · 238 núcleo + 72 persistencia + 111 API = **421**, 0 saltadas | ✅ | — |

> **Lo que movió 7b-1:** `FiltroDeToken` ya no existe (lo sustituye el resource server),
> `GeneradorToken` se partió en dos puertos (`GeneradorDeRefresco` + `EmisorDeTokens`) y
> `Sesion.abrir` acepta la vigencia del refresco ya resuelta por el borde (`docs/70` §2). El núcleo
> sigue con **cero** imports de Spring: la cadena vive en `adapter/in/rest/seguridad` y el JWT se
> firma en `adapter/out/seguridad`.

---

## Lectura honesta del resultado

**10 de 10 en verde tras la migración** (antes: 7 de 10). Las tres que fallaban eran de **empaquetado y nombres**,
no de arquitectura, y se arreglaron en los pasos 1–5:

| Fallaba | Se arregló en | Riesgo real que hubo |
|---|---|---|
| #1 árbol | pasos 1, 4 y 5 | bajo (mover carpetas) |
| #6 entidades `*Jpa` | paso 2 | bajo (renombrar; lo vigila el gate) |
| #7 vocabulario | paso 3 | **medio**: el record es contrato de `Usuario.reconstruir` |

**Lección que se pagó en la migración:** `AplicacionIdentidad` **no** puede vivir en `bootstrap/`. Spring Boot
busca la configuración y arranca el *component scan* en el paquete de esa clase; al moverla a un subpaquete deja
de ver los adaptadores y las pruebas `@WebMvcTest` fallan con *"Unable to find a @SpringBootConfiguration"*.
**La clase de arranque se queda en la raíz del paquete**; a `bootstrap/` solo va el cableado.

**Lo que esta tabla demuestra y ninguna afirmación puede sustituir:** las reglas de dependencia
(#3, #4, #5) están **limpias de verdad**, no "limpias de palabra". Un núcleo sin frameworks no es una
opinión: es un `grep` vacío.

---

## Cómo volver a generar esta tabla

```bash
cd services/identidad/src/main/java/mx/rutaluvianos/identidad

find . -type d | sort

for d in domain application adapter/in/rest adapter/out/persistencia; do
  n=$(find $d -name '*.java' | wc -l | tr -d ' ')
  l=$(cat $(find $d -name '*.java') 2>/dev/null | wc -l | tr -d ' ')
  echo "$d → $n archivos, $l líneas"
done

grep -rl "adapter\." domain/ application/                       || echo "VACÍO ✓"
grep -rn "@Entity\|org.springframework\|jakarta.persistence\|java.sql\|@Autowired" domain/ application/ || echo "VACÍO ✓"
grep -rn "@Transactional" application/ domain/                  || echo "VACÍO ✓"
grep -rl "@Entity" adapter/out/persistencia/ | xargs -n1 basename
grep -rni "tabla\|columna\|persistid\|\bRow\b" domain/          || echo "VACÍO ✓"

cd ~/envios-articulos && ./scripts/check-java21.sh && ./scripts/check-arquitectura.sh && ./scripts/test-todo.sh
```

**Regla del proyecto:** esta tabla se actualiza al cerrar **cada** entrega, no cuando alguien se acuerde.

---

## Entrega U (22-12-2026): tabla de auditoría (`docs/83` §1, decisiones 253 y 254)

**Quien audita:** el coordinador, con comandos propios, después de **tres rondas** del agente revisor (veredicto final
`APROBADO`; hallazgos H-1 a H-5 y R-1 a R-4 corregidos, todos con prueba que falla si se quita la corrección).

| # | Regla | Comando | Salida real (resumen) | ✅/❌ | Si ❌: qué falta |
|---|---|---|---|---|---|
| 3-4 | Cero frameworks ni imports del borde en el núcleo | `grep -rn "org.springframework\|jakarta.persistence\|java.sql\|java.net.http" domain/ application/` | **vacío** (0 líneas) | ✅ | — |
| 8 | Java 21 | `./scripts/check-java21.sh` | «Java 21 respetado ✅ (avisos: 0)» | ✅ | — |
| 9 | Arquitectura | `./scripts/check-arquitectura.sh --estricto` | «arquitectura respetada ✅ (modo estricto)» | ✅ | — |
| 10 | Pruebas | `mvn -B test` en `services/identidad` (Maven del sistema) | **`Tests run: 584, Failures: 0, Errors: 0, Skipped: 0`** · BUILD SUCCESS | ✅ | — |
| 10b | Pruebas con el script del repo | `./scripts/test-todo.sh` | **no se pudo correr aquí**: falta `.tools/junit-console.jar` | ❌ | Correrlo en la máquina del dueño; no se dio por pasado |

**Qué trae:** migración `V5__auditoria.sql` (una sola tabla, inmutable con triggers de `UPDATE`, `DELETE` y `TRUNCATE`), puerto
`RegistroDeAuditoria`, `OperacionAuditada` (si falla escribir la auditoría, la operación se cancela: decisión 254) y el saneado de
secretos del dato antes y después. **Todavía ningún caso de uso la usa**: eso se hace en los cambios J, S, I y A.

**Límites conocidos (no bloquean, quedan anotados):** el saneado es por lista, así que claves exóticas pegadas a otra palabra
(`clientkey`, `telpin`) se cuelan; `p4ssword` también. `SqlExceptionHelper` quedó en `OFF` para toda la aplicación porque
imprime la fila completa de un CHECK fallido. Si quien llama ya trae una transacción abierta, la fila `negado` se pierde
(documentado en el Javadoc y fijado por una prueba). Un superusuario puede desactivar el trigger; en producción la aplicación
debe conectarse con un rol que no sea dueño de la tabla.

---

## Entrega J (22-12-2026): JWT con RS256 (`docs/83` §2, decisiones 241 y 255, API 1.6.0)

**Quien audita:** el coordinador, tras **dos rondas** del agente revisor (veredicto final `APROBADO`; sus 5 hallazgos
corregidos, cada uno con prueba que falla si se quita la corrección).

| # | Regla | Comando | Salida real (resumen) | ✅/❌ | Si ❌: qué falta |
|---|---|---|---|---|---|
| 3-4 | Cero frameworks ni imports del borde en el núcleo | `grep -rn "org.springframework\|jakarta.persistence\|java.sql\|java.net.http" domain/ application/` | **vacío** (0 líneas) | ✅ | — |
| 8 | Java 21 | `./scripts/check-java21.sh` | «Java 21 respetado ✅ (avisos: 0)» | ✅ | — |
| 9 | Arquitectura | `./scripts/check-arquitectura.sh --estricto` | «arquitectura respetada ✅ (modo estricto)» | ✅ | — |
| 10 | Pruebas | `mvn -B test` en `services/identidad` | **`Tests run: 617, Failures: 0, Errors: 0, Skipped: 0`** · BUILD SUCCESS | ✅ | — |
| 10b | Pruebas con el script del repo | `./scripts/test-todo.sh` | **no se pudo correr aquí** (falta `.tools/junit-console.jar`) | ❌ | Correrlo en la máquina del dueño |
| 11 | Ninguna clave real en el repositorio | `git grep "BEGIN PRIVATE KEY"` fuera de docs y pruebas | solo las cadenas con las que el código reconoce el formato | ✅ | — |

**Qué trae:** firma `RS256` con `kid` (huella RFC 7638), clave privada solo por archivo o variable y el servicio **no arranca** si falta,
es inválida, está cifrada, es PKCS#1 o mide menos de 2048 bits; `GET /.well-known/jwks.json` público sin datos privados; la
migración `V6` cierra todas las sesiones abiertas (decisión 255). Los tokens HS256, `none`, PS256/RS384/RS512 y la confusión de
algoritmo dan 401.

**Límites conocidos (no bloquean):** sigue habiendo **una sola clave** en el JWKS (la rotación sigue pendiente, `docs/70` §9); el
arranque real con `spring-boot:run` y un `curl` al JWKS no se probaron (solo Testcontainers); la ruta del JWKS queda fuera de `/v1`
por ser el descubrimiento estándar y hay que confirmarla con el dueño.

---

## Entrega S (22-12-2026): segundo paso del admin (`docs/83` §3, decisiones 64, 231, 254, 256; API 1.7.0, V7)

**Quien audita:** el coordinador, tras **dos rondas** del agente revisor (veredicto final `APROBADO`; 28 mutaciones en la primera ronda
y 21 en la segunda; sus hallazgos H-01 a H-06 y H-09 corregidos, cada uno con prueba que falla si se quita la corrección).

| # | Regla | Comando | Salida real (resumen) | ✅/❌ | Si ❌: qué falta |
|---|---|---|---|---|---|
| 3-4 | Cero frameworks ni imports del borde en el núcleo | `grep -rn "org.springframework\|jakarta.persistence\|java.sql\|java.net.http" domain/ application/` | **vacío** (0 líneas); `Totp.java` usa `javax.crypto` de la JDK, no un framework | ✅ | — |
| 8 | Java 21 | `./scripts/check-java21.sh` | «Java 21 respetado ✅ (avisos: 0)» | ✅ | — |
| 9 | Arquitectura | `./scripts/check-arquitectura.sh --estricto` | «arquitectura respetada ✅ (modo estricto)» | ✅ | — |
| 10 | Pruebas | `mvn -B clean test` en `services/identidad` | **`Tests run: 709, Failures: 0, Errors: 0, Skipped: 0`** · BUILD SUCCESS | ✅ | — |
| 10b | Pruebas con el script del repo | `./scripts/test-todo.sh` | **no se pudo correr aquí** (falta `.tools/junit-console.jar`) | ❌ | Correrlo en la máquina del dueño |
| 11 | Ningún secreto real en el repositorio | `git grep "IDENTIDAD_SEGUNDO_PASO_CLAVE="` | solo el marcador `cambiar_en_produccion`, que **no es** una clave válida: el servicio no arranca con él | ✅ | — |

**Qué trae:** TOTP (RFC 6238, vectores del RFC en las pruebas), 8 códigos de recuperación con hash argon2id y de un solo uso atómico,
código por correo de 10 min, bloqueo de 15 min tras 5 fallos, topes de 3 por hora y 10 por día, acceso intermedio de un solo uso,
marca `amr`, secreto TOTP cifrado con AES-256-GCM, y `/v1/admin/**` y la asignación de roles exigen `mfa`.

**Límites conocidos:** ver `docs/83` §9 (riesgos aceptados y decisiones D-S1 a D-S6). El aviso de bloqueo y el código por correo no se
entregan hasta que haya proveedor de correo; el comando de servidor para recuperar a un admin aún no existe.

---

## Entrega A (22-12-2026): script del primer admin (`docs/83` §5, decisiones 135 y 259; API 1.7.1, sin migración)

**Quien audita:** el coordinador · **Revisión independiente:** dos rondas (24 de 25 mutaciones detectadas en la primera; el sobreviviente `SecureRandom` → `Random` se corrigió y se volvió a matar).

| # | Regla | Comando | Salida real (resumen) | ✅/❌ | Si ❌: qué falta |
|---|---|---|---|---|---|
| 3-4 | Cero frameworks ni imports del borde en el núcleo | `grep -rnE "org.springframework\|jakarta.persistence\|java.sql\|java.net.http" domain/ application/` | 0 coincidencias | ✅ | — |
| 8 | Java 21 | `./scripts/check-java21.sh` | «Java 21 respetado ✅ (avisos: 0)» | ✅ | — |
| 9 | Arquitectura | `./scripts/check-arquitectura.sh --estricto` | «arquitectura respetada ✅ (modo estricto)» | ✅ | — |
| 10 | Pruebas | `mvn -B clean test` en `services/identidad` | **`Tests run: 779, Failures: 0, Errors: 0, Skipped: 1`** · BUILD SUCCESS | ✅ | La saltada es la de `shellcheck` (no instalado) |
| 10b | Mutación del hallazgo H-01 | `SecureRandom` → `java.util.Random` y correr `GeneradorDeContrasenaTemporalSeguraTest` | `Tests run: 5, Failures: 1` (la prueba lo mata); archivo restaurado (md5 igual) | ✅ | — |
| 11 | Ningún secreto en el repositorio | `git grep "BEGIN .*PRIVATE KEY" -- infra .env.example` | 0 coincidencias; solo el marcador `cambiar_en_produccion` | ✅ | — |
| 12 | Sintaxis del script | `bash -n infra/scripts/crear-admin.sh` | sin errores | ✅ | `shellcheck` no está instalado: no verificado |

**Qué trae:** `infra/scripts/crear-admin.sh` (sin argumentos, no abre puerto), comando de la aplicación que corre dentro de `OperacionAuditada`, candado consultivo
contra carreras, contraseña temporal con `SecureRandom` mostrada una sola vez y solo con terminal, rechazo si ya hay admin o el correo/teléfono ya existe,
confirmación explícita en producción y auditoría `CREAR_PRIMER_ADMIN` (los rechazos dejan fila `NEGADO`).

**Límites conocidos:** caso A7 (cambio forzoso de la contraseña temporal) sin cumplir por falta del endpoint de cambiar contraseña; sin `recuperar-admin.sh`;
sin probar una terminal real ni `shellcheck`. Detalle en `docs/83` §9.

---

## Entrega I (22-12-2026): invitación de empleados y de personal de plataforma (`docs/83` §4, decisiones 218, 254, 257, 258; API 1.8.0, V8)

**Quien audita:** el coordinador · **Revisión independiente:** dos rondas (40 mutaciones propias; las 4 sobrevivientes reales se cerraron en la segunda).

| # | Regla | Comando | Salida real (resumen) | ✅/❌ | Si ❌: qué falta |
|---|---|---|---|---|---|
| 3-4 | Cero frameworks ni imports del borde en el núcleo | `grep -rnE "org.springframework\|jakarta.persistence\|java.sql\|java.net.http" domain/ application/` | 0 coincidencias | ✅ | — |
| 8 | Java 21 | `./scripts/check-java21.sh` | «Java 21 respetado ✅ (avisos: 0)» | ✅ | — |
| 9 | Arquitectura | `./scripts/check-arquitectura.sh --estricto` | «arquitectura respetada ✅ (modo estricto)» | ✅ | — |
| 10 | Pruebas | `mvn -B clean test` en `services/identidad` | **`Tests run: 919, Failures: 0, Errors: 0, Skipped: 1`** · BUILD SUCCESS | ✅ | La saltada es la de `shellcheck` (cambio A) |
| 11 | Ningún secreto en el repositorio | `git grep "BEGIN .*PRIVATE KEY" -- .env.example infra` | 0 coincidencias; el único dato nuevo de `.env.example` es `IDENTIDAD_INVITACION_VIGENCIA=PT48H` (no es secreto) | ✅ | — |
| 12 | Sin `.orig` ni `.rej` | `find . -name '*.orig' -o -name '*.rej'` | 0 | ✅ | — |

**Qué trae:** invitar (dueño a `encargado`/`empleado`, admin a personal de plataforma), anular, aceptar con cuenta nueva o con sesión; enlace aleatorio de 256 bits del que solo se guarda
la huella SHA-256, vigencia de 48 h, un solo uso atómico, respuesta idéntica exista o no la cuenta, rechazo genérico e idéntico, auditoría de cada paso con rollback si falla (decisión 254).

**Límites conocidos:** sin límite de tasa en el servicio (hay que ponerlo antes de conectar el correo real); sin proveedor de correo; la prueba de tiempo constante solo detecta diferencias gruesas.
Detalle y decisiones por confirmar: `docs/83` §9.

## Entrega P (22-12-2026): contraseña (restablecer y cambiar), contraseña temporal y límite de tasa (`docs/85`, decisiones 267 a 274)

**Quien audita:** el coordinador · **Revisión independiente:** dos rondas (48 mutaciones propias; 10 sobrevivieron y de ellas salieron las pruebas nuevas).

| # | Regla | Comando | Salida real (resumen) | ✅/❌ | Si ❌: qué falta |
|---|---|---|---|---|---|
| 3-4 | Cero frameworks ni imports del borde en el núcleo | `grep -rnE "org.springframework\|jakarta.persistence\|java.sql\|java.net.http" domain application` | 0 coincidencias | ✅ | — |
| 8 | Java 21 | `./scripts/check-java21.sh` | «Java 21 respetado ✅ (avisos: 0)» | ✅ | — |
| 9 | Arquitectura | `./scripts/check-arquitectura.sh --estricto` | «arquitectura respetada ✅ (modo estricto)» | ✅ | — |
| 10 | Pruebas | `mvn -B clean test` en `services/identidad` | **`Tests run: 1015, Failures: 0, Errors: 0, Skipped: 1`** (shellcheck no instalado) | ✅ | — |
| 11 | Ningún secreto en el repositorio | `git grep "BEGIN .*PRIVATE KEY"` | solo las cadenas con las que el código reconoce el formato | ✅ | — |
| 12 | Sin `.orig` ni `.rej` | `find . -name '*.orig' -o -name '*.rej'` | 0 | ✅ | — |

**Qué trae:** restablecer con el código `RECUPERAR`, cambiar con sesión, contraseña temporal de un solo uso (7 días) con cambio forzoso, límite de 30 por minuto por IP, 20 invitaciones por hora y 10 restablecimientos por hora por correo, IP real detrás de Cloudflare (`IDENTIDAD_PROXY_CONFIABLE`). V9, API 1.9.0.

**Límites conocidos:** contadores en memoria (con más de una instancia hace falta Redis, `docs/71` §5); el resto, en `docs/83` §9.

## Entrega C1 (22-12-2026): `catalogo` paso 1, esqueleto, RLS, tokens y auditoría (`docs/84` §9, decisiones 99, 261, 263)

**Quien audita:** el coordinador · **Revisión independiente:** dos rondas (68 mutaciones propias del revisor en la primera, más 37 nuevas y las 16 que sobrevivieron en la segunda; todas mueren).

| # | Regla | Comando | Salida real (resumen) | ✅/❌ | Si ❌: qué falta |
|---|---|---|---|---|---|
| 3-4 | Cero frameworks ni imports del borde en el núcleo | `grep -rnE "org.springframework\|jakarta.persistence\|java.sql\|java.net.http" domain application` | 0 coincidencias | ✅ | — |
| 8 | Java 21 | `./scripts/check-java21.sh` | «Java 21 respetado ✅ (avisos: 0)» | ✅ | — |
| 9 | Arquitectura | `./scripts/check-arquitectura.sh --estricto` | «arquitectura respetada ✅ (modo estricto)» para `identidad` y `catalogo` | ✅ | — |
| 10 | Pruebas | `mvn -B clean test` en `services/catalogo` | **`Tests run: 222, Failures: 0, Errors: 0, Skipped: 0`** | ✅ | — |
| 11 | Ningún secreto en el repositorio | `git grep "BEGIN .*PRIVATE KEY" -- services/catalogo` | solo en pruebas | ✅ | — |
| 12 | Sin `.orig` ni `.rej` | `find . -name '*.orig' -o -name '*.rej'` | 0 | ✅ | — |

**Qué trae:** servicio `catalogo` (puerto 8071) con esquema propio, RLS forzada por `negocio_id`, rol de aplicación sin privilegios, guardia que impide arrancar con permisos de más, tokens RS256 de `identidad` por JWKS (falla cerrada), auditoría inmutable propia, límite de tasa por IP y por persona, y un endpoint mínimo de productos borrador para demostrar el aislamiento.

**Límites conocidos:** el cierre de sesión de `identidad` no llega a `catalogo` (un token vale hasta que vence); límite de tasa en memoria; sin probar contra un `identidad` vivo. Detalle en la lista final de dudas.

## Entrega C2 (22-12-2026): `catalogo` paso 2, categorías y atributos (`docs/86`, K1 a K18)

**Quien audita:** el coordinador · **Revisión independiente:** dos rondas (45 mutaciones propias del revisor; sobrevivieron 8 y todas mueren tras la segunda ronda, más 30 del desarrollador).

| # | Regla | Comando | Salida real (resumen) | ✅/❌ | Si ❌: qué falta |
|---|---|---|---|---|---|
| 3-4 | Cero frameworks ni imports del borde en el núcleo | `grep -rnE "org.springframework\|jakarta.persistence\|java.sql\|java.net.http" domain application` | 0 coincidencias | ✅ | — |
| 8 | Java 21 | `./scripts/check-java21.sh` | «Java 21 respetado ✅ (avisos: 0)» | ✅ | — |
| 9 | Arquitectura | `./scripts/check-arquitectura.sh --estricto` | «arquitectura respetada ✅ (modo estricto)» para `identidad` y `catalogo` | ✅ | — |
| 10 | Pruebas | `mvn -B clean test` en `services/catalogo` | **`Tests run: 479, Failures: 0, Errors: 0, Skipped: 0`** (también con orden aleatorio de pruebas, semillas 11, 22, 33 y 44) | ✅ | — |
| 12 | Sin `.orig` ni `.rej` | `find . -name '*.orig' -o -name '*.rej'` | 0 | ✅ | — |

**Qué trae:** tablas globales `categoria` y `atributo_categoria` (V2), semilla de 32 categorías, lectura pública solo de las abiertas, administración en `/v1/admin/categorias` solo para `admin` con segundo paso, `est=ACTIVO` y `sid`, auditoría de cada cambio, y una guardia de arranque que comprueba presencia y exceso de políticas, triggers, índices y privilegios.

**Límites conocidos:** la unicidad de atributos entre padre e hija es del caso de uso y puede romperse por carrera; la lista de sesiones revocadas de `identidad` no llega a `catalogo`.

## Entrega C3 (22-12-2026): `catalogo` paso 3, el negocio (`docs/87`, N1 a N28)

**Quien audita:** el coordinador · **Revisión independiente:** dos rondas (58 mutaciones propias del revisor; 10 sobrevivieron y todas mueren tras la segunda ronda, más 42 del desarrollador).

| # | Regla | Comando | Salida real (resumen) | ✅/❌ | Si ❌: qué falta |
|---|---|---|---|---|---|
| 3-4 | Cero frameworks ni imports del borde en el núcleo | `grep -rnE "org.springframework\|jakarta.persistence\|java.sql\|java.net.http" domain application` | 0 coincidencias | ✅ | — |
| 8 | Java 21 | `./scripts/check-java21.sh` | «Java 21 respetado ✅ (avisos: 0)» | ✅ | — |
| 9 | Arquitectura | `./scripts/check-arquitectura.sh --estricto` | «arquitectura respetada ✅ (modo estricto)» para `identidad` y `catalogo` | ✅ | — |
| 10 | Pruebas | `mvn -B clean test` en `services/catalogo` | **`Tests run: 802, Failures: 0, Errors: 0, Skipped: 0`** (también con orden aleatorio) | ✅ | — |
| 12 | Sin `.orig` ni `.rej` | `find . -name '*.orig' -o -name '*.rej'` | 0 | ✅ | — |

**Qué trae:** `negocio`, `sucursal` y `negocio_categoria_autorizada` (V3); ciclo `BORRADOR → EN_REVISION → ACTIVO ⇄ SUSPENDIDO` con trigger en la base; cambiar domicilio o categoría de un activo lo devuelve a revisión; un admin nunca decide sobre su propio negocio; ficha pública sin teléfono ni datos internos; la guardia de arranque compara ahora el cuerpo de las funciones y la definición completa de los CHECK.

**Límites conocidos:** la lectura pública de los activos vive en la base y expone teléfono y dueño a cualquier transacción (la aplicación solo proyecta 6 columnas); el horario no expresa cierre pasada la medianoche; la autorización de categoría no se revoca; `municipioId` y `zonaId` sin validar.

## Entrega C4 (23-12-2026): `catalogo` paso 4, productos, artículos, stock y límites del plan (`docs/88`, P1 a P30)

**Quien audita:** el coordinador · **Revisión independiente:** tres rondas (1.ª: 65 mutaciones propias, CAMBIOS NECESARIOS; 2.ª: 50 mutaciones propias, CAMBIOS NECESARIOS; 3.ª: 28 mutaciones propias, **APROBADO** con 3 observaciones bajas: faltan pruebas para el candado de `crear` artículo, el de `ajustarStock` y el 409 de un alta de límites con `version` y sin fila).

| # | Regla | Comando | Salida real (resumen) | ✅/❌ | Si ❌: qué falta |
|---|---|---|---|---|---|
| 3-4 | Cero frameworks ni imports del borde en el núcleo | `grep -rnE "org.springframework\|jakarta.persistence\|java.sql\|java.net.http" domain application` | 0 coincidencias | ✅ | — |
| 8 | Java 21 | `./scripts/check-java21.sh` | «Java 21 respetado ✅ (avisos: 0)» | ✅ | — |
| 9 | Arquitectura | `./scripts/check-arquitectura.sh --estricto` | «arquitectura respetada ✅ (modo estricto)» | ✅ | — |
| 10 | Pruebas | `mvn -B clean test` en `services/catalogo` | **`Tests run: 998, Failures: 0, Errors: 0, Skipped: 0`** (el orden aleatorio lo corrió el desarrollador, no yo) | ✅ | — |
| 12 | Sin `.orig`, `.rej` ni `.mutbak` | `find . -name '*.orig' -o -name '*.rej' -o -name '*.mutbak'` | 0 | ✅ | — |
| — | Mutación propia del coordinador | JSON estricto apagado en `application.yml` | `ProductosRevisionApiTest`: 1 falla (la mutación muere); archivo restaurado | ✅ | — |

**Dudas para el dueño:** un negocio suspendido puede subir stock y cambiar precios; publicar, pausar y reactivar aceptan que no se mande `version`; el SKU solo admite letras, números, espacio y `- _ . / #`; el JSON con claves repetidas da 400 en todo el servicio; `maxFotos` y `maxZonas` se guardan pero nadie los usa hasta los pasos siguientes.

## Entrega C5 (25-12-2026): `catalogo` paso 5, fotos del producto (`docs/90`, F1 a F25)

**Quien audita:** el coordinador · **Revisión independiente:** dos rondas (1.ª: 69 mutaciones propias, CAMBIOS NECESARIOS; 2.ª: 40 mutaciones propias, APROBADO con observaciones menores)

| # | Regla | Comando | Salida real (resumen) | ✅/❌ | Si ❌: qué falta |
|---|---|---|---|---|---|
| 3-4 | Cero frameworks ni imports del borde en el núcleo | `grep -rlE "org.springframework\|jakarta\|java.sql\|org.hibernate\|com.fasterxml" domain application` | 0 coincidencias | ✅ | — |
| 8 | Java 21 | `./scripts/check-java21.sh` | «Java 21 respetado ✅ (avisos: 0)» | ✅ | — |
| 9 | Arquitectura | `./scripts/check-arquitectura.sh --estricto` | «arquitectura respetada ✅ (modo estricto)» | ✅ | — |
| 10 | Pruebas | `mvn -B -o clean test` en `services/catalogo` | **`Tests run: 1132, Failures: 0, Errors: 0, Skipped: 0`** (el orden aleatorio lo corrió el desarrollador, no yo) | ✅ | — |
| 12 | Sin `.orig`, `.rej` ni `.mutbak` | `find . -name '*.orig' -o -name '*.rej' -o -name '*.mutbak'` | 0 | ✅ | — |
| — | Mutación propia del coordinador | `TOPE_POR_PRODUCTO` de 5 a 6 | `ImagenesApiTest` + `ImagenesDeProductoTest`: 4 fallas (la mutación muere); md5 restaurado idéntico | ✅ | — |

**Observaciones abiertas del revisor (bajas, no bloquean):** memoria de la cola de subidas sin medir; el tope del semáforo no lo fija ninguna prueba; el handler `LinkageError` del `ManejadorDeErrores` es código muerto; el smoke test no verifica la cabecera RIFF/WEBP.

## Entrega C6 (25-12-2026): `catalogo` paso 6, búsqueda pública de productos (`docs/93`, B1 a B25)

**Quien audita:** el coordinador · **Revisión independiente:** dos rondas (1.ª: 105 mutaciones propias, CAMBIOS NECESARIOS por rendimiento y huecos de pruebas; 2.ª: 45 mutaciones propias, 42 muertas, APROBADO con observaciones menores)

| # | Regla | Comando | Salida real (resumen) | ✅/❌ | Si ❌: qué falta |
|---|---|---|---|---|---|
| 3-4 | Cero frameworks ni imports del borde en el núcleo | `grep -rlE "org.springframework\|jakarta\|java.sql\|org.hibernate\|com.fasterxml" domain application` | 0 coincidencias | ✅ | — |
| 8 | Java 21 | `./scripts/check-java21.sh` | «Java 21 respetado ✅ (avisos: 0)» | ✅ | — |
| 9 | Arquitectura | `./scripts/check-arquitectura.sh --estricto` | «arquitectura respetada ✅ (modo estricto)» | ✅ | — |
| 10 | Pruebas | `mvn -B -o clean test` en `services/catalogo` | **`Tests run: 1264, Failures: 0, Errors: 0, Skipped: 0`** (corrido por mí tras los últimos ajustes) | ✅ | — |
| 12 | Sin `.orig`, `.rej` ni `.mutbak` | `find . -name '*.orig' -o -name '*.rej' -o -name '*.mutbak'` | 0 | ✅ | — |
| — | Mutación propia del coordinador | mínimo de precio estricto (`>=` a `>`) en `ConstructorDeConsultaDeBusqueda` | `BusquedaPublicaApiTest.b11_el_rango_de_precio_incluye_los_extremos…` falla (la mutación muere); md5 restaurado idéntico | ✅ | — |

**Observaciones abiertas del revisor (bajas, no bloquean):** 3 mutantes vivos sin prueba (esperar turno del semáforo antes de `espera-maxima`; interrupción mientras se espera; `atributosFiltrables` sin tope de tiempo); los hilos de Tomcat esperan hasta 1 s por turno (un atacante con muchas IP podría ocuparlos); las cifras del README varían unos cientos de ms entre máquinas; el presupuesto de 8 palabras que coinciden se subió a 3 s tras la revisión.

## Entrega C7 (25-12-2026): `catalogo` paso 7, reservas de stock (`docs/94`, RV1 a RV27)

**Quien audita:** el coordinador · **Revisión independiente:** dos rondas (1.ª: CAMBIOS NECESARIOS menores; 2.ª: 52 mutaciones propias, 48 muertas, APROBADO con observaciones bajas que luego se cerraron).

| # | Regla | Comando | Salida real (resumen) | ✅/❌ | Si ❌: qué falta |
|---|---|---|---|---|---|
| 3-4 | Cero frameworks ni imports del borde en el núcleo | `grep -rlE "org.springframework\|jakarta\|java.sql\|org.hibernate\|com.fasterxml" domain application` | 0 coincidencias | ✅ | — |
| 8 | Java 21 | `./scripts/check-java21.sh` | «Java 21 respetado ✅ (avisos: 0)» | ✅ | — |
| 9 | Arquitectura | `./scripts/check-arquitectura.sh --estricto` | «arquitectura respetada ✅ (modo estricto)» | ✅ | — |
| 10 | Pruebas | `mvn -B -o clean test` en `services/catalogo` | **`Tests run: 1433, Failures: 0, Errors: 0, Skipped: 0`** (corrido por mí tras los últimos ajustes) | ✅ | — |
| 12 | Sin `.orig`, `.rej` ni `.mutbak` | `find . -name '*.orig' -o -name '*.rej' -o -name '*.mutbak'` | 0 | ✅ | — |
| — | Mutación propia del coordinador | tope de minutos de la reserva en `PoliticaDeReservas` (`minutos > tope` a `minutos > tope + 1`) | 17 fallos en `ReservasApiTest` (la mutación muere); revertida a mano y repetidas las pruebas afectadas: 65 en verde | ✅ | — |

**Observaciones abiertas (no bloquean):** la versión del artículo sube con cada reserva y el cambio de stock del dueño puede dar 409 con muchas ventas (medido por el revisor: 37 % con 6 ventas por minuto; sin corrupción ni 500); sin tope por IP en `/interno/**` el freno de basura depende del gateway; el modo servicio puede leer el costo y actualizar precios de cualquier negocio; mutantes bajos que quedaron vivos: `liberar` sin bloqueo propio (equivalente probable) y `SOLTAR` sin su condición (cubierto por el CHECK de la base).
