#!/usr/bin/env bash
# Unique IPTV Player — compila, verifica y ENTREGA (APK de actualización + ZIP del proyecto).
#
# Está pensado para lanzarse DESACOPLADO del chat (setsid/nohup): si la conversación con
# opencode se corta, este script sigue solo hasta el final y deja el resultado en `entrega/`
# y en la carpeta de Descargas del móvil. Es idempotente: se puede relanzar tras corregir un error.
#
#   Estado:   cat entrega/ESTADO.txt      (RUNNING | OK | FAIL)
#   Registro: tail -n 60 entrega/build.log
set -uo pipefail

cd "$(dirname "$0")/.."
ROOT="$(pwd)"
VER="1.10.9"
CODE="26"
OUT="$ROOT/entrega"
STATUS="$OUT/ESTADO.txt"
LOG="$OUT/build.log"
APK_NAME="NebulaTV_${VER//./_}.apk"
ZIP_NAME="Unique_Iptv_Player_fuentes_${VER//./_}.zip"

mkdir -p "$OUT"
: > "$LOG"
exec >>"$LOG" 2>&1

stamp() { date '+%Y-%m-%d %H:%M:%S'; }
state() { printf '%s\n%s\n' "$1" "$(stamp) · $2" > "$STATUS"; echo "[$(stamp)] [$1] $2"; }
fail()  { state FAIL "$1"; command -v termux-wake-unlock >/dev/null 2>&1 && termux-wake-unlock; exit 1; }

echo $$ > "$OUT/build.pid"
rm -f "$OUT/FIN" "$OUT/$APK_NAME" "$OUT/$ZIP_NAME" "$OUT/verificacion.txt" "$OUT/ENTREGA.txt"
state RUNNING "Inicio (versión $VER, versionCode $CODE)"

# Evita que Android duerma el proceso en Termux mientras compila.
command -v termux-wake-lock >/dev/null 2>&1 && termux-wake-lock

# ───────── 1. Entorno ─────────
command -v java >/dev/null 2>&1 || fail "No hay Java (se necesita JDK 17)."
java -version 2>&1 | head -n 1
if [ -z "${ANDROID_HOME:-}" ] && [ -z "${ANDROID_SDK_ROOT:-}" ] && ! grep -q '^sdk.dir=' local.properties 2>/dev/null; then
  fail "Falta el SDK de Android (ANDROID_HOME o sdk.dir en local.properties)."
fi
grep -q "versionCode = $CODE" app/build.gradle.kts || fail "app/build.gradle.kts no tiene versionCode = $CODE."
grep -q "versionName = \"$VER\"" app/build.gradle.kts || fail "app/build.gradle.kts no tiene versionName = \"$VER\"."
chmod +x ./gradlew

# ───────── 1b. PUERTA DE CALIDAD: pruebas JVM (sin pasar, NO hay APK que entregar) ─────────
state RUNNING "Ejecutando pruebas JVM (testDebugUnitTest)…"
if ! ./gradlew testDebugUnitTest --no-daemon --console=plain; then
  fail "Las pruebas JVM fallaron: NO se entrega APK. Corrige y relanza (mira «FAILED» en entrega/build.log)."
fi
TESTS_SUMMARY="$(python3 - <<'PYT'
import glob, xml.etree.ElementTree as ET
t = f = e = s = 0
for x in glob.glob('app/build/test-results/testDebugUnitTest/*.xml'):
    r = ET.parse(x).getroot()
    t += int(r.get('tests', 0)); f += int(r.get('failures', 0)); e += int(r.get('errors', 0)); s += int(r.get('skipped', 0))
print(f"{t} pruebas, {f} fallos, {e} errores, {s} omitidas")
PYT
)"
echo "Pruebas JVM: $TESTS_SUMMARY"
case "$TESTS_SUMMARY" in
  "0 pruebas"*) fail "No se ejecutó ninguna prueba JVM: NO se entrega APK." ;;
  *" 0 fallos, 0 errores"*) ;;
  *) fail "Hay pruebas con fallos ($TESTS_SUMMARY): NO se entrega APK." ;;
esac

# ───────── 2. Compilación ─────────
state RUNNING "Compilando release (puede tardar varios minutos)…"
BUILT=release
if ! ./gradlew clean assembleRelease --no-daemon --console=plain; then
  echo "Release falló; se prueba debug (misma firma de depuración, actualiza igual)…"
  state RUNNING "Release falló; compilando debug…"
  BUILT=debug
  ./gradlew assembleDebug --no-daemon --console=plain || fail "La compilación falló. Revisa entrega/build.log (busca «e: » para errores de Kotlin)."
