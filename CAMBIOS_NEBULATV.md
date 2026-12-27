# CAMBIOS NEBULA TV — revisión 1.9.0

Base: `NebulaTV_V4_fuentes.zip` (v1.8.0, `com.jyan.nebulatv`).
Esta revisión aplica las mejoras A–M del prompt maestro de forma quirúrgica, sin
borrar funciones existentes (paginación, Room, generaciones/staging, EPG,
perfiles, favoritos, búsqueda, historial/reanudación, mini reproductor, mandos,
reproductor externo, diagnóstico y control parental).

> Estado de verificación: en este entorno (aarch64, JDK 17, Android SDK 35,
> AAPT2 ejecutado vía qemu) se ejecutaron `compileDebugKotlin`,
> `testDebugUnitTest` (136 pruebas, 0 fallos) y `assembleDebug` (APK debug
> generado). No se ejecutó en el X86 PRO 13 ni en ningún dispositivo Android;
> las pruebas manuales pendientes están listadas en ese documento.

## Resumen por punto

| Punto | Estado | Resumen |
|---|---|---|
| A. Arrastrar credenciales entre apps | Implementado (verificación manual pendiente) | Intercepción de texto/URI y entrega por coordenadas o destino seguro |
| B. Caducidad por lista | Implementado | `exp_date` de Xtream; “No disponible” si falta |
| C. Un solo estado de carga | Implementado | Se sustituyen “BUFFERIZANDO/reintentando” por `CARGANDO…` |
| D. Doble clic abre el reproductor interno | Implementado | Doble clic en cartulina de Películas/Series |
| E. Pulsación larga = favorito | Implementado | Guía de TV y cartulinas de catálogo |
| F. Género real, nunca “VOD” | Implementado | `displayGenre()` filtra etiquetas genéricas |
| G. Subtítulos: pista/offset/tamaño/estilo | Implementado con limitación | Offset en SRT/VTT externos; pistas incrustadas según contenedor |
| H. Conteos reales por lista | Implementado | Consulta Room por `playlist_id` |
| I. Dos o más listas activas separadas | Implementado | Secciones por lista en TV y catálogo |
| J. 9 idiomas y RTL | Parcial | Selector, persistencia y RTL reales; traducción de cadenas pendiente |
| K. Progreso de descarga persistente | Implementado | Estado en servicio + instantánea en disco |
| L. PIN global oculto y configurable | Implementado | Solo en Ajustes → Control parental; hash existente |
| M. “Creador: Juan Francisco D.” | Implementado | Pantalla Acerca de |

## Detalle

### A. Arrastrar credenciales Xtream desde otra app
- `MainActivity.kt`: la raíz `DropInterceptLayout` acepta `text/plain`, `text/*`
  y URI, y lee tanto `ClipData.Item.text` como `Item.uri`.
- `data/CredentialDrop.kt`: se añade `handleLooseDrop(text)`. Si el evento no cae
  exactamente sobre una casilla registrada (coordenadas entre ventanas), se
  entrega al destino razonable: parser de credenciales, única casilla disponible
  o servidor, y se muestra la confirmación de reemplazo existente.
- No se registran credenciales en logs.

### B. Fecha de caducidad por lista
- `data/model/Models.kt`: `Playlist.expiresAt: Long? = null` (campo serializado
  con valor por defecto; no afecta a Room).
- `data/XtreamApi.kt`: `parseExpiration(account)` entiende epoch en segundos y
  fechas legibles; devuelve `null` cuando el proveedor no informa.
- `data/CatalogService.kt`: guarda la caducidad al refrescar la lista.
- `ui/screens/LoginScreen.kt` y `ui/screens/SettingsScreen.kt`: muestran
  `Caduca: dd/MM/yyyy` o **“No disponible”**.

### C. Un solo estado de carga
- `ui/screens/PlayerScreen.kt`: un único texto `CARGANDO…` mientras haya
  buffering o mensaje y no haya error. Se elimina el texto duplicado de
  “BUFFERIZANDO…”.
- `ui/screens/LiveTvScreen.kt`: la vista previa usa el mismo estado único.

### D. Doble clic y reproducción interna
- `ui/screens/CatalogScreen.kt`: `MiniPoster` usa `combinedClickable`.
  - Un clic: ficha (comportamiento anterior).
  - Doble clic: reproduce directamente en el reproductor interno (`playVod`), o
    abre la ficha de serie cuando corresponde.
