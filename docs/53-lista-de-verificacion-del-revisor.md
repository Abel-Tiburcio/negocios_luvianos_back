# 53 — Lista de verificación del agente revisor (código)

> Uso: el **agente revisor** aplica esta lista a lo que escribió el **agente desarrollador**. Si algo falla,
> el trabajo **no se acepta** y regresa con los hallazgos numerados.
>
> No se revisa "a ojo" ni por gusto: se revisa contra los documentos.

---

## 1. Puertas duras (si falla una, se rechaza sin discutir)

| # | Verificación | Cómo se comprueba |
|---|---|---|
| 1 | **Cero imports prohibidos** en `domain/` | `grep -rn "org.springframework\|jakarta.persistence\|java.sql\|java.net.http" services/*/src/main/java/**/domain \|\| echo OK` |
| 2 | **Compila** con `-Xlint:all` sin errores | `./scripts/test-identidad.sh` |
| 3 | **Las pruebas pasan** (todas) | La salida del script |
| 4 | Las pruebas **de verdad prueban** (tienen asserts y fallarían si se rompe la regla) | Leer cada prueba: ¿qué rompe para que falle? |
| 5 | **No hay setters públicos** ni campos mutables expuestos | Inspección de la clase |
| 6 | Objetos de valor **inmutables** y **validan en el constructor** | `record` o `final class` con campos `final` |
| 7 | **No se inventaron campos ni métodos** que no estén en `docs/50` o `docs/39` | Comparar contra los documentos |
| 8 | **Ningún precio/umbral** escrito en el código | Buscar números como 1500, 5000, 15000, 300, 800 |

## 2. Reglas de negocio (contra `docs/39` §3 y §5 y `docs/50` §3.3)

| # | Regla | Qué debe verse en el código |
|---|---|---|
| 9 | Un usuario **no existe** sin correo, teléfono y nombre válidos | El constructor/factory recibe los objetos de valor, no `String` sueltos |
| 10 | `ACTIVO` exige **correo y teléfono verificados** | `activar()` valida las dos fechas antes de cambiar estado |
| 11 | `BAJA` es **terminal** | Cualquier transición desde `BAJA` lanza excepción |
| 12 | **No se cambia correo ni teléfono sin verificar el nuevo** | `solicitarCambioCorreo` + `confirmarCambioCorreo` separados |
| 13 | `BLOQUEADO` **no** inicia sesión | `puedeIniciarSesion()` devuelve false y hay prueba |
| 14 | `darDeBaja` **anonimiza** nombre y teléfono | La prueba comprueba que el nombre ya no es el original |
| 15 | El monto comprado **nunca disminuye** | `registrarPedidoEntregado` solo suma; sin resta |
| 16 | El nivel se calcula **por regla**, no se edita a mano | No hay `setNivel(...)` |
| 17 | La contraseña **no se guarda en claro** | Solo hay un campo de hash; `Contrasena` solo valida |
| 18 | Categoría restringida exige fecha de nacimiento y edad | `puedeComprarCategoriaRestringida` cubre ambos casos |

## 3. Calidad (no bloquea, pero se reporta)

| # | Revisión |
|---|---|
| 19 | Nombres en español y con significado de negocio (`suspender`, no `setEstado`) |
| 20 | Métodos cortos (≤ 25 líneas) y sin duplicación evidente |
| 21 | Excepciones específicas, no `RuntimeException` genérica |
| 22 | Mensajes al usuario en español, claros y sin datos internos |
| 23 | Eventos emitidos **solo** cuando corresponde (1 por transición, no en cada llamada) |
| 24 | Pruebas con nombres que explican la regla (`no_activa_si_falta_telefono_verificado`) |
| 25 | Sin código muerto ni `System.out.println` |

## 4. Formato del veredicto (lo que el revisor entrega)

```
VEREDICTO: APROBADO | CAMBIOS NECESARIOS | RECHAZADO

PUERTAS DURAS:  x/8 cumplidas   (lista de las que fallan)
REGLAS:         x/10 cumplidas  (lista de las que fallan)
CALIDAD:        x/7              (observaciones)

HALLAZGOS (numerados, con archivo:línea y qué hacer):
 1. [H-01] domain/Usuario.java:88 — activar() no valida telefonoVerificadoEn; agregar la condición y su prueba.
 2. ...

PRUEBAS: <n> ejecutadas, <n> fallidas, cobertura de las reglas 9-18 verificada.
```

**Regla del proyecto:** el código **no se da por bueno** hasta que el revisor devuelve `APROBADO`. Si el
desarrollador y el revisor no se ponen de acuerdo, **decide el dueño**.

**Estado: ✅ listo para usarse en cada revisión.**
