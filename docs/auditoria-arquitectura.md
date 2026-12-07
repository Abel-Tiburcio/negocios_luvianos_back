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