- Se mantiene el reproductor externo como opción del menú.

### E. Pulsación larga para favoritos
- `ui/screens/LiveTvScreen.kt`: pulsación larga sobre la fila de la guía
  añade/quita el canal de favoritos y avisa por el sistema de mensajes.
- `ui/screens/CatalogScreen.kt`: pulsación larga sobre una cartulina hace lo
  mismo con películas/series.
- El doble clic sigue funcionando.

### F. Género real
- `data/model/Models.kt`: `VodItem.displayGenre()` usa `genre` y, si falta, la
  categoría; descarta etiquetas genéricas (`VOD`, `Movie`, `Películas`, etc.).
- `ui/components/VodDetailDialog.kt` y la ficha de series usan `displayGenre()`.
- Xtream ya rellenaba `genre` desde el proveedor con respaldo de categoría.

### G. Subtítulos
- `ui/screens/PlayerScreen.kt`: el diálogo de subtítulos incluye:
  - selección de pista incrustada,
  - retraso de ±0,5 s (con botón `0`),
  - tamaño A−/A+,
  - cuatro estilos (color, fondo y contorno).
- `ui/components/SharedVideo.kt`: aplica color, fondo, contorno y tamaño al
  `SubtitleView` en vivo.
- `player/NebulaPlayerManager.kt`: el desfase se aplica **reescribiendo los
  tiempos** de archivos externos SRT/VTT en una copia temporal. Las pistas
  incrustadas no admiten un offset fiable en ExoPlayer; se indica en la propia
  UI y se documenta como limitación real.
- `data/model/Models.kt`: `subtitleOffsetMs` y `subtitleStyle` con valores por
  defecto (compatibilidad con ajustes guardados).

### H. Conteos reales por lista
- `data/AppRepository.kt`: `countsForList(playlistId)` consulta la generación
  activa en Room para esa lista.
- `ui/screens/LoginScreen.kt` y `ui/screens/SettingsScreen.kt`: muestran
  canales, películas y series reales por lista.

### I. Varias listas activas separadas
- `data/AppRepository.kt`: nuevas consultas por lista
  (`liveGroupsForPlaylist`, `liveChannelsForPlaylist`,
  `liveChannelCountForPlaylist`, `liveChannelIndexForPlaylist`) y parámetro
  opcional `playlistId` en `vodPage`, `vodCount`, `vodCountries`,
  `vodCategories`.
- `ui/screens/LiveTvScreen.kt`: con 2+ listas activas, cada grupo aparece como
  `Lista · Grupo` y la paginación/posición se resuelven contra esa lista.
- `ui/screens/CatalogScreen.kt`: columna “LISTAS” con cada lista y opción
  “Todas las listas”; las categorías y el contenido se filtran por la lista
  elegida.
- Con una sola lista activa se conserva el comportamiento anterior.

### J. Idiomas y RTL (parcial)
- `data/model/Models.kt`: `AppSettings.uiLanguage` (por defecto `""` =
  automático).
- `util/UiLocale.kt`: persistencia en `SharedPreferences`, aplicación del
  locale y dirección de escritura; `MainActivity.attachBaseContext` lo aplica al
  arrancar.
- `ui/screens/SettingsScreen.kt`: selector con Español, English, Italiano,
  Français, Deutsch, Português, Català, Русский, العربية y 中文, más
  “Automático”.
- `AndroidManifest.xml`: `android:supportsRtl="true"`.
- **Limitación:** la mayor parte de los textos de la app sigue escrita en
  español en Kotlin; el selector y el RTL funcionan, pero la traducción completa
  de cadenas a los nueve idiomas queda pendiente. No se afirma lo contrario.

### K. Progreso de descarga persistente
- `data/CatalogService.kt`: el progreso sigue en `StateFlow` (singleton de la
  app) y ahora además se guarda una instantánea sin credenciales en
  `catalog_progress.json` (escritura atómica de `JsonStore`).
- Al reabrir la app, las descargas que quedaron a medias se muestran como
  interrumpidas/error, con su último progreso; las terminadas conservan su
  resultado.
- `ui/components/CatalogProgressCard.kt` ya se dibuja como overlay global, por
  lo que permanece al navegar; no se oculta el catálogo anterior.

### L. PIN global oculto y configurable
- `ui/screens/LoginScreen.kt`: se elimina el campo permanente de PIN global.
- `ui/screens/SettingsScreen.kt` (Control parental): estado
  “Activado/Desactivado”, campo de 4 dígitos oculto, guardar y quitar.
