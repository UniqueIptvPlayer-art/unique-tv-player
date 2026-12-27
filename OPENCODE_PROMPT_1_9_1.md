# PROMPT PARA OPENCODE — compilar Unique IPTV Player 1.9.1 como ACTUALIZACIÓN

Pega este prompt completo en opencode, con el proyecto de este ZIP descomprimido como carpeta de trabajo.

---

Actúa como ingeniero Android senior. Tienes el proyecto "Unique IPTV Player" (Kotlin + Jetpack Compose, paquete `com.jyan.nebulatv`, versión 1.9.1, `versionCode 15`). Tu tarea es **compilar la APK de esta versión como actualización de la app que ya está instalada en mi Android TV box, sin que se pierdan los datos, listas ni credenciales**.

## Reglas obligatorias (no negociables)

1. **No cambies** `applicationId` / `namespace` (`com.jyan.nebulatv`), el nombre del paquete ni ningún `android:name` del manifiesto.
2. **No toques** la base de datos Room (entidades, DAOs, versión, migraciones), ni `SettingsStore`, ni `JsonStore`, ni `XtreamCredentials`. Esta versión no cambia el modelo de datos.
3. **Mantén** `versionCode = 15` y `versionName = "1.9.1"` (la app instalada tiene `versionCode 14`; para actualizar el código debe ser mayor). No lo bajes.
4. **Firma con la MISMA clave que las APK anteriores.** El `build.gradle.kts` ya firma el release con la clave de depuración (`signingConfigs.getByName("debug")`). Compila en esta misma máquina y usuario para usar el mismo `~/.android/debug.keystore` que usaste en las compilaciones anteriores. **No generes un keystore nuevo ni cambies `signingConfig`.** Si existe otra clave que se haya usado antes, usa esa.
5. **Nunca desinstales la app instalada ni borres sus datos** (`adb uninstall`, `pm clear`, "Borrar datos"). Si la instalación en el dispositivo falla por firma distinta, **detente y avísame**; no la resuelvas desinstalando.
6. No añadas ni cambies dependencias, ni versiones de Gradle/AGP/Kotlin. No modifiques lo que ya funciona: solo está permitido tocar los ficheros listados abajo y únicamente para arreglar errores de compilación.

## Qué cambia en esta versión (para que sepas qué revisar si falla la compilación)

Corrección del mando a distancia en las fichas y el reproductor interno: selección propia por índice con resalte visible (relleno blanco + borde azul), ←/→ para pasar entre pestañas/botones y OK para accionar.

Ficheros tocados (rutas bajo `app/src/main/java/com/jyan/nebulatv/`):

- `ui/components/TvVirtualFocus.kt` (NUEVO: `tvVirtualFocus`, `TvSelectButton`, `autoFocusFirst`)
- `ui/components/VodDetailDialog.kt` (ficha de película)
- `ui/components/Widgets.kt` (solo `TvActionDialog`: `.autoFocusFirst()`)
- `ui/components/SharedVideo.kt` (PlayerView no focusable)
- `ui/screens/CatalogScreen.kt` (solo `SeriesDetail` e imports)
- `ui/screens/PlayerScreen.kt` (barra inferior con `BarAction`, teclas, diálogos)
- `app/build.gradle.kts` (versión)

Este código no ha podido compilarse todavía. Puntos que conviene vigilar si hay errores:

- `Modifier.focusGroup()` (`androidx.compose.foundation.focusGroup`) y `Modifier.focusProperties { canFocus = false }` (`androidx.compose.ui.focus.focusProperties`).
- `FocusRequester.requestFocus()` se usa dentro de `runCatching { }` sin usar su valor de retorno (vale Unit o Boolean).
- `event.nativeKeyEvent` es una propiedad miembro de `androidx.compose.ui.input.key.KeyEvent` (no se importa); `type` sí se importa de `androidx.compose.ui.input.key.type`.
- En `PlayerScreen.kt`, la clase privada `BarAction` y `buildList<BarAction> { ... }`; en `CatalogScreen.kt`, `itemsIndexed` dentro de `LazyRow`.
- Asignaciones dentro de ramas `when`/`if` usadas como sentencia (deben ir seguidas de `true` en los handlers de teclas).

Si hay un error de compilación, corrígelo con el cambio mínimo posible, mantén el comportamiento descrito y dime exactamente qué cambiaste.

## Pasos

1. Comprueba el entorno: `java -version` (JDK 17), `echo $ANDROID_HOME` o `local.properties` con `sdk.dir`, Android SDK Platform 35 y Build Tools 35.
2. Limpia y compila el APK de release:
   ```bash
   chmod +x ./gradlew
   ./gradlew clean assembleRelease --no-daemon
   ```
   Si el release falla por un problema ajeno al código (entorno), usa `./gradlew assembleDebug --no-daemon` (también se firma con la clave de depuración y actualiza igual).
3. Copia el APK resultante (`app/build/outputs/apk/release/*.apk`) a `NebulaTV_1_9_1.apk` en la raíz.
4. Verifica el APK:
   ```bash
   aapt dump badging NebulaTV_1_9_1.apk | grep -E "package:|application-label"
   apksigner verify --print-certs NebulaTV_1_9_1.apk
   ```
   Debe mostrar `name='com.jyan.nebulatv'`, `versionCode='15'`, `versionName='1.9.1'`. Si conservas alguna APK anterior de la app, compara el `SHA-256 digest` del certificado: **debe ser idéntico**.
5. Si hay un dispositivo conectado por `adb`, instala **solo como actualización**:
   ```bash
   adb install -r NebulaTV_1_9_1.apk
   ```
   (`-r` reinstala conservando datos. Nunca uses `adb uninstall`.) Si no hay dispositivo, entrégame el APK para instalarlo yo desde el explorador de archivos sobre la versión actual.
6. Opcional (si hay tiempo): `./gradlew testDebugUnitTest --no-daemon`. Estas pruebas no dependen del cambio; si alguna falla, indícalo sin modificar las pruebas.

## Qué debes entregarme

- La ruta del APK final y su tamaño.
- La salida de la verificación de paquete/versión/certificado.
- La lista de cambios que hayas hecho para que compile (si ha hecho falta alguno), fichero por fichero.
- Confirmación de que `applicationId`, Room y ajustes no se han tocado.

## Prueba manual tras instalar (cómo debo comprobarlo yo)

1. Películas → OK en una cartulina: **Reproducir** resaltado; → *Favoritos*, → *Volver*; ← retrocede; OK acciona; ATRÁS cierra.
2. Series → abrir una serie: ← → entre botones; ↓ a las pestañas T1…Tn; ← → cambian de pestaña; OK elige la temporada; ↓ a los episodios; OK reproduce.
3. Reproductor interno: ← o → muestra la barra con ▶/❚❚ resaltado; ← → recorren los botones sin que la barra se oculte; OK acciona; ↑ vuelve al vídeo.
4. Audio / Subtítulos / Calidad / Más opciones: el primer botón sale resaltado al abrir.
5. Mis listas, credenciales Xtream/M3U, favoritos y progreso siguen ahí tras actualizar.
