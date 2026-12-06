# Casos de prueba — Identidad / Usuario

> Funcionalidad: registro, login, sesiones, código de acceso, roles y permisos.
> Base: [40](../40-estructura-del-proyecto-y-pruebas.md) §3.3 · [39](../39-diseno-bd-identidad-usuario.md) · [43](../43-especificacion-usuarios-roles-acciones.md).
> **Regla:** un caso que falla bloquea la entrega de esta funcionalidad.

## Resumen

| ID | Caso | Tipo | Prioridad | Obligatoria |
|---|---|---|---|---|
| CP-IDENT-001 | Correo repetido no crea segunda cuenta | dominio + integración | Alta | No |
| CP-IDENT-002 | Correo con mayúsculas no duplica | dominio | Alta | No |
| CP-IDENT-003 | Contraseña menor a 10 caracteres se rechaza | dominio | Alta | No |
| CP-IDENT-004 | El código de login caduca a los 10 minutos | dominio + integración | Alta | No |
| CP-IDENT-005 | El código no se puede usar dos veces | integración | Alta | No |
| CP-IDENT-006 | 5 intentos fallidos bloquean 15 minutos | aplicación | Alta | No |
| CP-IDENT-007 | Cambiar contraseña cierra todas las sesiones | aplicación | Alta | No |
| CP-IDENT-008 | Registro sin teléfono no crea cuenta | dominio | Alta | No |
| CP-IDENT-009 | Teléfono repetido no permite dos cuentas activas | integración | Alta | No |
| CP-IDENT-010 | Registro sin apellidos se rechaza | dominio | Alta | No |
| CP-IDENT-011 | Un usuario es cliente y dueño sin duplicar cuenta | dominio | Alta | No |
| CP-IDENT-012 | Rol de negocio no puede tener `dinero.ver` (techo) | dominio | Alta | **Sí** |
| CP-IDENT-013 | Empleado del negocio A no ve usuarios del negocio B | RLS + integración | Alta | **Sí** |
| CP-IDENT-014 | No existe endpoint público para crear admin | seguridad | Alta | Sí |
| CP-IDENT-015 | Ninguna respuesta de API devuelve el hash | seguridad | Alta | Sí |
| CP-IDENT-016 | Categoría restringida sin fecha de nacimiento se bloquea | dominio | Alta | No |

---

### CP-IDENT-001 — Correo repetido no crea segunda cuenta
- **Tipo:** dominio + integración · **Prioridad:** Alta
- **Dado:** existe `maria@correo.com` activo
- **Cuando:** alguien se registra con `maria@correo.com`
- **Entonces:** el sistema responde con el mensaje genérico *"si ese correo está registrado, te enviamos un mensaje"* y **no** crea la cuenta
- **Valida:** V1

### CP-IDENT-002 — Correo con mayúsculas no duplica
- **Tipo:** dominio · **Prioridad:** Alta
- **Dado:** existe `maria@correo.com`
- **Cuando:** se registra `Maria@Correo.COM`
- **Entonces:** se trata como el mismo correo y **no** se crea una cuenta nueva
- **Valida:** V2

### CP-IDENT-003 — Contraseña corta se rechaza
- **Tipo:** dominio · **Prioridad:** Alta
- **Dado:** un registro nuevo
- **Cuando:** se envía contraseña de 8 caracteres
- **Entonces:** se rechaza con el motivo *"mínimo 10 caracteres"* y no se crea la cuenta
- **Valida:** V3

### CP-IDENT-004 — El código de login caduca a los 10 minutos
- **Tipo:** dominio + integración · **Prioridad:** Alta
- **Dado:** un usuario ACTIVO que pidió código por correo
- **Cuando:** usa el código a los 11 minutos
- **Entonces:** respuesta 401, no inicia sesión, y puede pedir uno nuevo
- **Valida:** V5

### CP-IDENT-005 — El código no se usa dos veces
- **Tipo:** integración · **Prioridad:** Alta
- **Dado:** un código ya utilizado para entrar
- **Cuando:** se intenta usar otra vez
- **Entonces:** se rechaza y queda registrado el intento en auditoría
- **Valida:** V5

