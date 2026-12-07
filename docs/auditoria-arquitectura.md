# Auditoría de arquitectura — `services/identidad`

> **Qué es este archivo.** La tabla de cumplimiento que exige el prompt (`docs/prompts/01-…txt`, bloque
> `CUMPLIMIENTO OBLIGATORIO`). Se actualiza **al final de cada entrega**, con la salida real de los comandos.
>
> Una ✅ sin la salida del comando no cuenta. Una ❌ sin plan concreto no se acepta.

**Fecha:** 06-12-2026 · **Commit:** `8242e27` · **Quien audita:** el coordinador (no el agente que escribió el código)

---

## Tabla de cumplimiento

| # | Regla | Comando | Salida real (resumen) | ✅/❌ | Si ❌: qué falta y en qué paso |
|---|---|---|---|---|---|
| 1 | Árbol real | `find . -type d \| sort` | `adapter{in/rest{dto,seguridad}, out{codigos,eventos,identificadores,notificacion,persistencia,seguridad,tiempo,transaccion}}, application{caso,dto,port}, domain{error,evento}` | ⚠️ | Falta `bootstrap/`, `domain/{modelo,valor,estado,politica,instantanea}`, `application/{port/salida,soporte}`, `persistencia/{entidad,mapeo,repositorio,soporte}` → **pasos 1, 4 y 5** |
| 2 | Tamaño por paquete | `find … \| wc -l` + `cat … \| wc -l` | `domain`: 51 archivos / 2,675 líneas · `application`: 33 / 1,527 · `adapter/in/rest`: 23 / 1,384 · `adapter/out/persistencia`: 13 / 1,801 | ✅ | — (el más heterogéneo es `persistencia`: 13 archivos, 4 roles) |
| 3 | Cero imports del borde en el núcleo | `grep -rl "adapter\." domain/ application/` | **vacío** | ✅ | — |
| 4 | Cero frameworks en el núcleo | `grep -rn "@Entity\|org.springframework\|jakarta.persistence\|java.sql\|@Autowired" domain/ application/` | **vacío** | ✅ | — |
| 5 | Transacciones solo en el borde | `grep -rn "@Transactional" application/ domain/` | **vacío** | ✅ | — |
| 6 | Entidades con nombre de fila | `grep -rl "@Entity" adapter/out/persistencia/` | `SesionJpa` · `IntentoLoginJpa` · `CodigoAccesoJpa` · `UsuarioJpa` — **ninguna termina en `Fila`** | ❌ | Las 4 se renombran a `…Fila` → **paso 2** (decisión 187) |
| 7 | Vocabulario limpio en el dominio | `grep -rni "tabla\|columna\|persistid\|\bRow\b" domain/` | 7 aciertos: `DatosPersistidosUsuario` (el archivo y 3 usos) y `Usuario.exigirPersistido(...)` | ❌ | `DatosPersistidosUsuario` → `EstadoDelUsuario` en `domain/instantanea/`; `exigirPersistido` → `exigirEstadoValido` → **paso 3** (decisión 188) |
| 8 | Java 21 | `./scripts/check-java21.sh` | **exit 0** · 0 violaciones · 0 avisos | ✅ | — |
| 9 | Arquitectura | `./scripts/check-arquitectura.sh` | **exit 0** · 6/6 reglas | ✅ | — |
| 10 | Pruebas | `./scripts/test-todo.sh` | **exit 0** · 238 núcleo + 72 persistencia + 95 API = **405**, 0 saltadas | ✅ | — |

---

## Lectura honesta del resultado

**7 de 10 en verde.** Las tres que fallan no son de arquitectura, son de **empaquetado y nombres**, y son
exactamente las que el plan de migración ya tenía previstas:

| Falla | Se arregla en | Riesgo |
|---|---|---|
| #1 árbol | pasos 1, 4 y 5 | bajo: mover carpetas |
| #6 entidades `*Jpa` | paso 2 | bajo: renombrar (lo vigila el gate) |
| #7 vocabulario | paso 3 | medio: el record es contrato de `Usuario.reconstruir` |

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