- Se guarda con `hashPin` (misma función que valida) y nunca se muestra el PIN.
- El PIN de desbloqueo solo aparece en el diálogo cuando hace falta.

### M. Autoría
- `ui/screens/SettingsScreen.kt`: la pantalla Acerca de muestra exactamente
  `Creador: Juan Francisco D.`.

## Compatibilidad y datos
- `applicationId` y `namespace`: `com.jyan.nebulatv`.
- `minSdk 26`, `targetSdk/compileSdk 35`, Java/Kotlin 17.
- Sin migraciones destructivas de Room ni `fallbackToDestructiveMigration`.
- Los campos nuevos serializados tienen valores por defecto, por lo que los
  ajustes y listas guardados de 1.8.0 se siguen leyendo.
- Versión actualizada a `versionCode 11` / `versionName 1.9.0`.
- Migraciones Room: ninguna (esquema sin cambios; solo datos nuevos con
  valores por defecto en `Playlist` y `AppSettings`).

## Archivos tocados
- `app/build.gradle.kts` (versión 1.9.0 / versionCode 11)
- `app/src/main/AndroidManifest.xml` (`android:supportsRtl="true"`)
- `gradle.properties` (Xmx/Metaspace acotados; AAPT2 vía wrapper qemu en esta máquina)
- `MainActivity.kt`
- `data/AppRepository.kt`
- `data/CatalogService.kt`
- `data/CredentialDrop.kt`
- `data/XtreamApi.kt`
- `data/model/Models.kt`
- `player/NebulaPlayerManager.kt`
- `ui/components/SharedVideo.kt`
- `ui/components/VodDetailDialog.kt`
- `ui/screens/CatalogScreen.kt`
- `ui/screens/LiveTvScreen.kt`
- `ui/screens/LoginScreen.kt`
- `ui/screens/PlayerScreen.kt`
- `ui/screens/SettingsScreen.kt`
- `util/UiLocale.kt` (nuevo)
- Pruebas: `XtreamExpirationTest.kt`, `DisplayGenreTest.kt` (nuevas) y
  actualización de expectativas de autoría en `V3UiRegressionTest` y
  `V4UiRegressionTest`.

## Limitaciones conocidas

- **Drag-and-drop entre apps**: verificado en código y con pruebas JVM del
  enrutado, pero no en un dispositivo (requiere dos apps con drag-and-drop
  soportado, p. ej. un editor de texto). El desvío de coordenadas entre
  ventanas está implementado (`handleLooseDrop`), pero solo se puede probar en
  X86 PRO 13.
- **Formatos de streams propietarios**: sin motor alternativo; solo Media3
  (ExoPlayer) con decodificadores del sistema y FFmpeg del bundle.
- **Offset de subtítulos embebidos**: ExoPlayer no permite desplazar las
  marcas de tiempo de pistas incrustadas; el offset se aplica a SRT/VTT
  externos cargados desde USB.
- **Idiomas**: selector, persistencia y RTL funcionan, pero la traducción de
  las cadenas sigue en español (ver punto J).

## Decisión sobre el reproductor interno

Se mantiene Media3. El doble clic en una cartulina de Películas/Series ahora
lleva directamente a `playVod` (reproductor interno) en vez de pasar por la
ficha; el reproductor externo sigue disponible desde el menú de la pantalla
de reproducción. No se añadió motor alternativo.

---

# Revisión 2 — 10 correcciones obligatorias

1. **Idioma de la interfaz**: se añade `util/Strings.kt` (diccionario de traducciones
   con respaldo automático al español) y `UiLocale` lo aplica al arrancar y al
   cambiarlo. El selector es ahora la PRIMERA fila de Configuración → General;
   al cambiarlo se guarda y la actividad se recrea sola (sin reinicio manual).
2. **Buscador en Películas/Series**: barra de búsqueda en la columna izquierda,
   POR ENCIMA de Favoritos. Filtra en tiempo real contra Room
   (`AppRepository.searchVodInList`) con teclado físico o teclado de TV (OK).
3. **Reanudar sin pantalla negra**: `PlayerScreen` vuelve a preparar el
   reproductor cuando queda IDLE (mini, segundo plano o error) y reanuda en el
   punto guardado; `NebulaPlayerManager.stop()` ya no conserva el elemento
   actual (era la causa de que la clave coincidiera y no se reprodujera). Se
   escucha ON_RESUME para recuperar tras volver del segundo plano.
