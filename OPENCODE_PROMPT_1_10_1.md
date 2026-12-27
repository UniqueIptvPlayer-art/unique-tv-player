# Prompt para opencode — Unique IPTV Player 1.10.1 (compilar DESACOPLADO, verificar y entregar)

Actúa como creador de apps Android de IPTV. El código de la **1.10.1** (`versionCode 18`) ya está
implementado (lee `CAMBIOS_1_10_1.md`: lista visible al abrir, sin destellos de imagen, canal que no
se queda en «Cargando» con el reproductor interno). Tu trabajo: compilar, pasar las pruebas, corregir
lo que no compile y entregar el ZIP del proyecto y la APK de actualización en Descargas del móvil.

## Reglas
- Es una ACTUALIZACIÓN: no cambies `applicationId`, `versionCode`, `versionName`, Room ni ajustes.
  No desinstales nada ni borres datos.
- Firma con el MISMO `~/.android/debug.keystore` usado para la versión instalada. No generes otro.
  Si el script avisa de que la firma no coincide, detente y dímelo: instalar así obligaría a
  desinstalar y se perderían las credenciales.
- No ejecutes Gradle en primer plano: usa siempre el lanzamiento desacoplado (paso 1).
- Errores de compilación: cambio mínimo, sin refactorizar ni alterar el comportamiento. No deshagas
  las decisiones de `V1101PlaybackRegressionTest` (superficie única, sin precarga/sonda previa, banderas
  TS/HLS) para que compile: si algo no compila, arréglalo manteniendo la intención.
- **No se entrega APK si las pruebas JVM fallan.** El script ya lo impone (puerta de calidad antes de
  compilar). No la saltes, no borres ni debilites pruebas para que pasen.
- **No afirmes que los tres problemas están resueltos.** Solo puedes afirmar lo que has comprobado:
  que compila, que las pruebas pasan y que la firma coincide. La reproducción real solo se comprueba
  en el dispositivo. Si hay un dispositivo por `adb devices`, instala con `adb install -r` (nunca
  `uninstall`), reproduce un canal y busca en `adb logcat -d | grep -iE "NebulaTV|ExoPlayer|Media3"`
  errores; informa de lo que viste. Si no hay dispositivo, di claramente «NO verificado en
  dispositivo».

## 1. Lanzar (desacoplado del chat)
```bash
cd <carpeta del proyecto>
chmod +x tools/*.sh gradlew
mkdir -p entrega
if [ -f entrega/build.pid ] && kill -0 "$(cat entrega/build.pid)" 2>/dev/null; then
  tools/estado.sh
else
  setsid nohup tools/build_and_deliver.sh > entrega/lanzador.log 2>&1 < /dev/null &
  sleep 3; tools/estado.sh
fi
```
En Termux, si falta acceso a Descargas: `termux-setup-storage` (una vez).

## 2. Esperar
Consulta `tools/estado.sh` cada 30–60 s. `RUNNING` → espera; `OK` → paso 4; `FAIL` → paso 3.
Si el chat se corta, al volver ejecuta primero `tools/estado.sh`; no relances si sigue activo.

## 3. Si falla
`grep -n "^e: \|error:\|FAILED" entrega/build.log | head -40`, corrige y repite el paso 1.
Mira primero, por si no compila: `NebulaPlayerManager.kt` (imports `DefaultHlsExtractorFactory` y
`DefaultTsPayloadReaderFactory`, constantes `IPTV_TS_FLAGS` / `NO_DATA_STEP_SECONDS`,
`setTsExtractorFlags`), `SharedVideo.kt` (se quitó `key(...)` y su llave de cierre), `IptvApp.kt`
(imports de corrutinas) y `LiveTvScreen.kt`. Si falla por entorno (SDK, Java, red, espacio), explica el
motivo exacto y no inventes una APK.

## 4. Verificar y entregar
- `entrega/verificacion.txt`: `com.jyan.nebulatv`, versionCode 18, versionName 1.10.1, firma y
  «Pruebas JVM: N pruebas, 0 fallos, 0 errores».
- `entrega/ENTREGA.txt`: ambos ficheros en `Descargas/UniqueIptvPlayer_1_10_1/`
  (`NebulaTV_1_10_1.apk` y `Unique_Iptv_Player_fuentes_1_10_1.zip`).

## 5. Respuesta final
Corta: versión, errores corregidos, rutas de APK y ZIP, resultado de pruebas y de la comparación de
firma, si hubo prueba en dispositivo o «NO verificado en dispositivo», y que se instala ENCIMA sin
desinstalar. Incluye la lista de pruebas en el dispositivo de `CAMBIOS_1_10_1.md`.
