# 62 — Convenciones y hooks para **cualquier** proyecto (cómo se replica)

> **Para qué sirve:** que las reglas de este proyecto no vivan solo aquí. Cualquier proyecto nuevo (Tortillerías,
> el bot, lo que venga) se monta **igual**: mismas convenciones, mismos candados y mismos verificadores.
>
> Se aplica en **4 pasos** y no depende de la memoria de nadie.

---

## 1. Las 10 reglas que se copian tal cual

| # | Regla | Dónde se vigila |
|---|---|---|
| 1 | **Documento antes que código** (ficha de la tabla, contrato del endpoint, reglas del dominio) | `scripts/check-docs.sh` + candado de revisión |
| 2 | **Nada de código sin revisión aprobada** | hook `candado-commit.py` + `scripts/sellar-revision.sh` |
| 3 | **Ningún secreto entra al repositorio** | hook `candado-secretos.py` |
| 4 | **Ningún secreto se muestra** en pantalla ni en el chat | hook `protector-de-secretos.py` |
| 5 | **Interfaces primero**: todo lo nuevo que el núcleo necesita o expone nace como **interfaz** (puerto) y la clase la implementa | hook `interfaces-primero.py` |
| 6 | **La arquitectura se verifica sola**: el núcleo no conoce Spring/JPA/HTTP; las entidades viven en el adaptador | `scripts/check-arquitectura.sh` (devuelve **1** si falla) |
| 7 | **La entidad JPA se llama `…Fila` y vive en `persistencia/entidad/`** (nunca dos roles con el mismo sufijo) | regla 7 del verificador |
| 8 | **Nada de vocabulario de base de datos en `domain/`** (tabla, columna, «persistido», Row) | regla 8 del verificador |
| 9 | **Arranque y cableado en su sitio** (`Aplicacion*` en la raíz, `Configuracion…` en `bootstrap/`) | regla 9 del verificador |
| 10 | **Los puertos de entrada viven en `port/entrada/`** (si una interfaz la implementa un caso de uso, es de entrada) | regla 10 del verificador |

---

## 2. Los 4 pasos para montarlo en otro proyecto

### Paso 1 — Copiar los hooks (una vez por perfil)

Los hooks viven en `~/.hermes/agent-hooks/` (compartidos entre perfiles) y **cada perfil** los declara en su
`config.yaml`:

```bash
# Ya existen tras este proyecto:
ls ~/.hermes/agent-hooks/
#   candado-commit.py · candado-secretos.py · protector-de-secretos.py · interfaces-primero.py
```

### Paso 2 — Declararlos en el perfil del proyecto

Respalda y añade el bloque (el orden importa: primero el candado de revisión, luego los demás):

```bash
cp <perfil>/config.yaml <perfil>/config.yaml.bak-hooks
```

```yaml
hooks:
  pre_tool_call:
    - command: "/Users/tiburcio/.hermes/agent-hooks/candado-commit.py"
      matcher: "terminal"
      timeout: 15
    - command: "/Users/tiburcio/.hermes/agent-hooks/candado-secretos.py"
      timeout: 20
    - command: "/Users/tiburcio/.hermes/agent-hooks/protector-de-secretos.py"
      matcher: "terminal"
      timeout: 10
    - command: "/Users/tiburcio/.hermes/agent-hooks/interfaces-primero.py"
      timeout: 15
```

**Aviso importante:** `candado-commit.py` e `interfaces-primero.py` tienen la ruta del repositorio **dentro del
código** (`REPO = Path("/Users/tiburcio/envios-articulos")`). Para otro proyecto hay que **duplicar el archivo**
con el nombre del proyecto y cambiar esa constante. No se comparte el mismo archivo entre dos repos: el candado
miraría a un repositorio que no es.

### Paso 3 — Aprobar los hooks y comprobarlos

```bash
hermes --profile <perfil> hooks list
hermes --profile <perfil> hooks doctor
```

La aprobación va por `(evento, comando)`. En el archivo `<perfil>/shell-hooks-allowlist.json`. Si después se
**edita** un script, hay que refrescar `script_mtime_at_approval` o el hook deja de dispararse (parece que
"desapareció", pero lo que pasa es que la aprobación venció).

### Paso 4 — Copiar los tres verificadores y los dos gestos

```
scripts/check-arquitectura.sh     ← reglas de dependencia; exit 1 si falla
scripts/check-docs.sh             ← encabezados, duplicados y enlaces rotos
scripts/sellar-revision.sh        ← escribe el sello que abre el candado de commit
```

Y los dos gestos que se vuelven costumbre:

1. **Flujo de dos agentes**: uno desarrolla, otro revisa con la lista de verificación y **evidencia** (sondas y
   mutaciones), y el coordinador **verifica con sus propios comandos** antes de sellar.