4. **Subtítulos**: estilo nuevo con SOMBRA (`EDGE_TYPE_DROP_SHADOW`) y posición
   vertical configurable (`subtitleBottom`, 2–40 %) desde el diálogo del
   reproductor y desde Ajustes; ambos ajustes se guardan en `AppSettings`.
5. **Reproductor interno**: User-Agent por defecto igual al del reproductor
   externo (VLC), timeouts 15/20 s, preparación chunkless en HLS, búsqueda CBR
   en progresivo, y cadena automática de respaldo antes de mostrar error:
   otro contenedor (HLS↔TS), otro User-Agent y decodificador software. También
   ante un bloqueo de 20 s sin datos.
6. **Género real**: `displayGenre()` descarta etiquetas genéricas compuestas
   («VOD | Películas»), amplía la lista de genéricos y se muestra en las
   cartulinas del catálogo y en Favoritos.
7. **Acerca de**: `Creador Juan Francisco D.` (sin «Auditor»).
8. **Tiempo restante al guardar lista**: `CatalogProgress.etaMs` calcula el
   restante con velocidad real (bytes, elementos o porcentaje) y la tarjeta lo
   muestra en formato mm:ss actualizándose cada 0,5 s.
9. **Pulsación larga**: en TV y catálogo abre `TvActionDialog` con «Guardar a
   Favoritos» / «Reproducir con reproductor externo»; ya no guarda directo.
10. **Navegación con mando**: el carril lateral devuelve el foco al contenido con
    → (`AppNav.contentFocus`) y las pantallas lo devuelven con ←
    (`AppNav.railFocus`); TV en vivo mantiene las zonas grupos/guía.

Verificación real de esta revisión: `:app:testDebugUnitTest` → 136 pruebas,
0 fallos; `:app:assembleDebug` y `:app:assembleRelease` → BUILD SUCCESSFUL.

---

# Revisión 3

1. **Idioma**: inglés por defecto (`AppSettings.uiLanguage = "en"`, `UiLocale`
   arranca en inglés si nunca se eligió). El selector de Configuración → General
   abre una **ventanilla con scroll vertical** (LazyColumn) en vez de ciclar con
   clics; al elegir: se actualiza la interfaz, el ajuste de General y las
   etiquetas del reproductor interno (pistas, idioma desconocido, canales).
2. **Tiempo restante**: fila horizontal propia con el mismo estilo que el
   indicador de velocidad, justo **encima** de él (`mm:ss`, actualizado cada
   0,5 s).
3. **Clic derecho en pantalla completa**: un solo clic sale a la **miniventana
   superior derecha** conservando canal y reproducción (un único dueño del
   evento en `AppRoot`; `backToMini` ya no se rinde si no hay historial).
4. **Precarga de categorías**: caché en memoria en `AppRepository`
   (grupos de TV y categorías de Películas/Series, invalidada al cambiar de
   generación) y precarga al arrancar (`warmNavigationCaches`), de modo que
   volver desde un vídeo es inmediato.
5. **Género real**: `displayGenre()` extrae la etiqueta real de valores
   compuestos («VOD | Acción» → «Acción»), sin partir géneros con guion
   (Sci-Fi) y ampliando la lista de genéricos.
6. **Posición de subtítulos**: control arriba/abajo en el diálogo de subtítulos
   del reproductor (y en Ajustes), aplicado en vivo y guardado
   (`subtitleBottom`).
7. **Candado de canal**: botón 🔒/🔓 en el reproductor interno. Con el canal
   bloqueado se impide el zapping y, si se pierde la conexión, se reintenta el
   mismo canal hasta **10 veces** con espera creciente, sin salir de pantalla
   completa; si no vuelve la señal, los reintentos se detienen con un aviso y la
   app sigue operativa.

---

# Revisión 4

1. **Contador real en el progreso**: `CatalogProgress.currentSectionTotal` y los
   contadores por sección se reinician al empezar cada sección (TV, Películas,
   Series) en `CatalogService`; la tarjeta muestra `Sección: TV: guardados /
   recibidos` en tiempo real en vez de `0`.
