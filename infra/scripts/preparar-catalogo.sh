#!/usr/bin/env bash
# preparar-catalogo.sh — crea (o actualiza) el USUARIO DE BASE DE DATOS con el que corre `catalogo`.
#
# Docs/84 §9 paso 1 y AGENTS.md regla 4: el aislamiento entre negocios (RLS) solo protege si la aplicación NO se
# conecta con un superusuario, ni con un usuario con BYPASSRLS, ni con el dueño de las tablas. Este script deja
# listo ese usuario: LOGIN, sin superusuario, sin BYPASSRLS, sin crear bases ni roles, y miembro del grupo
# `catalogo_aplicacion` (que la migración V1 crea y al que le da los privilegios mínimos).
#
# Cuándo: una vez por base, ANTES de arrancar `catalogo` (puede correrse otra vez: es idempotente y también
# sirve para cambiar la contraseña). Las migraciones las corre OTRO usuario, el dueño de las tablas.
#
# Uso:    ENTORNO=desarrollo CATALOGO_APP_CONTRASENA='...' ./infra/scripts/preparar-catalogo.sh
#
# Configuración (variables de entorno):
#   obligatorias  ENTORNO                   desarrollo | qa | produccion (exactamente así, en minúsculas; sin valor por
#                                           defecto: un entorno mal escrito no se toma por «desarrollo»)
#                 CATALOGO_APP_CONTRASENA   contraseña del usuario de la aplicación. NUNCA va en el repositorio ni en
#                                           la línea de comandos de este script: se lee del entorno y pasa por la
#                                           entrada estándar de psql (no aparece en `ps`). Mínimo 12 caracteres; la
#                                           de ejemplo (cambiar_en_produccion) solo se acepta en desarrollo.
#                                           Además, antes de mandarla se apagan en la sesión los registros de
#                                           sentencias del servidor, para que no quede escrita en los logs de PostgreSQL.
#   opcionales    CATALOGO_DB_USUARIO       nombre del usuario (por defecto catalogo_app)
#                 CATALOGO_PG_CONTENEDOR    contenedor de PostgreSQL (por defecto rutaluvianos-postgres, el de infra/)
#                 CATALOGO_PG_ADMIN         superusuario con el que se prepara (por defecto rutaluvianos)
#                 CATALOGO_PG_BASE          base de datos (por defecto rutaluvianos)
#
# Códigos de salida:  0 listo · 2 uso o configuración incorrectos · 3 fallo al hablar con la base.
set -euo pipefail
umask 077

MARCADOR_DE_EJEMPLO="cambiar_en_produccion"
LARGO_MINIMO_DE_CONTRASENA=12
USUARIO="${CATALOGO_DB_USUARIO:-catalogo_app}"
CONTENEDOR="${CATALOGO_PG_CONTENEDOR:-rutaluvianos-postgres}"
ADMIN="${CATALOGO_PG_ADMIN:-rutaluvianos}"
BASE="${CATALOGO_PG_BASE:-rutaluvianos}"

fallar() { echo "ERROR: $1" >&2; exit "${2:-2}"; }

# Sin ENTORNO no hay valor por defecto: un servidor de producción con la variable mal escrita no puede pasar por
# «desarrollo» (misma regla que infra/scripts/crear-admin.sh).
case "${ENTORNO:-}" in
  desarrollo|qa|produccion) ;;
  *) fallar "ENTORNO debe ser desarrollo, qa o produccion (hoy: «${ENTORNO:-}»). No se tocó nada." ;;
esac
[ -n "${CATALOGO_APP_CONTRASENA:-}" ] || fallar "falta CATALOGO_APP_CONTRASENA (la contraseña del usuario de la aplicación)"
if [ "$CATALOGO_APP_CONTRASENA" = "$MARCADOR_DE_EJEMPLO" ]; then
  [ "$ENTORNO" = "desarrollo" ] || fallar "con ENTORNO=$ENTORNO no se puede usar la contraseña de ejemplo ($MARCADOR_DE_EJEMPLO). No se tocó nada."
elif [ "${#CATALOGO_APP_CONTRASENA}" -lt "$LARGO_MINIMO_DE_CONTRASENA" ]; then
  fallar "la contraseña del usuario de la aplicación debe tener al menos $LARGO_MINIMO_DE_CONTRASENA caracteres. No se tocó nada."
fi
# El nombre se interpola como identificador de SQL: solo letras minúsculas, dígitos y guion bajo.
[[ "$USUARIO" =~ ^[a-z_][a-z0-9_]{0,62}$ ]] || fallar "CATALOGO_DB_USUARIO no es un nombre válido: $USUARIO"
case "$USUARIO" in
  postgres|rutaluvianos|catalogo_aplicacion) fallar "CATALOGO_DB_USUARIO no puede ser $USUARIO (debe ser un usuario propio de la aplicación)" ;;
esac
command -v docker >/dev/null 2>&1 || fallar "no encuentro docker" 3

# La contraseña llega al contenedor como variable de entorno (solo el NOMBRE va en la línea de comandos) y psql
# la lee con \set ... `printf`; el SQL va por la entrada estándar. %I y %L de format() escapan nombre y valor.
docker exec -i -e CATALOGO_APP_CONTRASENA "$CONTENEDOR" \
  psql -X -q -v ON_ERROR_STOP=1 -U "$ADMIN" -d "$BASE" -v "usuario=$USUARIO" <<'SQL' || fallar "no se pudo preparar el usuario en la base" 3
-- ANTES de que la contraseña viaje en cualquier sentencia: que PostgreSQL no la escriba en sus registros (con
-- log_statement=all o log_min_duration_statement=0 saldría en claro) ni en el de errores. Solo valen para esta sesión.
SET log_statement = 'none';
SET log_min_error_statement = 'panic';
SET log_min_duration_statement = -1;
SET log_duration = off;

\set clave `printf %s "$CATALOGO_APP_CONTRASENA"`

-- El grupo con los privilegios (la migración V1 lo vuelve a comprobar y le da los permisos).
SELECT 'CREATE ROLE catalogo_aplicacion NOLOGIN NOSUPERUSER NOBYPASSRLS NOCREATEDB NOCREATEROLE'
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'catalogo_aplicacion') \gexec

-- Si el usuario ya existía con más poder del que debe tener, se le quita, y se avisa en pantalla.
SELECT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'usuario' AND (rolsuper OR rolbypassrls)) AS era_poderoso \gset
\if :era_poderoso
\warn ADVERTENCIA: el usuario ya existia como SUPERUSER o con BYPASSRLS: se le quitan esos privilegios (la aplicacion no debe tenerlos).
\endif

-- El usuario con login: se crea si no existe y SIEMPRE se le fijan los atributos y la contraseña.
SELECT format('CREATE ROLE %I LOGIN', :'usuario')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'usuario') \gexec
SELECT format('ALTER ROLE %I WITH LOGIN NOSUPERUSER NOBYPASSRLS NOCREATEDB NOCREATEROLE PASSWORD %L', :'usuario', :'clave') \gexec
SELECT format('GRANT catalogo_aplicacion TO %I', :'usuario') \gexec
SQL

echo "Usuario de base de datos '$USUARIO' listo (LOGIN, sin superusuario, sin BYPASSRLS, miembro de catalogo_aplicacion)."
echo "Sigue: arrancar catalogo con CATALOGO_DB_USUARIO=$USUARIO y CATALOGO_DB_CONTRASENA (la misma contraseña)."