2. **Sellar después de aprobar**: `./scripts/sellar-revision.sh "APROBADO — <entrega>"` y **solo entonces**
   commitear.

---

## 3. Qué cambia en cada proyecto (y qué no)

| Se copia igual | Se adapta |
|---|---|
| Los 6 hooks y sus reglas | La ruta del repositorio en `candado-commit.py` e `interfaces-primero.py` |
| `check-arquitectura.sh` (las 10 reglas) | Las carpetas del proyecto (`services/`, si hay varios) |
| La regla "interfaces primero" | Las excepciones: en un proyecto Flutter/Firebase no aplica igual |
| El flujo de dos agentes y el sello | El significado de "código": en este proyecto, `services/` |
| El formato de error RFC 7807 | El catálogo de errores de negocio de ese dominio |

---

## 4. Cómo se aplica a **Tortillerías Luvianos** (concreto)

| Pieza | Estado allá | Qué hacer |
|---|---|---|
| **Secretos** | Ya tienen `.gitignore` y plantilla de entornos | Añadir `candado-secretos.py` y `protector-de-secretos.py` (duplicados con su ruta) |
| **Documento antes que código** | Ya lo hacen (docs + reglas en `AGENTS.md`) | Copiar `check-docs.sh` |
| **Revisión antes de commit** | No lo tienen | Copiar `candado-commit.py` + `sellar-revision.sh` y adoptar el sello |
| **Interfaces primero** | Su backend son **Cloud Functions** (TypeScript) | La regla se traduce: cada función expuesta declara **contrato/tipo** antes de implementarse |
| **Arquitectura verificada** | Firebase no tiene capas como estas | El equivalente: comprobar que las reglas de Firestore **no** se tocan sin revisión y que la app no habla con la base directamente |

> **Ojo:** la decisión 160 (`docs/61`) dice que **no** se comparte el backend. Compartir **las reglas y los
> candados** es otra cosa y sí conviene: son procesos, no código de negocio.

---

## 5. Lo que este kit **no** hace

- No decide si el diseño está bien: eso lo hace el revisor con la lista de `docs/53`.
- No evita que dos agentes se equivoquen a la vez: por eso el coordinador verifica con sus comandos.
- No sustituye las pruebas: un candado no prueba nada, solo impide saltarse un paso.
- No arregla un repositorio mal organizado: si el código está en la carpeta equivocada, el verificador dirá
  "respetada" y estará mintiendo. Hay que revisar las rutas del script al instalarlo.

---

## 6. Regla nueva (decisión 174): cada proyecto trae su README de arranque

**Todo proyecto debe poder levantarse copiando tres comandos del README.** Si alguien tiene que preguntar
"¿en qué puerto corre?", el README está incompleto.

### Lo que el README de **cualquier** proyecto debe tener

1. **Tabla de puertos** — con el aviso de cuáles están **reservados** para otro proyecto.
2. **Los comandos exactos** para: base de datos, aplicación y comprobar que está viva.
3. **Una llamada de ejemplo** (un `curl` o equivalente) que haga algo real, no solo el "hola mundo".
4. **Tabla de problemas comunes**: qué significa cada error y qué hacer.
5. **Dónde van las credenciales**: siempre `.env` (con `.env.example` versionado), nunca en el README.

### Plantilla (copiar y rellenar)

```markdown
## Cómo levantar el proyecto

> Puertos de este proyecto: base `<PUERTO_BD>` · API `<PUERTO_API>`.
> Reservados para otro proyecto: `<PUERTOS_AJENOS>`.

```bash
docker compose -f infra/docker-compose.yml up -d      # base
cd <servicio> && ./mvnw spring-boot:run               # API
curl http://localhost:<PUERTO_API>/actuador/salud
```

| Si ves… | Suele ser |
|---|---|
| Connection refused | el contenedor no está arriba |
| Port already in use | otra instancia viva |
```

### Regla de puertos (para que dos proyectos no choquen)

| Proyecto | Base de datos | API | Notas |
|---|---|---|---|
| **Ruta Luvianos** (este) | **5423** | **8070** | 10 menos que los naturales, a propósito |
| **Tortillerías Luvianos** | **5434** (verificado) | **8080** (verificado) | ya están en uso por ese proyecto |
| Proyecto nuevo | **siguiente hueco libre** | **siguiente hueco libre** | se anota en esta tabla **antes** de escribir código |

- Los puertos se declaran en `.env` / `application.yml`, **nunca** en el código.
- Cada proyecto usa **su** base y **su** volumen de Docker: compartir base entre dos proyectos es un accidente
  esperando a pasar.
- Si un puerto está ocupado, se cambia **el del proyecto**, no se mata el proceso del otro.
