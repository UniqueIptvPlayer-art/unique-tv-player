# Prompt para opencode — Unique IPTV Player 1.10.3 (compilar DESACOPLADO, verificar y entregar)

Actúa como creador de apps Android de IPTV. El código de la **1.10.3** (`versionCode 20`) ya está
implementado (lee `CAMBIOS_1_10_3.md`): idioma de Ajustes y de la cabecera de Películas, «visibles · ocultos»
en Gestionar grupos, género bajo cada cartulina de película e icono dorado en la barra principal y como icono
de la app. Tu trabajo: **compilar, pasar las pruebas, corregir lo que no compile y entregar** el ZIP del
proyecto y la APK de actualización en la carpeta de Descargas del móvil.

## Reglas
- Es una ACTUALIZACIÓN: no cambies `applicationId`, `versionCode`, `versionName`, Room ni ajustes.
  No desinstales nada ni borres datos. **Las credenciales ya introducidas se conservan solo si la firma es la
  misma**: firma con el MISMO `~/.android/debug.keystore` de la versión instalada; no generes otro. Si el
  script avisa de que la firma no coincide, detente y dímelo (instalar así obligaría a desinstalar).
- **El código NO se ha compilado nunca** (se escribió sin SDK). Es normal que haya errores: corrígelos con el
  cambio mínimo, sin refactorizar ni alterar el comportamiento ni quitar funciones.
- No ejecutes Gradle en primer plano: usa siempre el lanzamiento desacoplado (paso 1) para que no se
  interrumpa si se corta el chat.
- **No se entrega APK si las pruebas JVM fallan** (el script ya lo impone). No borres ni debilites pruebas.
  No deshagas las decisiones de `V1101PlaybackRegressionTest`, `V1103I18nGenreTest` ni las demás.
- **El fichero `util/StringsMore.kt` es GENERADO.** Si hay que cambiar una traducción, edita la tabla de
  `tools/gen_strings.py` y regenera: `python3 tools/gen_strings.py app/src/main/java/com/jyan/nebulatv/util/StringsMore.kt`
  (el script valida 9 idiomas y huecos `{n}`).
- **No afirmes que algo funciona sin haberlo comprobado.** Solo puedes afirmar: que compila, que las
  pruebas pasan y que la firma coincide. Lo visual (idioma, géneros, icono) solo se comprueba en el
  dispositivo. Si hay uno por `adb devices`: `adb install -r` (NUNCA `uninstall`), abre la app y mira
  `adb logcat -d | grep -iE "NebulaTV|AndroidRuntime"`; informa de lo que viste. Si no hay dispositivo, di
  claramente «NO verificado en dispositivo».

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
Si no compila, mira primero estos puntos (son lo nuevo y lo no compilado):
- `util/Strings.kt` (`trf`, fusión con `MoreTranslations`) y `util/StringsMore.kt` / `util/GenreNames.kt`.
- `ui/screens/SettingsScreen.kt`: bloque `0 -> { fun groupSummary… listOf(…) }`, `allGroupNames`
  (`produceState`), `SRow.rawTitle`, llamadas `trf(...)`.
- `ui/screens/CatalogScreen.kt`: efecto `genreFill` / `collectLatest` (import `kotlinx.coroutines.flow.collectLatest`)
  y `MiniPoster(genreHint = …, reserveGenreLine = …)`.
- `data/VodMetadataService.kt` (`quickGenre`), `data/AppRepository.kt` (`saveVodGenreQuietly`),
  `data/GroupFilter.kt` (`countVisibleHidden`), `ui/components/MiniPoster.kt`, `ui/components/BrandLogo.kt`,
  `ui/AppRoot.kt` (`BrandLogoAuto`) y `ui/screens/HomeScreen.kt` (se quitó la «N»; imports sin usar son solo avisos).
- Recursos: `res/drawable-nodpi/logo_unique.png`, `res/drawable/ic_launcher_bg.xml`,
  `res/mipmap-anydpi-v26/ic_launcher*.xml` (usa `<monochrome>`; con AGP/SDK antiguos que lo rechacen,
  elimínalo SOLO de esos dos XML y dímelo) y los `mipmap-*/ic_launcher_{foreground,monochrome}.png`.
Si falla por entorno (SDK, Java, red, espacio), explica el motivo exacto y no inventes una APK.

## 4. Verificar y entregar
- `entrega/verificacion.txt`: `com.jyan.nebulatv`, versionCode 20, versionName 1.10.3, firma igual a la
  versión anterior y «Pruebas JVM: N pruebas, 0 fallos, 0 errores».
- `entrega/ENTREGA.txt`: ambos ficheros en `Descargas/UniqueIptvPlayer_1_10_3/`
  (`NebulaTV_1_10_3.apk` y `Unique_Iptv_Player_fuentes_1_10_3.zip`). El ZIP lleva dentro este prompt.

## 5. Respuesta final
Corta: versión, errores de compilación corregidos (archivo y cambio), rutas de APK y ZIP, resultado de
pruebas y de la comparación de firma, si hubo prueba en dispositivo o «NO verificado en dispositivo», y que
se instala ENCIMA sin desinstalar. Termina con la lista «Comprobar en el dispositivo» de `CAMBIOS_1_10_3.md`.
