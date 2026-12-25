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
- Flujo de ramas (`docs/89`): una rama por punto de desarrollo, que sale de `release` y lleva su documentación y sus pruebas; `release` → `dev` → `main`. Sin commits directos en `main`, `dev` ni `release`.
- Pruebas: **sí** se escriben las que exige `AGENTS.md` (decisión 242); no se escriben pruebas extra que nadie pidió.

Estado actual (21-12-2026): existe el servicio **`identidad`** (registro, sesiones con JWT RS256, roles, segundo paso del personal de plataforma y comando `crear-admin`; API 1.9.0, con invitaciones de empleados, cambio y recuperación de contraseña y límite de tasa).
Del servicio **`catalogo`** (aprobado, `docs/84`) existen los pasos 1 a 7: esqueleto, tokens, aislamiento por negocio (RLS), auditoría, categorías con atributos, el negocio (alta, revisión, aprobación), productos con artículos, stock y límites del plan, fotos del producto (WebP en 3 tamaños) búsqueda pública de productos y reservas de stock (rutas internas para servicios, con caducidad).
Lo demás (fotos, búsqueda, reservas, pedidos, front) **no existe**: ningún servicio nuevo se empieza sin su documento
aprobado (decisión 99). Qué hay y qué sigue: `docs/72` y `docs/74`.
