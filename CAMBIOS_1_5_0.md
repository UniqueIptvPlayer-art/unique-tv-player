# NEBULA TV 1.5.0 — corrección definitiva

Paquete: `com.jyan.nebulatv` · `versionName 1.5.0` · `versionCode 7`
APK: `NebulaTV.apk`

## 1. Cabecera limpia

- Eliminados de `ui/screens/HomeScreen.kt` los textos de bienvenida, “Inicio — …” y el tutorial del mando.
- La cabecera ahora solo muestra logo pequeño **NEBULA TV**, buscador y hora (`HomeHeader`).
- Splash, menú lateral y ajustes muestran únicamente **NEBULA TV**.
- El aviso de caché/actualización se movió a la parte inferior para no ocupar la cabecera.

## 2. Nombre y paquete

- `namespace` y `applicationId`: `com.jyan.nebulatv`.
- `android:label`: `NEBULA TV`.
- Proyecto Gradle: `NebulaTV`.
- APK final: `NebulaTV.apk`.
- Workflow de GitHub Actions: artefacto `NebulaTV-apk` con `NebulaTV.apk`.

## 3. Bug de pestañas en 0 — causa y solución

Las pestañas TV en vivo/Películas/Series se construían desde la lista de listas activas. Si
`active_lists` contenía IDs que ya no existían (importación, migración o lista recreada), el
filtro devolvía una colección vacía aunque la lista cargada tuviera canales y películas.

Correcciones:

- `data/AppRepository.kt` → `activePlaylists()`: si la selección por IDs queda vacía, usa todas
  las listas habilitadas. Nunca devuelve 0 mientras haya datos válidos.
- `data/CatalogIndex.kt` → `buildCatalogIndex()`: el mismo respaldo, para que el índice de
  TV/Películas/Series no quede vacío.
- `data/CatalogIndex.kt` → bloqueos: se ignoran claves en blanco para que no oculten todo.
- `data/M3uParser.kt`: clasificación por `group-title` (PELI, CINE, MOVIE, VOD, SERIE…) y por
  ruta/extensión. El tipo siempre es `live`, `movie` o `series`; nunca null.
- `data/XtreamApi.kt` y `data/StalkerApi.kt`: guardan `stream_id` y `category_id` originales.

## 4. Room como fuente local del catálogo

- `data/db/CatalogEntity.kt`: tabla `catalog_items` con `id`, `name`, `stream_id`,
  `category_id`, `category_name`, `type`, `logo`, `epg_id`, `url`, país, grupo y payload.
- `data/db/CatalogDao.kt` / `NebulaDatabase.kt`: consultas y base `nebula_tv.db`.
- `data/db/CatalogDbStore.kt`: sincroniza canales, películas y series; reconstruye las listas
  al iniciar; guarda EPG.
- `data/AppRepository.kt`: carga Room al arrancar, guarda cambios de catálogo, importación,
  edición de series y borrado.
- `CatalogService.reloadFromScratch()` + botón **Actualizar lista**: descarga primero y solo
  borra Room cuando la respuesta es válida; si falla, mantiene la última lista guardada.

## 5. EPG

- XMLTV desde `url-tvg` / `x-tvg-url` de M3U y `xmltv.php` de Xtream.
- Respaldo por canal con `get_short_epg` y `get_simple_data_table` (`XtreamApi.kt`).
- Programas guardados en Room (`epg_programs`: channel_id, epg_id, title, start_time,
  end_time, description).
- TV en vivo muestra ahora/después; guía completa en EPG; canales sin guía siguen visibles.
- Actualización automática cada 3 horas con `EpgWorker` (WorkManager), además del refresco
  al abrir la app.
- Logs `NebulaTV-EPG` con resultado de cada actualización.

## 6. Logs de verificación

Etiqueta `NebulaTV-Catalog`:

```
Canales cargados: X
Películas guardadas: Y
Series guardadas: Z
Filtro TV en vivo: X resultados
Filtro Películas: Y resultados
Filtro Series: Z resultados
```

## 7. Compilación

```bash
export ANDROID_HOME=/opt/android-sdk
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-arm64
cd nebula
./gradlew assembleDebug --no-daemon
cp app/build/outputs/apk/debug/app-debug.apk NebulaTV.apk
```

Resultado: `BUILD SUCCESSFUL`; APK firmado con esquema v2.

## 8. Verificación pendiente

La verificación física en X88 PRO 13 debe hacerla el usuario con `NebulaTV.apk` y Logcat,
porque en este entorno no hay ADB ni el dispositivo X88 conectado.
