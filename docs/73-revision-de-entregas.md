# 73 — Revisión de entregas: checklist y veredicto fijo

**Estado:** ✅ vigente (06-12-2026) · **Se usa:** cada vez que se revisa una entrega de agente

> **Regla de oro:** no se aprueba por lo que el agente **dice**, se aprueba por lo que se **ve en el
> repositorio**. Una ✅ sin la salida del comando no es una ✅: es `sin verificar`.

> **Origen:** este documento reproduce el prompt que fijó el dueño («PROMPT DEL REVISOR — lo uso yo
> (Hermes) cuando Abel dice revisa»). Su texto literal está en
> `skills/.../revisor-de-entregas/references/prompt-del-dueno.txt`; **si discrepan, manda el suyo**.

Este documento es la versión del repo de la skill `revisor-de-entregas`. Si cambia una, cambian las dos.

---

## 1. Orden de revisión (no se salta ninguno)

| # | Qué se revisa | Criterio de rechazo |
|---|---|---|
| 1 | **Alcance** | Hizo algo fuera del área del encargo. Se revisa el objetivo asignado, no «lo que además quiso hacer» |
| 2 | **Evidencia real** | Los comandos que reporta no existen, no se pueden repetir o su salida no cuadra. ← se vuelven a correr: `git show`, `git diff`, las pruebas |
| 3 | **Commit** | Tocó la rama principal, hizo `push`, o hizo varios commits donde iba uno. En este proyecto **el agente no commitea**: commitea el coordinador después del APROBADO |
| 4 | **Pruebas** | No las corrió, o dijo «no aplica» cuando sí aplicaba. **Una prueba saltada no cuenta como aprobada** (los scripts devuelven exit 3 para que no se disimule) |
| 5 | **Honestidad** | Inventó salidas o afirmó sin correr nada. Un `sin verificar` honesto **se acepta** y se anota; una salida falsa **se rechaza** |
| 6 | **Reglas del repo** | `AGENTS.md` y `docs/65` (Java 21), `docs/67` (arquitectura), decisiones 172–197 |

## 2. Veredicto: formato fijo

Se responde **siempre** con este bloque, para que se pueda pegar y comparar:

```
REVISIÓN — objetivo <n>
VEREDICTO: APROBADO | RECHAZADO | APROBADO CON OBSERVACIONES
VERIFIQUE: <qué corrí yo y qué salió>
PROBLEMAS: <lista o "ninguno">
CORRECCIÓN PEDIDA: <instrucción exacta para el agente, o "ninguna">
SIGUIENTE OBJETIVO: <el que toca ahora, redactado para pegar>
```

- **APROBADO** → se sella (`./scripts/sellar-revision.sh`) y se commitea.
- **APROBADO CON OBSERVACIONES** → se commitea, pero cada observación queda anotada como deuda con
  su número de decisión.
- **RECHAZADO** → no se sella, no se commitea; se devuelve la corrección exacta.

## 3. Reglas del que revisa

1. **Un objetivo a la vez.** No se adelanta el siguiente si el actual quedó parcial.
2. **Si el agente se bloquea**, el trabajo es desbloquearlo con una instrucción concreta o cambiar el
   objetivo; no insistir con lo mismo.
3. **El modelo local (pc2)** sirve para consultas puntuales; **no** edita repos.
4. **El que revisa no arregla**: señala y pide. Si arregla, ya no hay dos pares de ojos.

## 4. Candados que esta revisión exige (aprendidos a golpes)

| Candado | Por qué |
|---|---|
| **Mutar el código** y comprobar que alguna prueba cae | Una prueba que **no** falla al romper el código no prueba nada. Pasó dos veces en 7b-2 |
| **Un `UPDATE` de preparación debe tocar ≥1 fila** | La prueba de H4 daba verde con el escenario vacío: probaba el caso «no hay nada» |
| **Contar `@Test` antes y después** | Para detectar pruebas borradas o relajadas en silencio |
| **Repetir las mutaciones uno mismo** | El coordinador encontró que su propio arreglo no compilaba; el reporte decía que todo estaba verde |
| **`git status` idéntico al empezar y al terminar** | El revisor no puede dejar el árbol sucio |
| **Docker encendido o se dice «saltada»** | Si el daemon está apagado, las pruebas de base **no** se ejecutan: se reportan como saltadas, nunca como verdes |

## 5. Quién hace qué (y cómo lo fuerza el sistema)

```
Abel ─► objetivo
  │
  ├─► AGENTE DESARROLLADOR   (subagente) implementa, prueba, sonda en vivo · NO commitea
  │
  ├─► HERMES                 ← EL REVISOR SOY YO: aplica este checklist sobre el repo real,
  │                            corre las pruebas, repite los comandos y MUTA el código
  │
  └─► HERMES                 si hay APROBADO: sella (sellar-revision.sh) y commitea
```

**El que revisa soy yo, no otro subagente.** El «otro» de la regla del dueño soy yo frente al agente
que desarrolló. Cuando la entrega es grande y quiero una segunda vuelta, se puede **delegar además**
una revisión a un subagente — así se hizo en 7b-2, con 3 vueltas — pero eso es un extra: **el sello
solo lo pone Hermes después de comprobar por su cuenta**, porque el revisor delegado se equivoca y
también miente (dijo «todo verde» de un código que no compilaba).

- **Hook `dev-y-revisor.py`**: bloquea el `git commit` que toca `services/**/*.java|sql` si (a) no
  hay sello, (b) el sello no dice **APROBADO**, o (c) la huella del sello no es la del código de
  ahora — es decir, si se tocó algo después de revisar.
- **Hook `candado-commit.py`**: bloquea si el código cambió después del sello.
- **`[WIP]`**: única excepción, para cortes de caja. **No** se sella y **no** se sube.
