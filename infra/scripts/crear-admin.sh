#!/usr/bin/env bash
# crear-admin.sh — crea al PRIMER admin de Ruta Luvianos. Se corre UNA sola vez, EN EL SERVIDOR.
#
# Decisiones 135 y 259; docs/52 §1 y §2; docs/83 cambio A (casos A1 a A11).
#
# Qué hace: es una envoltura fina del comando `crear-admin` que vive dentro del servicio `identidad`
# (así reutiliza el hash de contraseñas, las reglas del usuario, la auditoría y la misma base). El
# comando pregunta correo, nombre, apellidos y teléfono, crea la cuenta ACTIVA con rol admin y
# muestra una contraseña temporal UNA sola vez. Se NIEGA si ya existe un admin o si el correo ya
# pertenece a cualquier cuenta. No hay ninguna ruta HTTP que cree admins.
#
# Uso:    ENTORNO=produccion ./infra/scripts/crear-admin.sh
#
# Configuración (variables de entorno, o un archivo .env en la raíz del repo, o IDENTIDAD_ENV_FILE):
#   obligatorias   ENTORNO (desarrollo|qa|produccion), IDENTIDAD_DB_URL, IDENTIDAD_DB_USUARIO,
#                  IDENTIDAD_DB_CONTRASENA, IDENTIDAD_SEGUNDO_PASO_CLAVE y la clave del JWT
#                  (IDENTIDAD_JWT_CLAVE_PRIVADA_RUTA o IDENTIDAD_JWT_CLAVE_PRIVADA): el servicio las
#                  necesita para arrancar aunque este comando no firme nada.
#   opcionales     IDENTIDAD_JAR        ruta del .jar del servicio (por defecto el más nuevo de
#                                       services/identidad/target/)
#                  IDENTIDAD_CLASSPATH  alternativa al jar, para desarrollo y pruebas
#                  IDENTIDAD_JAVA       ejecutable de java (por defecto `java`)
#
# Qué NO hace, a propósito:
#   * No recibe datos ni contraseñas por argumentos ni por variables: lo que se pasa en la línea de
#     comandos se ve en `ps` y queda en el historial. Los datos se teclean cuando el comando los pide.
#   * La contraseña temporal NO pasa por este script: la genera el servicio y la muestra directo en
#     la terminal. Aquí nunca se lee, se guarda ni se escribe.
#   * No usa valores por defecto para la base: si falta la configuración, falla con un mensaje claro
#     antes de arrancar nada, y no crea nada a medias.
#
# Códigos de salida:  0 creado · 1 lo negó una regla (ya hay admin, correo en uso) · 2 uso o
# configuración incorrectos (o sin confirmar) · 3 fallo técnico · 4 el servicio no pudo arrancar.
set -euo pipefail
umask 077

SALIDA_USO=2
RAIZ="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
MARCADOR_DE_EJEMPLO="cambiar_en_produccion"

error() { printf 'crear-admin: %s\n' "$*" >&2; }
fallar() { error "$*"; exit "$SALIDA_USO"; }

permitir_sin_terminal=false
for argumento in "$@"; do
  case "$argumento" in
    --ayuda|-h)
      sed -n '2,/^set -euo/p' "${BASH_SOURCE[0]}" | sed '$d' | sed 's/^# \{0,1\}//'
      exit 0 ;;
    --permitir-sin-terminal)
      # Solo para pruebas automáticas: sin terminal, la contraseña saldría a un archivo o registro.
      permitir_sin_terminal=true ;;
    *)
      # No se repite el argumento: si alguien pasó una contraseña por aquí, no debe salir otra vez en pantalla.
      fallar "no recibe argumentos: los datos se teclean cuando el comando los pide (lo que va en la línea de comandos se ve en \`ps\` y queda en el historial). Usa --ayuda." ;;
  esac
done