fi

APK_SRC="$(find "app/build/outputs/apk/$BUILT" -name '*.apk' 2>/dev/null | head -n 1)"
[ -n "$APK_SRC" ] || fail "No se encontró el APK en app/build/outputs/apk/$BUILT."
cp "$APK_SRC" "$OUT/$APK_NAME"

# Sin RELEASE_STORE_FILE, Gradle deja la release SIN FIRMAR (Android no la instala).
# Se firma con el debug.keystore que ya exista; nunca se genera uno nuevo.
SDK_SIGN="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$(sed -n 's/^sdk.dir=//p' local.properties 2>/dev/null | head -n 1)}}"
SIGNER="$(ls -d "$SDK_SIGN"/build-tools/* 2>/dev/null | sort -V | tail -n 1)/apksigner"
[ -x "$SIGNER" ] || SIGNER="$(command -v apksigner || true)"
[ -n "$SIGNER" ] || fail "No se encontró apksigner: no se puede comprobar que el APK esté firmado."
if ! "$SIGNER" verify "$OUT/$APK_NAME" >/dev/null 2>&1; then
  KS="$HOME/.android/debug.keystore"
  [ -f "$KS" ] || fail "El APK está sin firmar y no existe $KS. Usa el keystore de la versión instalada (RELEASE_STORE_FILE)."
  "$SIGNER" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android --ks-key-alias androiddebugkey "$OUT/$APK_NAME" \
    || fail "No se pudo firmar el APK."
  rm -f "$OUT/$APK_NAME.idsig"
  "$SIGNER" verify "$OUT/$APK_NAME" >/dev/null 2>&1 || fail "El APK sigue sin firma válida."
  echo "APK firmado con $KS"
fi
state RUNNING "APK generado ($BUILT): $APK_NAME"

# ───────── 3. Verificación (paquete, versión y firma) ─────────
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$(sed -n 's/^sdk.dir=//p' local.properties 2>/dev/null | head -n 1)}}"
BT="$(ls -d "$SDK"/build-tools/* 2>/dev/null | sort -V | tail -n 1)"
{
  echo "APK: $APK_NAME ($BUILT) — $(du -h "$OUT/$APK_NAME" | cut -f1)"
  echo "SHA-256 del APK: $(sha256sum "$OUT/$APK_NAME" | cut -d' ' -f1)"
  echo "Pruebas JVM: $TESTS_SUMMARY"
  if [ -x "$BT/aapt" ]; then "$BT/aapt" dump badging "$OUT/$APK_NAME" | grep -E "^package:|application-label:" ; fi
  if [ -x "$BT/apksigner" ]; then "$BT/apksigner" verify --print-certs "$OUT/$APK_NAME" 2>&1 | head -n 6; fi
} > "$OUT/verificacion.txt" 2>&1
cat "$OUT/verificacion.txt"
if [ -x "$BT/aapt" ]; then
  "$BT/aapt" dump badging "$OUT/$APK_NAME" | grep -q "name='com.jyan.nebulatv'.*versionCode='$CODE'.*versionName='$VER'" \
    || fail "El APK no es com.jyan.nebulatv $VER ($CODE). Mira entrega/verificacion.txt."
fi

# La actualización solo conserva las credenciales si la firma es la MISMA que la de la versión anterior.
OLD_APK=""
for d in "$HOME/storage/downloads" "/storage/emulated/0/Download" "/sdcard/Download"; do
  for v in 1_10_8 1_10_7 1_10_6 1_10_5 1_10_4 1_10_3 1_10_2 1_10_1 1_10_0 1_9_2; do
    for f in "$d/UniqueIptvPlayer_$v/NebulaTV_$v.apk" "$d/NebulaTV_$v.apk"; do
      [ -z "$OLD_APK" ] && [ -f "$f" ] && OLD_APK="$f"
    done
  done