2. **Idioma real de audio**: `languageName()` acepta más códigos y nombres
   completos ("Spanish", "Español"…), y para cualquier código ISO válido usa el
   nombre real del idioma; en el diálogo de pistas, si la pista no trae código se
   usa su etiqueta textual y nunca queda "Audio desconocido".
3. **Sin miniventana en Configuración**: al entrar en Ajustes y subpantallas se
   detiene el reproductor y se limpia la PIP.
4. **TV en vivo en PIP**: un canal en vivo deja de sonar al pasar a otra sección
   (Películas, etc.); se detiene en ese momento.
5. **Género real**: `displayGenre()` valida contra una lista de géneros reales
   (ES/EN), descarta nombres de carpeta de la lista (`EN - LATEST MOVIES`,
   años, mayúsculas de sección) e infiere el género desde título/sinopsis
   (Terror, Acción, Comedia, Drama, Ciencia ficción…) cuando los metadatos no lo
   traen. Nunca muestra la categoría de la lista como género.
6. **Sin PIP al salir de pantalla completa en Películas/Series**: se oculta y se
   detiene la miniventana al entrar en el catálogo.
7. **Grupos ocultos**: la caché de navegación y los `produceState` del catálogo
   incluyen el estado de grupos ocultos; además se respeta lo oculto tanto por
   nombre original como por nombre visible en TV en vivo.

---

# Revisión 5 (género real, sin inventar)

- `data/model/Models.kt`: `displayGenre()` ya NO infiere géneros de la sinopsis
  ni del título (se elimina `inferGenre`). Limpia prefijos de país/idioma
  («EN - Horror» → «Horror», «ES | Terror» → «Terror»), descarta genéricos y
  carpetas («LATEST MOVIES», «VOD», «PELÍCULAS», «2026», códigos sueltos como
  «ES») y devuelve `""` si no hay un género real. Nuevo `hasRealGenre()`.
- `data/XtreamApi.kt`: en los listados iniciales `genre = o.str("genre").trim()`
  (ya no se guarda la carpeta de la categoría). En `get_vod_info` /
  `get_series_info` el género se lee con `strGenre()`, que acepta texto o
  `JsonArray` (`genres: ["Horror","Thriller"]`).
- `data/VodMetadataService.kt`: `cleanTitle()` quita prefijos «XX - » solo si
  son códigos de idioma; `needsMetadata()` también consulta si
  `!item.hasRealGenre()`; `merge()`/TMDB/OMDb sobrescriben `item.genre` cuando
  lo guardado era una carpeta no válida.
- `ui/screens/CatalogScreen.kt` y `ui/screens/HomeScreen.kt`: al abrir
  `VodDetailDialog` se ejecuta `metadata.enrich()` si falta sinopsis, reparto o
  un género real; `SeriesDetail` hace lo mismo.
- `data/M3uParser.kt`: el género `tvg-genre` del atributo tiene prioridad sobre
  el nombre del grupo.
- `DisplayGenreTest.kt`: pruebas de prefijo («EN - Horror» → «Horror»), de que
  nunca se inventa «Drama» por «family» en la sinopsis y de que nunca se
  devuelven carpetas como género.

---

# Revisión 6

1. **Nombre**: la app pasa a llamarse **UNIQUE IPTV PLAYER** (`strings.xml` y
   cadenas visibles de la interfaz). Se mantiene `applicationId` y paquete
   `com.jyan.nebulatv` para conservar datos y compatibilidad.
2. **Doble clic en columnas izquierdas**: las pestañas del carril usan
   `combinedClickable` (doble clic de ratón o doble OK = vista inmersiva) y en
   TV en vivo el doble clic sobre un grupo oculta la columna de grupos
   (`liveGroupsExpanded`) expandiendo la guía; Atrás o clic derecho la
   restauran primero.
3. **Información del programa**: en `PreviewPane` el título y la sinopsis usan
   todo el ancho (columna derecha reducida a 150 dp) y en `GuideRow` las celdas
   «Sin información» ya no dibujan texto; la celda del programa actual se dibuja
   por encima (`zIndex`) con su título completo.
4. **Clic derecho**: un único dueño del evento en `AppRoot`: si hay un diálogo
   abierto en el reproductor lo cierra; si no, sale a la miniventana (TV) o
   vuelve a la cuadrícula (Películas/Series). Sin menús ni retardos.
5. **Volver a la misma casilla**: `AppNav` guarda categoría, lista, posición de
   scroll y tarjeta seleccionada por tipo (películas/series); `CatalogScreen`
   las restaura (incluido el foco) y no pisa la categoría al volver.
