# Cómo usar los prompts

| Archivo | Para qué | A quién se le da |
|---|---|---|
| **`PARA-PASAR-A-OTRO-PROYECTO.md`** | **TODO en uno** (prompt + referencia de arquitectura + Flutter + checklist). Es el que se copia y se pega | Al agente del otro proyecto, tal cual |
| `01-prompt-arquitectura-servicio-java.txt` | Dejar un **servicio backend** (Java/Spring) con la misma arquitectura y carpetas | Al agente que trabajará en el otro proyecto (o a mí, en una sesión de ese proyecto) |
| `02-prompt-arquitectura-app-flutter.txt` | Aplicar la misma idea a la **app Flutter** (dominio sin Flutter, datos, ui) | Al agente de la app |

## Antes de pegarlo

1. **Reemplaza lo que está entre `⟨ ⟩`**: nombre del proyecto, ruta del proyecto de referencia, y la decisión
   de sistema (microservicios o monolito modular).
2. **Pega también el árbol de carpetas** de la sección 15 del documento (`docs/68`): el prompt lo pide en
   ⟨pegar aquí el árbol⟩ y los agentes siguen mucho mejor un árbol literal.
3. Si el proyecto destino **no es Java**, usa la variante Flutter y cambia lo que no aplique: la regla
   (el dominio no conoce la interfaz ni la base) es la misma.

## Después de pegarlo

- El agente debe empezar por un **diagnóstico con `archivo:línea`**, no moviendo archivos.
- No le des visto bueno al diagnóstico hasta que las cifras sean reales (pídele los comandos y córrelos tú).
- Para revisar su trabajo, usa la checklist de la sección 20 de `docs/68`.