### CP-IDENT-006 — Bloqueo progresivo
- **Tipo:** aplicación · **Prioridad:** Alta
- **Dado:** un usuario con contraseña incorrecta
- **Cuando:** falla 5 veces seguidas
- **Entonces:** queda bloqueado 15 minutos; al llegar a 10 fallos, 1 hora + captcha
- **Valida:** V6 (decisión 105)

### CP-IDENT-007 — Cambiar contraseña cierra sesiones
- **Tipo:** aplicación · **Prioridad:** Alta
- **Dado:** el usuario con sesión abierta en 3 dispositivos
- **Cuando:** cambia su contraseña
- **Entonces:** las 3 sesiones se cierran y se avisa por correo
- **Valida:** V7

### CP-IDENT-008 — Sin teléfono no hay cuenta
- **Tipo:** dominio · **Prioridad:** Alta
- **Dado:** un registro
- **Cuando:** se envía sin teléfono
- **Entonces:** se rechaza (*"el teléfono es obligatorio"*) y no se crea la cuenta
- **Valida:** V12 (decisión 100)

### CP-IDENT-009 — Un teléfono, una cuenta
- **Tipo:** integración · **Prioridad:** Alta
- **Dado:** existe una cuenta activa con `+527891234567`
- **Cuando:** otro registro usa ese teléfono
- **Entonces:** se rechaza; la restricción única de base lo impide
- **Valida:** decisión 100

### CP-IDENT-010 — Sin apellidos no hay cuenta
- **Tipo:** dominio · **Prioridad:** Alta
- **Dado:** un registro
- **Cuando:** se envía solo el nombre (o solo espacios / números)
- **Entonces:** se rechaza
- **Valida:** V16 (decisión 107)

### CP-IDENT-011 — Cliente y dueño, misma cuenta
- **Tipo:** dominio · **Prioridad:** Alta
- **Dado:** un usuario `cliente` que pulsa "Quiero vender" y es aprobado
- **Cuando:** entra a la app
- **Entonces:** ve el selector con **Comprar** y **Mi negocio**, con **una sola** cuenta y una sola contraseña
- **Valida:** V9 (decisión 103)

### CP-IDENT-012 — El rol de negocio no puede tocar dinero de plataforma ⚠️
- **Tipo:** dominio · **Prioridad:** Alta · **Obligatoria: sí**
- **Dado:** el dueño de un negocio creando un perfil propio
- **Cuando:** intenta marcar `reporte.dinero` de plataforma o cualquier `plataforma.*`
- **Entonces:** la acción aparece **en gris** y la API responde 403 con *"fuera de tu alcance"*
- **Valida:** V10 (decisión 52, doc 44 §7 regla 1)

### CP-IDENT-013 — Aislamiento entre negocios ⚠️
- **Tipo:** RLS + integración · **Prioridad:** Alta · **Obligatoria: sí**
- **Dado:** dos negocios, A y B, cada uno con empleados
- **Cuando:** un empleado de A consulta la lista de personal
- **Entonces:** solo ve los usuarios del negocio A; ningún dato de B
- **Valida:** V11 (doc 27 §4)

### CP-IDENT-014 — No hay alta pública de admin
- **Tipo:** seguridad · **Prioridad:** Alta · **Obligatoria: sí**
- **Dado:** cualquier usuario sin sesión
- **Cuando:** intenta llamar al endpoint de creación de admin
- **Entonces:** 404/403; el admin **solo** se crea desde el panel con 2 pasos
- **Valida:** V13

### CP-IDENT-015 — El hash nunca sale
- **Tipo:** seguridad · **Prioridad:** Alta · **Obligatoria: sí**
- **Dado:** el perfil de un usuario
- **Cuando:** se consulta `GET /yo` o cualquier respuesta que incluya al usuario
- **Entonces:** no aparece `contrasena_hash` ni el token de sesión en claro
- **Valida:** V14

### CP-IDENT-016 — Categoría restringida exige edad
- **Tipo:** dominio · **Prioridad:** Alta
- **Dado:** un cliente sin fecha de nacimiento
- **Cuando:** intenta comprar un producto de categoría restringida
- **Entonces:** se pide la fecha; si es menor de edad, se bloquea **la compra** (no la cuenta)
- **Valida:** V15 (decisión 101)
