# Cambios de esta revisión

## Carga de listas (el problema de "no descarga / no carga bien")
- **Xtream: todos los canales caían en la categoría "General".** El panel solo envía `category_id`; ahora se resuelve el nombre con `get_*_categories`. Sin esto no había forma de agrupar por país.
- **Xtream: si fallaba películas o series, fallaba toda la lista.** Ahora cada sección es independiente y se descargan en paralelo.
- **Xtream: comprobación previa de la cuenta** (credenciales erróneas / caducada) con mensaje claro.
- **Xtream: carga de 30 series una a una** durante la sincronización (muy lenta). Ahora los episodios se piden al abrir la serie.
- **"Cargar episodios" nunca funcionaba**: el id de lista es un UUID con guiones y se cortaba en el primer guion.
- **`catchup` salía activo en todos los canales** (comparaba con "0" y el campo suele no venir).
- **M3U:** se leía el archivo entero en memoria (OOM en listas grandes), sin timeouts ni User-Agent, y el nombre se cortaba en comas dentro de `group-title`. Ahora se lee línea a línea.
- **M3U:** ids duplicados (`tvg-id` repetido en HD/SD) podían romper las listas; ahora son únicos.
- **M3U:** las películas y series del propio M3U (`/movie/`, `/series/`) ahora van a Películas y Series.
- **Guardado:** dos guardados simultáneos escribían el mismo `.tmp` y podían corromper el JSON (lista perdida al reiniciar). Ahora hay un candado.
- **Arranque:** la primera actualización automática esperaba 30 minutos; ahora es al abrir. Las listas guardadas por la versión anterior se vuelven a descargar solas una vez.
- **Cabecera User-Agent vacía** en M3U/Xtream (muchos servidores la rechazan).

## EPG (guía)
- El lector XMLTV leía mal las fechas (atributos leídos al cerrar la etiqueta) y se desincronizaba tras el primer programa.
- Ahora se descarga el XMLTV del propio panel Xtream si no hay URL, solo para los canales que usas y una ventana de tiempo, y admite `.gz`.
- La guía se asocia por `tvg-id`/`epg_channel_id`, no solo por id interno.

## Interfaz
- **TV en vivo por bloques de país:** cada país es un bloque con sus géneros, *Películas* y *Series*. OK sobre el país lo despliega.
- **Películas y Series:** columna de países a la izquierda, categorías y orden con desplazamiento horizontal (antes se salían de pantalla), y cabeceras por país en la vista "Todos".
- La pantalla de TV en vivo **no se actualizaba** al terminar la descarga (no observaba las listas).
- La selección con el mando **se salía de la pantalla**; ahora la lista sigue al cursor.
- La vista previa abría una conexión por cada canal al recorrer la lista; ahora espera 0,6 s (evita el límite de conexiones del proveedor).
- Anchos de columna adaptables (antes la vista previa quedaba minúscula en pantallas de 960 dp) y se quitó el texto fijo "20:00 - 21:00 / 36 min".
- El país se detecta por prefijo de categoría (`ES |`, `[FR]`, `UK -`), `tvg-country`, sufijo del `tvg-id` o nombre del país. Lo que no se reconoce va a "Otros países". Orden: España primero, resto alfabético, "Otros países" al final.

## Compilación
- `gradle.properties` tenía `android.aapt2FromMavenOverride=/opt/aapt2-arm/aapt2` (ruta de tu equipo de compilación): **rompía cualquier otra compilación**. Eliminado.
- Añadido `.github/workflows/build-apk.yml` para compilar desde GitHub Actions.
- Manifiesto: quitados `RECORD_AUDIO` y `REQUEST_INSTALL_PACKAGES` (sin uso) y `allowBackup`.

## Pendiente / no tocado
- Stalker/MAG: implementación básica (sin paginación ni validación de cuenta).
- No se ha podido compilar ni probar en un dispositivo en este entorno.

---

# Segunda revisión

## Película y series que no cargaban
- Si el JSON del proveedor llegaba cortado o con un elemento roto, se perdía **toda** la sección (y no se avisaba). Ahora se conserva lo leído.
- Si falla Canales, Películas o Series, el aviso de carga lo dice con el motivo (⚠ Películas: …) y muestra el progreso mientras descarga.
- `largeHeap` activado y sinopsis recortadas a 300 caracteres para evitar quedarse sin memoria con listas enormes.
- Los bloques bloqueados ahora también se aplican a Películas y Series.

## Editor de bloques (Listas → Bloques)
- Pantalla propia con **paquetes** (categorías) de TV, Películas y Series, cada uno con interruptor ON/OFF.
- Botones **Bloquear todos**, **Desbloquear todos**, **Bloquear los mostrados** y **Activar los mostrados**.
- Filtros por tipo y por país: bloquea todo, filtra un país o un tipo y pulsa "Activar los mostrados".
- Los bloqueos antiguos (PAÍS/GÉNERO) se convierten solos al nuevo formato.

## Audio
- **Vista previa sin sonido:** se silenciaba a propósito; ahora suena.
- **"Error de códec de audio":** activado el decodificador alternativo; si el canal falla, se prueba otra pista de audio y, si no hay ninguna compatible, el vídeo sigue sin audio con un aviso (en lugar de romperse).
- Límite: no se pueden decodificar códecs que el equipo no trae (AC3/EAC3/DTS en algunos modelos). En esos canales usa "Reproductor externo".

## Pantalla completa y reproductor externo
- **Doble clic** sobre un canal abre pantalla completa (y OK con el mando).
- Al pasar de la vista previa a pantalla completa ya no se reconecta el canal.
- **Reproductor externo:** se perdía la URL al montar el intent y el decodificador interno seguía ocupado. Ahora se libera el reproductor interno, se prueba VLC/MX/MPV/Kodi y, si falla, se muestra un aviso en vez de cerrar la app. Está en **Más ⋯ → Reproductor externo** dentro del reproductor.

## Interfaz de TV y reproductor
- TV en vivo: el vídeo ocupa toda la pantalla y los bloques/canales son paneles translúcidos encima (sin la barra lateral).
- Reproductor: cabecera mínima (título, programa, hora) y barra inferior compacta; lo demás (PiP, grabar, opciones, externo, salir) está en **Más ⋯**.

---

# Tercera revisión (1.2.0)

- **Audio Dolby real:** añadido decodificador **FFmpeg** (NextLib media3ext) para AC3/EAC3/DTS/TrueHD. El sistema sigue teniendo prioridad; FFmpeg entra cuando el TV no puede. Se mantiene el reintento de pista de audio y el aviso si ninguna es compatible.
- **Carga secuencial:** canales → películas → series, con reintento automático por sección. Evita que el proveedor corte VOD/Series cuando se piden tres listas a la vez (límite de conexiones).
- **Bloqueo de paquetes:** el editor ya permite **Bloquear todos** y activar solo los que interesan; los bloqueos se aplican a TV, películas y series.
- **Vista previa con sonido** y **reproductor externo sin cierres** (se detectan VLC/MX/MPV/Kodi instalados y se avisa si no hay ninguno).
