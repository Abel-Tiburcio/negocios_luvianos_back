# CLAUDE.md

Lee y sigue **`AGENTS.md`** en la raíz del repositorio: contiene las reglas obligatorias,
convenciones y la definición de "terminado" para este proyecto.

Resumen mínimo (el detalle está en `AGENTS.md`):

- Documentación en `docs/` manda sobre el código. Léela antes de tocar un módulo.
- No inventar requisitos: lo que no está documentado se pregunta.
- Aislamiento por negocio (`negocio_id` + RLS) en toda consulta.
- Dinero en `DECIMAL`; operaciones sensibles con auditoría; nada de datos sensibles en logs.
- Dominio Java puro: sin dependencias de Spring/JPA/HTTP.
- Commits pequeños por objetivo, en español, explicando el "por qué".
- No `git push`, no reinicios de servicios, no producción sin autorización explícita.
- No escribir pruebas automatizadas salvo que el dueño lo pida.

Estado actual: **fase de documentación**. No existe código; no se debe inicializar el
proyecto sin aprobación de `docs/14-decisiones-pendientes.md`.
