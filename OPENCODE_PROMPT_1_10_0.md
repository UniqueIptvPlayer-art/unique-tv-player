# Prompt para opencode — Unique IPTV Player 1.10.0 (compilar DESACOPLADO y entregar)

Actúa como creador de apps Android de IPTV. El código de la **1.10.0** (`versionCode 17`) ya está
implementado (lee `CAMBIOS_1_10_0.md`). Tu trabajo: compilar, corregir lo que no compile y entregar
el ZIP del proyecto y la APK de actualización en Descargas del móvil.

## Reglas
- Es una ACTUALIZACIÓN: no cambies `applicationId`, `versionCode`, `versionName`, Room ni ajustes.
  No desinstales nada ni borres datos.
- Firma con el MISMO `~/.android/debug.keystore` usado para la versión instalada. No generes otro.
  Si el script avisa de que la firma no coincide, detente y dímelo: instalar así obligaría a
  desinstalar y se perderían las credenciales. Si no encuentra la APK anterior para comparar,
  dímelo antes de dar la entrega por buena.
- No ejecutes Gradle en primer plano: usa siempre el lanzamiento desacoplado.
- Errores de compilación: cambio mínimo, sin refactorizar ni alterar el comportamiento.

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
`grep -n "^e: \|error:" entrega/build.log | head -40`, corrige y repite el paso 1.
El código se escribió sin compilar: mira primero imports y tipos en `CatalogScreen.kt`,
`PlayerScreen.kt`, `SearchScreen.kt`, `LiveTvScreen.kt`, `CatalogService.kt`, `AppRoot.kt`,
`TvListDialog.kt` y `UiSnapshotStore.kt`. Si falla por entorno (SDK, Java, red, espacio), explica
el motivo exacto y no inventes una APK.

## 4. Verificar y entregar
- `entrega/verificacion.txt`: `com.jyan.nebulatv`, versionCode 17, versionName 1.10.0 y firma.
- `entrega/ENTREGA.txt`: ambos ficheros en `Descargas/UniqueIptvPlayer_1_10_0/`
  (`NebulaTV_1_10_0.apk` y `Unique_Iptv_Player_fuentes_1_10_0.zip`).
- Opcional, después: `./gradlew testDebugUnitTest --no-daemon` en segundo plano.

## 5. Respuesta final
Corta: versión, errores corregidos, rutas de APK y ZIP, resultado de la comparación de firma, y que
se instala ENCIMA sin desinstalar. Incluye la lista de pruebas de `CAMBIOS_1_10_0.md`.