done
if [ -x "$BT/apksigner" ] && [ -n "$OLD_APK" ]; then
  cert() { "$BT/apksigner" verify --print-certs "$1" 2>/dev/null | grep -m1 'SHA-256 digest' | awk '{print $NF}'; }
  OLD_CERT="$(cert "$OLD_APK")"; NEW_CERT="$(cert "$OUT/$APK_NAME")"
  if [ -n "$OLD_CERT" ] && [ "$OLD_CERT" != "$NEW_CERT" ]; then
    fail "La firma NO coincide con $OLD_APK. No se entrega: usa el mismo debug.keystore con que se creó la versión instalada. No desinstalar."
  fi
  echo "Firma igual a la de la versión anterior: $OLD_APK" >> "$OUT/verificacion.txt"
else
  echo "AVISO: firma no comparada con la versión anterior (no se encontró su APK o apksigner)." >> "$OUT/verificacion.txt"
fi

# ───────── 4. ZIP del proyecto (con el prompt dentro, sin carpetas de compilación) ─────────
state RUNNING "Creando $ZIP_NAME…"
python3 - "$ROOT" "$OUT/$ZIP_NAME" <<'PY'
import os, sys, zipfile
root, target = sys.argv[1], sys.argv[2]
skip_dirs = {'.gradle', 'build', '.idea', 'entrega', '.git', '.kotlin'}
skip_files = {'local.properties'}
with zipfile.ZipFile(target, 'w', zipfile.ZIP_DEFLATED) as z:
    for base, dirs, files in os.walk(root):
        dirs[:] = [d for d in dirs if d not in skip_dirs]
        for f in files:
            if f in skip_files or f.endswith('.apk'):
                continue
            full = os.path.join(base, f)
            z.write(full, os.path.relpath(full, root))
print('ZIP creado:', target, os.path.getsize(target), 'bytes')
PY
[ -s "$OUT/$ZIP_NAME" ] || fail "No se pudo crear el ZIP del proyecto."

# ───────── 5. Entrega en la carpeta de Descargas del móvil ─────────
state RUNNING "Copiando a la carpeta de Descargas…"
DELIVERED=""
for d in "$HOME/storage/downloads" "/storage/emulated/0/Download" "/sdcard/Download"; do
  if [ -d "$d" ] && [ -w "$d" ]; then
    mkdir -p "$d/UniqueIptvPlayer_${VER//./_}" 2>/dev/null
    if cp -f "$OUT/$APK_NAME" "$OUT/$ZIP_NAME" "$OUT/verificacion.txt" "$d/UniqueIptvPlayer_${VER//./_}/" 2>/dev/null; then
      DELIVERED="$d/UniqueIptvPlayer_${VER//./_}"
      break
    fi
  fi
done
if [ -z "$DELIVERED" ] && command -v adb >/dev/null 2>&1 && adb get-state >/dev/null 2>&1; then
  adb shell mkdir -p /sdcard/Download/UniqueIptvPlayer_${VER//./_} >/dev/null 2>&1
  if adb push "$OUT/$APK_NAME" "$OUT/$ZIP_NAME" "$OUT/verificacion.txt" /sdcard/Download/UniqueIptvPlayer_${VER//./_}/; then
    DELIVERED="(adb) /sdcard/Download/UniqueIptvPlayer_${VER//./_}"
  fi
fi

{
  echo "Unique IPTV Player $VER (versionCode $CODE) — entrega $(stamp)"
  echo
  echo "APK de actualización : $OUT/$APK_NAME"
  echo "ZIP del proyecto     : $OUT/$ZIP_NAME"
  if [ -n "$DELIVERED" ]; then
    echo "Copiados a Descargas : $DELIVERED"
  else
    echo "Descargas: NO se pudo copiar automáticamente (en Termux ejecuta «termux-setup-storage» y relanza,"
    echo "           o copia a mano los dos ficheros de la carpeta entrega/)."
  fi
  echo
  echo "Comprobado por el script : compila, $TESTS_SUMMARY, paquete/versión y firma."
  echo "NO comprobado por el script: la reproducción en el dispositivo (nadie puede verla desde aquí)."
  echo "  → Haz las comprobaciones de CAMBIOS_1_10_9.md en el móvil/box; si alguna falla, no des la versión por buena."
  echo
  echo "Instalar: abre el APK desde el explorador de archivos ENCIMA de la versión instalada"
  echo "(no desinstales: se conservan listas, credenciales, favoritos y progreso)."
} > "$OUT/ENTREGA.txt"
cat "$OUT/ENTREGA.txt"

touch "$OUT/FIN"
state OK "Terminado. Ver entrega/ENTREGA.txt"
command -v termux-wake-unlock >/dev/null 2>&1 && termux-wake-unlock
exit 0