6. **Sin autoplay en TV en vivo**: al entrar no se conecta el primer canal; la
   vista previa/reproducción solo empieza cuando el usuario elige un canal.
7. **Progreso de la segunda lista**: se añade porcentaje real por secciones
   completadas + fracción de la sección actual cuando el servidor no informa del
   tamaño, y el tiempo restante en `mm:ss`; la barra y el `%` se muestran en la
   tarjeta de progreso.
8. **Grupos por lista**: con 2+ listas, Ajustes → General muestra cada lista
   apilada con su cabecera y Mostrar/Ocultar todos propios; los grupos se
   ocultan con clave `playlistId::grupo`, de forma independiente por lista
   (compatible con listas únicas).
9. **Orden manual**: ▲ Subir / ▼ Bajar / Restaurar orden por defecto para grupos
   y canales de TV en vivo y categorías y películas/series del catálogo, desde el
   menú de pulsación larga; se guarda en `filesDir/manual_order.json`.

Además, **panel de imagen** del reproductor interno: brillo, contraste,
definición y calidez independientes con Restablecer y persistencia en ajustes;
se aplica en vivo con una matriz de color sobre la superficie (TextureView).

---

# Revisión 7

1. **Porcentaje de descarga**: `CatalogProgress.percent` ya no usa «recibidos» como si
   fuera el total de la sección. Ahora es 100 al completar, por bytes reales cuando el
   servidor informa del tamaño (también en listas M3U: `M3uParser.streamUrl/streamUri`
   informan de bytes leídos) y, si no, por secciones terminadas. La tarjeta muestra el
   `%` numérico junto a su barra y una barra indeterminada (sin cifras inventadas)
   mientras no haya datos.
2. **Listas guardadas**: se elimina el botón «Bloques» de cada lista guardada
   (la gestión de grupos sigue en Configuración → General).
3. **Reordenar manual**: opción justo debajo de «Ocultar todos los grupos» en
   Gestionar grupos de TV/Películas/Series. Activa: OK sobre un grupo lo sube,
   ← lo sube y → lo baja; nunca se mueve desde un canal. Usa el mismo orden manual
   que TV en vivo y el catálogo (claves por sección y lista).
4. **Doble clic en la barra lateral**: el doble clic en TV en vivo entra en modo
   inmersivo con la columna de categorías expandida; el siguiente doble clic (en una
   categoría) expande los canales y otro abre la reproducción. El clic simple no cambia.
5. **Probar velocidad del proveedor**: nueva fila debajo de «Probar mi conexión»
   (`ProviderSpeedTest`) con DNS, ping TCP, tiempo de respuesta HTTP, Mbps reales y
   parámetros (host, puerto, IP, TLS, HTTP, servidor, tipo de contenido). Mide la
   lista activa en Ajustes y el servidor en edición en Listas. Nunca envía ni muestra
   credenciales.

Además:
- **Imagen en el reproductor interno**: panel accesible en pantalla completa
  (botón «Imagen» y «Más opciones») con brillo, nitidez, contraste y calidez, y
  Restablecer. La matriz de color solo se aplica si algún ajuste no está por
  defecto, para no forzar una capa hardware sobre el vídeo.
- **Vídeo a oscuras**: se elimina la capa hardware permanente del TextureView
  (causa de pantalla negra en muchas TV boxes), se limpian los overrides de vídeo al
  abrir un canal y, si el reproductor está READY con pista de vídeo pero sin primer
  frame tras 10 s, se reintenta una vez con decodificador software (el que usan VLC y
  los reproductores externos).

---

# Revisión 8

1. **Fluidez en pantalla completa**: el filtro de imagen usa `RenderEffect` en Android 12+
   (hilo de render de la GPU, sin capa extra por frame) y la capa de vídeo solo se toca
   cuando hay ajustes; el estilo de subtítulos se aplica solo al cambiar; se guarda el
   progreso cada 5 s en vez de cada segundo y no se recalcula la información de pista
   en cada tick del watchdog.
2. **Permanencia en pantalla completa**: el antifreezing reinicia el contador de fallos
   para que una congelación no agote los reintentos; las desconexiones/reconexiones no
   navegan (TV en vivo reconecta el mismo canal). Recuperación de «audio sin imagen» por
   etapas sin salir de pantalla completa: reinicio limpio de superficie (4 s), decoder
   software (10 s), segundo reinicio de superficie (20 s) y reconexión una vez (30 s).