# --- Configuración: archivo .env (si existe) y después lo que ya haya en el entorno ------------------
archivo_env="${IDENTIDAD_ENV_FILE:-$RAIZ/.env}"
if [ -f "$archivo_env" ]; then
  # H-06: un .env donde grupo u otros pueden escribir permite cambiar la configuración (claves, base) a otro usuario.
  permisos_env="$(stat -c '%a' "$archivo_env" 2>/dev/null || stat -f '%Lp' "$archivo_env" 2>/dev/null || echo 000)"
  if [ $(( 8#$permisos_env & 8#022 )) -ne 0 ]; then
    fallar "el archivo $archivo_env es de escritura para el grupo u otros (permisos $permisos_env). Corrígelo con «chmod 600 $archivo_env». No se creó nada."
  fi
  # El .env es del operador y se carga tal cual; lo que ya venga en el entorno gana sobre el archivo.
  while IFS= read -r linea || [ -n "$linea" ]; do
    case "$linea" in ''|'#'*) continue ;; esac
    clave="${linea%%=*}"
    case "$clave" in *[!A-Za-z0-9_]*|'') continue ;; esac
    if [ -z "${!clave+x}" ]; then
      valor="${linea#*=}"
      export "$clave=$valor"
    fi
  done < "$archivo_env"
fi

# --- A10: sin configuración, falla claro y antes de arrancar nada ------------------------------------
faltan=()
for variable in ENTORNO IDENTIDAD_DB_URL IDENTIDAD_DB_USUARIO IDENTIDAD_DB_CONTRASENA; do
  [ -n "${!variable:-}" ] || faltan+=("$variable")
done
if [ "${IDENTIDAD_SEGUNDO_PASO_HABILITADO:-true}" != "false" ] && [ -z "${IDENTIDAD_SEGUNDO_PASO_CLAVE:-}" ]; then
  faltan+=("IDENTIDAD_SEGUNDO_PASO_CLAVE")
fi
if [ -z "${IDENTIDAD_JWT_CLAVE_PRIVADA_RUTA:-}" ] && [ -z "${IDENTIDAD_JWT_CLAVE_PRIVADA:-}" ]; then
  faltan+=("IDENTIDAD_JWT_CLAVE_PRIVADA_RUTA (o IDENTIDAD_JWT_CLAVE_PRIVADA)")
fi
if [ "${#faltan[@]}" -gt 0 ]; then
  error "falta configuración: ${faltan[*]}"
  error "defínela en el entorno o en $archivo_env (modelo: .env.example). No se creó nada."
  exit "$SALIDA_USO"
fi

case "$ENTORNO" in
  desarrollo|qa|produccion) ;;
  *) fallar "ENTORNO debe ser desarrollo, qa o produccion (hoy: «$ENTORNO»). No se creó nada." ;;
esac
case "$IDENTIDAD_DB_URL" in
  jdbc:postgresql://*) ;;
  *) fallar "IDENTIDAD_DB_URL debe empezar con jdbc:postgresql:// . No se creó nada." ;;
esac

# En producción, un valor de ejemplo sin cambiar es un secreto sin definir.
if [ "$ENTORNO" = "produccion" ]; then
  sin_cambiar=()
  for variable in IDENTIDAD_DB_CONTRASENA IDENTIDAD_SEGUNDO_PASO_CLAVE IDENTIDAD_JWT_CLAVE_PRIVADA_RUTA IDENTIDAD_JWT_CLAVE_PRIVADA; do
    [ "${!variable:-}" = "$MARCADOR_DE_EJEMPLO" ] && sin_cambiar+=("$variable")
  done
  if [ "${#sin_cambiar[@]}" -gt 0 ]; then
    fallar "con ENTORNO=produccion, estas variables siguen con el valor de ejemplo «$MARCADOR_DE_EJEMPLO»: ${sin_cambiar[*]}. No se creó nada."
  fi
fi

# --- Cómo se arranca el servicio ---------------------------------------------------------------------
java_cmd="${IDENTIDAD_JAVA:-java}"
command -v "$java_cmd" >/dev/null 2>&1 || fallar "no encuentro Java 21 («$java_cmd»). Instálalo o define IDENTIDAD_JAVA."

argumentos_java=()
if [ -n "${IDENTIDAD_CLASSPATH:-}" ]; then
  argumentos_java=(-cp "$IDENTIDAD_CLASSPATH" mx.rutaluvianos.identidad.AplicacionIdentidad)
else
  jar="${IDENTIDAD_JAR:-}"
  if [ -z "$jar" ]; then
    # El .jar ejecutable más nuevo de target/ (sin el .original que deja el empaquetado).
    jar="$(ls -t "$RAIZ"/services/identidad/target/identidad-*.jar 2>/dev/null | grep -v '\.original$' | head -n 1 || true)"
  fi
  [ -n "$jar" ] && [ -f "$jar" ] || fallar "no encuentro el .jar del servicio. Constrúyelo con «cd services/identidad && /opt/maven/bin/mvn -B package -DskipTests» o define IDENTIDAD_JAR."
  argumentos_java=(-jar "$jar")
fi

# El entorno viaja como argumento (no es secreto): el comando NO lo lee de variables de entorno, así un
# RUTALUVIANOS_ENTORNO suelto no puede hacerse pasar por «desarrollo» en un servidor de producción.
opciones=("--rutaluvianos.comando=crear-admin" "--rutaluvianos.entorno=$ENTORNO")
if [ "$permitir_sin_terminal" = true ]; then
  opciones+=("--rutaluvianos.comando-permitir-sin-terminal=true")
fi

# `exec`: el comando reemplaza a este script, así la terminal es directamente la suya y el código de
# salida es el suyo. Los únicos argumentos son fijos: nada de datos ni de contraseñas.
# Los -D fijan UTF-8 en la salida aunque el servidor tenga otra configuración regional (si no, los acentos salen como «?»).
exec "$java_cmd" -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 "${argumentos_java[@]}" "${opciones[@]}"
