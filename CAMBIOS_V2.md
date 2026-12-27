# NebulaTV V2 — motor progresivo de carga y guardado

Versión: **1.6.0** (`versionCode 8`) · Paquete: `com.jyan.nebulatv`

Este documento resume el rediseño completo del camino de datos del catálogo:

```
INTERNET → PARSER PROGRESIVO → BUFFER LIMITADO → ROOM STAGING
         → VALIDACIÓN → ACTIVACIÓN → CONSULTAS PAGINADAS → UI
```

## 1. Generaciones de catálogo (integridad)

- Nuevas tablas Room:
  - `catalog_generations`: `generation_id`, `playlist_id`, `content_type`, `status`,
    `started_at`, `finished_at`, `items_received`, `items_saved`, `batches`,
    `error`, `validation`.
  - `catalog_active`: puntero por lista y tipo de contenido
    (`playlist_id`, `content_type`, `generation_id`, `activated_at`).
  - `catalog_items`: clave primaria `(playlist_id, generation_id, type, item_key)`.
- Estados: `PENDING`, `DOWNLOADING`, `VALIDATING`, `COMPLETED`, `FAILED`, `CANCELLED`.
- La generación anterior **sigue activa** durante toda la descarga. Los datos nuevos
  se escriben en staging y solo se publican al validar el recuento real en la base.
- La transacción de activación es corta: cambio de estado + puntero. Nunca incluye
  la descarga ni la limpieza de la generación vieja.
- Un fallo, cancelación, error de Room, JSON truncado o cierre inesperado elimina
  **solo** el staging y conserva el catálogo anterior.
- Recuperación al arrancar (`CatalogRecovery`): las generaciones a medias se marcan
  como fallidas y se borran; los punteros huérfanos se eliminan; si falta el puntero
  y la última generación terminó completa, se reactiva.
- Migración real `2 → 3`: el catálogo existente se copia a una generación
  `migrated-…` completada y activada. Se eliminó `fallbackToDestructiveMigration`.
  Los JSON de playlists, credenciales y URLs no se tocan.

## 2. Parsers progresivos

### Xtream
- `XtreamApi.streamCatalog()` entrega cada elemento por callback (`onItem`) según
  se decodifica, sin `ArrayList` del catálogo completo en el flujo principal.
- Decodificación JSON por elementos (`decodeToSequence<JsonObject>`).
- Detecta HTTP no 200, cuerpo vacío, respuesta no JSON, JSON truncado y bytes
  sobrantes después del documento.
- CCTV, películas y series se procesan como secciones independientes; una sección
  fallida no se activa aunque las demás terminen.
- Cierre de stream y conexión (`use`), cancelación del `Call` de OkHttp al
  cancelarse la corrutina.

### M3U
- `M3uParser.streamReader()` / `streamUrl()` / `streamUri()` leen línea a línea y
  emiten cada elemento al completarse.
- Conserva `EXTINF`, `tvg-id`, `tvg-name`, `tvg-logo`, `group-title`, URL,
  `catchup`, user-agent/referrer, metadatos y clasificación (TV/película/serie).
- Una línea mala genera aviso y continúa; no descarta el resto de la lista.
- Cabecera `url-tvg` se propaga como URL de EPG de la lista.

## 3. Buffer y escritura en Room

- Buffer configurable de **300 filas** (`CatalogDbStore.BATCH_SIZE`).
- Cada lote es una transacción corta (`insertItems`) en `Dispatchers.IO`; después
  se libera el buffer y se aplica backpressure natural entre parser y base.
- Duplicados: `INSERT OR REPLACE` con la clave por generación e identidad del
  elemento; elementos idénticos se guardan una sola vez.
- La serialización (`CatalogRowMapper.rowFor`) se ejecuta en el motor; un tipo no
  soportado o un fallo de serialización **aborta** la generación, nunca se descarta
  la fila en silencio.
- Índices por generación/tipo, nombre, país, grupo, categoría y clave de elemento.
- Limpieza de la generación anterior solo después de activar la nueva.

## 4. Consultas paginadas (sin `dao.all()` para el catálogo)

- `CatalogDao` expone `pageLive`, `pageVod`, búsquedas y agregados con
  `LIMIT/OFFSET` y filtros por lista activa, categoría, país, grupo, favoritos y
  texto.
- Conteos y listas de categorías/países/géneros/años se calculan con SQL agregado.
- `AppRepository` publica `catalogVersion` y APIs suspendidas; las pantallas
  cargan metadatos una vez y elementos de forma incremental:
  - TV en vivo: grupos + páginas de 300 canales.
  - Películas/Series: países, categorías y páginas de VOD.
  - Búsqueda: consultas limitadas con debounce.
  - Favoritos: `itemsByIds` en el orden del perfil.
  - Inicio: previews acotados (40 canales, 60 películas/series).
  - EPG: preview de 150 canales + guía por ventana temporal.
  - MultiView: preview según número de participantes.
  - Reproductor: resolución por ID y ventana de canales para zapping.
  - Editor de bloques: paquetes por lista sin construir el catálogo completo.
- Ningún `StateFlow` mantiene simultáneamente las listas completas de TV,
  películas y series.

## 5. Progreso real en la interfaz

`CatalogProgressOverlay` (visible sobre cualquier pantalla mientras hay carga)
muestra, tomado directamente del motor:

- nombre de la lista y tipo de conexión;
- sección actual (TV, películas, series, M3U, EPG, finalizando);
- estado de la generación y etiqueta;
- elementos recibidos y guardados, lotes completados;
- tiempo transcurrido, elementos/s y bytes/s cuando el servidor informa tamaño;
- validación, errores y avisos;
- si el catálogo anterior sigue disponible.

No hay porcentajes ni velocidades simuladas.

## 6. Cancelación y errores

- `CatalogService.cancel()` cancela el job: se corta la lectura de red, se cierra
  la conexión, se cancelan escritores pendientes y se borra el staging
  (`NonCancellable` para que la limpieza termine aunque el job esté cancelado).
- Se conserva el catálogo activo y se muestra el resultado (cancelado o error).
- Reintentos solo para errores transitorios de red con backoff exponencial; los
  errores permanentes (401/403, formato inválido, JSON truncado) no se reintentan.
- `OutOfMemoryError` se trata como fallo de memoria sin activar nada.

## 7. Pruebas

38 pruebas JVM en `app/src/test`:

- `CatalogGenerationEngineTest` (10): lotes de 300, activación solo al completar,
  rollback por fallo de escritura, generación vacía, cancelación, duplicados,
  misma identidad en dos listas distintas, recuperación tras cierre inesperado,
  puntero huérfano, validación por recuento.
- `CatalogRowMapperTest` (5): serialización canal/VOD, tipo no soportado,
  payload corrupto, clasificación y claves normalizadas.
- `M3uStreamingTest` (8): 5.000 elementos emitidos antes de leer todo, metadatos,
  metadatos incompletos, línea mala continúa, clasificación, lista vacía, fallo de
  red a mitad, cancelación.
- `XtreamStreamingTest` (8): catálogo pequeño/grande, JSON truncado, respuesta
  vacía, HTTP 401 sin reintento, red cortada, respaldo por categoría, cancelación.
- `ArchitecturePaginationTest` (6): el DAO pagina y no expone `all()` de catálogo,
  pantallas sin listas completas, uso de APIs paginadas, progreso real, favoritos
  intactos y motor con staging/parsers progresivos.
- `LoadProbeTest` (1): carga reproducible de 30.000 M3U y 30.000 Xtream con
  escritura SQLite por lotes.

Resultados y métricas en `PRUEBAS_Y_RESULTADOS.md`.
