# Servicio `identidad`

Primer microservicio de Ruta Luvianos. Estado actual: **dominio implementado y aprobado**.

## Qué hay

```
src/main/java/mx/rutaluvianos/identidad/
├── domain/          ← Java puro: Usuario, objetos de valor, estados, eventos, excepciones
└── application/port/ ← 6 interfaces: RepositorioUsuarios, ServicioHash, EnviadorCodigo,
                        Reloj, GeneradorId, PublicadorEventos
```

- **123 pruebas** JUnit 5 del dominio: `./scripts/test-identidad.sh` (desde la raíz del repo).
- Sin Spring, sin JPA, sin HTTP: el dominio no conoce la base de datos.

## Documentos de referencia

| Documento | Contenido |
|---|---|
| `docs/39` | Tabla `usuario` y tablas compañeras |
| `docs/50` | Modelo de dominio (firmas, invariantes, eventos) |
| `docs/43` · `docs/44` · `docs/47` | Acciones, perfiles, jerarquía y acceso |
| `docs/casos/01-identidad-usuario.md` | Casos de prueba |
| `docs/53` | Lista que usa el agente revisor |

## Siguiente paso

Capa de **aplicación**: casos de uso `RegistrarUsuario`, `VerificarCorreo`, `ConfirmarTelefono`,
`IniciarSesion` — implementando los puertos.