3. **Puntuación en cartulinas**: etiqueta compacta «★ nota» sobre el póster cuando el
   metadato trae una puntuación válida (un solo Text, sin coste en el listado).
4. **Calificación por prueba**: `ConnectionRating` clasifica cada medición por separado
   (Muy buena / Buena / Normal / Mala / Muy mala): «Probar mi conexión» por velocidad y
   ping; el proveedor por ping, respuesta y rendimiento. Cada fila muestra su propia
   clasificación y la prueba del proveedor sigue siendo independiente de la general.
5. **Color (saturación)**: nuevo ajuste 0–2 en el panel de imagen (blanco y negro …
   colores intensos), incluido en Restablecer; se aplica con la misma matriz de color.
6. **TV en vivo**: columna de nombre de canal más ancha (400 dp) para que el nombre
   completo se lea sin puntos suspensivos; las casillas horarias de la derecha se
   estrechan proporcionalmente.

---

# Revisión 9

- **Presentación de vídeo (1080p@59,94 fps)**: en pantalla completa se usa
  `surface_view` (Surface directa al compositor, el mismo camino que VLC) en vez de
  `texture_view`. La TextureView se conserva para la miniatura, la vista previa y
  cuando hay un filtro de imagen activo, porque allí hace falta componer el vídeo
  dentro del árbol de Compose. Con SurfaceView el decodificador (c2.rk.avc) escribe
  el frame sin pasar por la GPU de la interfaz: se elimina la pantalla negra con
  audio y los tirones en 1920x1088 a 59,94 fps.

---

# Revisión 10

1. **Sin configuración de imagen en el reproductor**: se elimina el botón «Imagen»,
   el diálogo (brillo, contraste, nitidez, calidez, color) y su acceso desde «Más
   opciones», además del filtro de color sobre la superficie. La reproducción ya no
   toca la superficie por ajustes de imagen. Los campos antiguos se conservan en
   `AppSettings` solo para seguir leyendo ajustes guardados.
2. **Exportar/Importar lista**: los botones «Exportar USB» / «Importar USB» pasan a
   «Exportar lista» / «Importar lista» y abren el selector del dispositivo (SAF:
   CreateDocument / OpenDocument). El archivo propuesto es
   `Unique_Iptv_Player_backup.json`.
3. **Nombre de entrega**: `app_name` es «Unique Iptv Player»; los archivos
   entregados se nombran `Unique_Iptv_Player.apk` y `Unique_Iptv_Player_fuentes.zip`.
   No cambian `applicationId`, paquete ni rutas de compilación.
4. **Puntuaciones fiables**: `cleanRating()` normaliza y valida la nota (solo 0..10
   numérica) venga de Xtream, M3U, TMDb u OMDb; el enriquecimiento prefiere una nota
   válida aunque el proveedor devuelva «N/A»; las cartulinas y la ficha solo la
   muestran si es real. Nunca se inventa una puntuación.

---

# Revisión 11 (auditoría de reproducción interna)

- **SurfaceView real en pantalla completa**: se verificó en el código y en el layout
  `view_shared_video_surface.xml` (`surface_type="surface_view"`). La TextureView
  queda solo para miniatura y vista previa, donde el vídeo debe componerse dentro del
  árbol de Compose.
- **Causa del «Cargando» / negro con audio corregida**: al entrar en pantalla completa
  se recreaba la vista y el `onRelease` de la vieja ponía `player = null` sobre el
  MISMO ExoPlayer, dejando al nuevo sin superficie. Ahora solo se suelta si sigue
  siendo la vista activa, y se reengancha la superficie si se perdió.
- **Arranque inmediato**: la sonda HTTP usa el mismo User-Agent de VLC que el
  reproductor (antes podía recibir un 403 que el reproductor no tendría).
- **Recuperación de «Cargando» eterno**: a los 12 s de buffering se reinicia la
  superficie (sin cortar audio) y a los 25 s se prueba otra configuración de stream,
  siempre sin salir de pantalla completa.
- **Verificación**: 161 pruebas JVM, 0 fallos, incluida `V10UiRegressionTest` que
  audita sobre el código real la superficie directa, la ausencia de configuración de
  imagen, la recuperación de arranque, los selectores de importar/exportar, el nombre
  de la app y las fuentes de puntuación.
