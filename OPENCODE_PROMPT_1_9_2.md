# Prompt para opencode — Unique IPTV Player 1.9.2 (compilar DESACOPLADO y entregar)

Actúa como creador de apps Android de IPTV. Este proyecto es **Unique IPTV Player** (`com.jyan.nebulatv`,
Kotlin + Jetpack Compose, Room). Ya está **implementado** en el código la versión **1.9.2**
(`versionCode 16`); lo que tienes que hacer es **compilarla, corregir lo que no compile y entregar**
el ZIP del proyecto y la APK de actualización en la carpeta de Descargas del móvil.

Lee primero `CAMBIOS_1_9_2.md` (qué se cambió y por qué). Resumen:
1. Cine (Películas/Series) solo muestra listas, bloques y películas habilitados (nada de lo
   ocultado en «Gestionar grupos» ni bloqueado en el Editor de categorías de cada lista).
2. El mando funciona en las barras de la izquierda (carril y categorías) con selección propia
   resaltada en blanco/azul; → pasa a las cartulinas o a TV en vivo; ← vuelve.
3. El scroll del listado de películas se conserva al abrir una ficha y al volver del reproductor.

## REGLAS (no negociables)

- **Es una ACTUALIZACIÓN**: no cambies `applicationId`, la firma (misma clave de depuración de
  siempre), el esquema de Room ni los ajustes guardados. No desinstales nada. Así se conservan
  listas, credenciales, favoritos y progreso del usuario. `versionCode` debe ser **16** y
  `versionName` **1.9.2** (ya lo están; no los toques).
- **La compilación se lanza DESACOPLADA del chat** (ver abajo). Nunca ejecutes `./gradlew` en
  primer plano dentro de una llamada de herramienta: si la conversación se interrumpe, la
  compilación moriría. El script `tools/build_and_deliver.sh` ya compila, verifica, crea el ZIP
  y copia todo a Descargas **por sí solo**, aunque este chat se corte.
- Si el código no compila, corrige con el **cambio mínimo** (no refactorices ni «mejores» nada
  más) y relanza el script. No cambies el comportamiento descrito en `CAMBIOS_1_9_2.md`.

## PASO 1 — Lanzar la compilación desacoplada

```bash
cd <carpeta del proyecto>
chmod +x tools/build_and_deliver.sh tools/estado.sh gradlew
mkdir -p entrega
# Si ya hay una compilación activa (ESTADO RUNNING y proceso vivo) NO relances: solo consulta el estado.
if [ -f entrega/build.pid ] && kill -0 "$(cat entrega/build.pid)" 2>/dev/null; then
  echo "Ya hay una compilación en marcha"; tools/estado.sh
else
  if command -v setsid >/dev/null 2>&1; then
    setsid nohup tools/build_and_deliver.sh > entrega/lanzador.log 2>&1 < /dev/null &
  else
    nohup tools/build_and_deliver.sh > entrega/lanzador.log 2>&1 < /dev/null &
    disown
  fi
  sleep 3; tools/estado.sh
fi
```

En Termux el script pide `termux-wake-lock` solo para que Android no duerma el proceso. Si falta
acceso al almacenamiento, ejecuta una vez `termux-setup-storage` y vuelve a lanzar.

## PASO 2 — Esperar sin bloquear (consultas cortas)

- Consulta cada **30–60 s** con `tools/estado.sh` (muestra `ESTADO.txt`, si el proceso sigue vivo
  y las últimas líneas del registro). **No** hagas `tail -f` ni esperas de más de ~60 s por llamada.
- `ESTADO.txt` dice `RUNNING`, `OK` o `FAIL` (con el motivo en la segunda línea).
- Si se corta la conversación o reinicias la sesión: lo primero es `tools/estado.sh`. Si está
  `RUNNING` y el proceso está activo, **sigue esperando**; si está `OK`, pasa al PASO 4; si está
  `FAIL`, pasa al PASO 3. No relances una compilación que sigue activa.

## PASO 3 — Si falla (`FAIL`)

1. Mira los errores: `grep -n "^e: \|error:" entrega/build.log | head -40`.
2. El código de 1.9.2 se escribió **sin poder compilarlo**; puede haber errores de Kotlin
   pequeños. Sitios donde mirar primero y que probablemente solo necesiten un import o un ajuste
   de tipos:
   - `ui/screens/CatalogScreen.kt`: `produceState<List<Playlist>?>(…)` con varias claves;
     `buildList<SideItem>`; `itemsIndexed(sideItems, key = …)`; `when (entry.kind)` exhaustivo;
     `LazyListState.ensureRowShown` (al final del fichero); imports nuevos (`mutableIntStateOf`,
     `rememberCoroutineScope`, `rememberUpdatedState`, `FocusDirection`, `onKeyEvent`,
     `LocalFocusManager`, `first`, `launch`, `withTimeoutOrNull`).
   - `ui/AppRoot.kt → AppRail/RailTab/RailAction`: `tvVirtualFocus(focused, radius, borderColor)`,
     `detectTapGestures`, `mutableIntStateOf`, `focusable`.
   - `data/AppRepository.kt`: `vodVisibility` (lambda `(String, String) -> Boolean`),
     `visibleVodRaw`, bucles por lista en `vodPage/vodCount/searchVod*`, `itemsByIds(..., hideBlocked)`.
   - `ui/components/MiniPoster.kt`: parámetro nuevo `onFocusChange`.
3. Corrige lo mínimo y **vuelve a lanzar el PASO 1** (el script es idempotente).
4. Si el fallo no es de código (falta SDK/Java, sin espacio, sin red para Gradle), dilo claramente
   al usuario con el motivo exacto de `entrega/ESTADO.txt`; no inventes un APK.

## PASO 4 — Comprobar la entrega (cuando `ESTADO.txt` = `OK`)

El script deja en `entrega/`: `NebulaTV_1_9_2.apk`, `Unique_Iptv_Player_fuentes_1_9_2.zip`,
`verificacion.txt` (paquete, versión y firma) y `ENTREGA.txt` (dónde quedó cada cosa), y los copia
a `Descargas/UniqueIptvPlayer_1_9_2/`. Comprueba:

- `entrega/verificacion.txt`: paquete `com.jyan.nebulatv`, `versionCode='16'`, `versionName='1.9.2'`.
- `entrega/ENTREGA.txt`: línea «Copiados a Descargas». Si dice que NO se pudo copiar, copia a mano
  los dos ficheros a la carpeta de Descargas del móvil (`~/storage/downloads` en Termux tras
  `termux-setup-storage`, o `adb push … /sdcard/Download/`).
- El ZIP contiene este prompt (`OPENCODE_PROMPT_1_9_2.md`), `CAMBIOS_1_9_2.md` y `tools/`.

*(Opcional, después de entregar y sin bloquear la entrega)*: `./gradlew testDebugUnitTest --no-daemon`
en segundo plano; si algún test de texto falla por cambiar un literal, ajusta la prueba, no el código.

## PASO 5 — Respuesta final al usuario (corta)

Indica: versión generada (1.9.2 / 16), si compiló a la primera o qué errores corregiste (lista corta
de ficheros), la ruta exacta de la **APK** y del **ZIP** en Descargas y que se instala **encima**
de la actual desde el explorador de archivos, sin desinstalar. Recuerda al usuario esta prueba en la
caja: ocultar/bloquear un bloque → no sale en Películas; carril ↓/↑/OK/→ y categorías ↓/↑/OK/→/←;
bajar muchos títulos, abrir una ficha, volver y comprobar que el scroll queda en el mismo punto.
