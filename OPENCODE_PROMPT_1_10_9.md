# Prompt para opencode — Unique IPTV Player 1.10.9 (compilar DESACOPLADO y entregar en Descargas)

Actúa como creador de apps Android de IPTV. El código de la **1.10.9** (`versionCode 26`) ya está modificado
(lee `CAMBIOS_1_10_9.md`). Compila, pasa las pruebas, corrige lo que no compile y entrega la APK y el ZIP del
proyecto en la carpeta Download del móvil.

## Reglas
- Actualización sobre lo instalado: no cambies `applicationId`, versión, Room ni datos. No desinstales nada.
- Firma con el MISMO keystore de la versión instalada (`~/.android/debug.keystore`, o `RELEASE_STORE_FILE` si es
  el que se usó). No generes uno nuevo. Si la firma no coincide, detente y dímelo.
- **Los cambios en pantallas Compose no se han compilado** (no había SDK). Corrige los errores con el cambio mínimo,
  sin refactorizar ni quitar funciones. No borres ni debilites pruebas.
- No ejecutes Gradle en primer plano. No afirmes que algo funciona sin haberlo comprobado.

## 1. Lanzar desacoplado del chat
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
En Termux, si no hay acceso a Descargas: `termux-setup-storage` (una vez).

## 2. Esperar
Consulta `tools/estado.sh` cada 30–60 s. `RUNNING` → espera; `OK` → paso 4; `FAIL` → paso 3.
Si el chat se corta, al volver ejecuta primero `tools/estado.sh`.

## 3. Si falla
`grep -n "^e: \|error:\|FAILED" entrega/build.log | head -40`, corrige y repite el paso 1.
Lo nuevo está en: `ui/screens/LoginScreen.kt` (foco y formulario), `data/CatalogService.kt` (`loadXtream`,
respaldo M3U), `data/M3uParser.kt`, `data/M3uUrl.kt`, `ui/theme/Theme.kt` y los resaltes en `ui/`.

## 4. Entrega
El script copia a `Download/UniqueIptvPlayer_1_10_9/`: `NebulaTV_1_10_9.apk`,
`Unique_Iptv_Player_fuentes_1_10_9.zip` y `verificacion.txt`. Comprueba con `ls -l` que están.

## 5. Respuesta final
Corta: errores corregidos, resultado de las pruebas, firma, rutas, y si se probó en dispositivo o
«NO verificado en dispositivo». Termina con la lista de comprobaciones de `CAMBIOS_1_10_9.md`.
