# NebulaTV Box 1.4.0 — cambios

> **Estado de la verificación:** compila con `./gradlew assembleDebug` (Android SDK 35, JDK 17).
> La prueba física en el X88 PRO 13 queda pendiente porque este entorno no tiene ese equipo conectado.
> El APK entregado está firmado (esquema v2) y declara `versionName 1.4.0` / `versionCode 6`.

## Lista de cambios archivo por archivo

### Entrega 1 — carga de listas, películas y columna izquierda
| Archivo | Cambio |
|---|---|
| `data/NetErrors.kt` (nuevo) | Errores comprensibles (sin internet, URL incorrecta, servidor caído, usuario/contraseña, lista vacía, formato no válido, HTTPS) y reintentos 1 s/2 s/4 s solo para fallos transitorios. |
| `data/CatalogService.kt` | Reintentos; no pisa la lista guardada si llega vacía o falla; avisa "Sin conexión" y mantiene la lista guardada; `test()` usa los mismos mensajes. |
| `data/XtreamApi.kt`, `data/M3uParser.kt` | Timeout de lectura 60 s y tope total 10 min (antes 180 s / sin límite); HTTP con código tipado; el M3U se valida (una página HTML de error ya no se "carga"). |
| `data/AppRepository.kt` | `loadAll()` publica una sola vez (antes reconstruía el catálogo 3 veces); no recalcula el país de 240.000 elementos en cada arranque; nuevos estados `ready` y `catalogBuilding`; desfase horario de la guía aplicado al leer. |
| `ui/screens/CatalogScreen.kt` | Filtrado/orden **fuera del hilo principal** (causa probable de la pantalla en blanco); estado "Cargando…"; auto-scroll al borde; indicadores de más contenido. |

### Entrega 2 — reproductor
| Archivo | Cambio |
|---|---|
| `player/NebulaPlayerManager.kt` | Passthrough real (OFF = PCM), Auto Frame Rate real, buffer 3–30 s con tope de memoria, calidad por defecto, idioma de audio/subtítulos, subtítulos por defecto, watchdog también en directo, `applyQuality()`. |
| `ui/components/SharedVideo.kt` (nuevo) | **Una única vista de vídeo** para toda la app (vista previa y pantalla completa). Se redimensiona, nunca se recrea. |
| `ui/AppRoot.kt` | Aloja la capa de vídeo; carril con foco visible y Ajustes siempre accesible; "siguiente canal" automático real; actualización automática del EPG real. |
| `ui/screens/PlayerScreen.kt` | Ya no crea su propio `PlayerView` ni pinta fondo negro. |
| `ui/screens/Playback.kt` | El modo "Reproductor externo" abre VLC / MX / MPV / Kodi de verdad. |
| `player/RecordingManager.kt` | Carpeta USB real (con aviso si no hay USB). |
| `IptvApp.kt`, `data/model/Models.kt` | `videoHost`, `app` público; ajustes nuevos (`hiddenGroups`, idiomas, subtítulos). |

### Entrega 3 — diseño, mando y ajustes
| Archivo | Cambio |
|---|---|
| `ui/screens/LiveTvScreen.kt` (reescrito) | Disposición de las fotos: grupos, vista previa, ficha del programa, cabecera de horas, guía con línea de hora actual y celdas "Sin información". Mando completo, ratón, doble clic, auto-scroll al borde, precarga del canal vecino. |
| `ui/screens/SettingsScreen.kt` (reescrito) | Panel "Opciones" (General, Listas, EPG, Apariencia, Reproducción, Mando a distancia, Control parental, Otro, Sobre). 100 % con mando. |
| `ui/components/EdgeScroll.kt` (nuevo) | Detector reutilizable de cursor en el borde. |

## Tabla de verificación de ajustes
"Cómo lo comprobé" = lectura de código y de firmas del APK; **no** prueba en un equipo real.

| Ajuste | Qué debería hacer | Antes | Ahora | Cómo lo comprobé |
|---|---|---|---|---|
| Audio passthrough | ON: enviar AC3/EAC3/DTS por HDMI; OFF: decodificar a PCM | Se guardaba, no hacía nada | `NebulaRenderersFactory.buildAudioSink` (ON = capacidades HDMI del equipo; OFF = `DEFAULT_AUDIO_CAPABILITIES`) | `buildAudioSink`, `setAudioCapabilities` y `NextRenderersFactory` abierta, confirmados en el dex |
| Auto Frame Rate | ON: cambia la frecuencia si es sin corte; OFF: nunca | Sin efecto | `setVideoChangeFrameRateStrategy` ONLY_IF_SEAMLESS / OFF | método presente en `ExoPlayer` (dex) |
| Tamaño del buffer | 3–30 s | Solo 3, 5, 10 | 5 niveles + tope de bytes | lectura de `buildPlayer` |
| Calidad por defecto | Limitar resolución | Sin efecto | SD 576 / HD 720 / FHD 1080 / AUTO y 4K sin tope | `capVideoHeight` + `applyQuality` |
| Idioma audio / subtítulos | Pista preferida | No existía | `setPreferredAudioLanguage/TextLanguage` | métodos presentes en el dex |
| Subtítulos por defecto | Activar/desactivar | No existía | `setTrackTypeDisabled(TEXT)` | lectura |
| Descodificador / Aceleración HW | Elegir descodificador | Ya funcionaba | Igual; reconstruye el reproductor al cambiar | lectura |
| Límite 1080p, Anti-freeze | Limitar / reconectar | Anti-freeze no actuaba en directo | Detecta congelación también en directo | lectura de `startWatchdog` |
| Reproductor interno/externo | Abrir en VLC/MX/MPV/Kodi | Sin efecto | `ExternalPlayer.launch` desde `playChannel/playVod` | lectura |
| Siguiente canal automático | Saltar al fallar | Solo mostraba un aviso | `player.play(next)` | lectura de `onFatalError` |
| Número de canal | Mostrar/ocultar | Sin efecto | Lo respeta la guía | lectura |
| Tamaño del texto de la guía | 3 tamaños | Sin efecto | Escala toda la guía | lectura |
| Horas visibles en la guía | 2–4 h | Sin efecto | Ventana de la guía | lectura |
| Desfase horario | Mover horas de la guía | Sin efecto | Se aplica al leer (instantáneo) | `programsFor` / `shifted` |
| Actualización automática del EPG | Cada N horas | Texto fijo "6 h" | Bucle con el valor elegido | lectura de `AppRoot` |
| Carpeta de grabaciones USB | Grabar en USB | Sin efecto | `recordingsDir()` con aviso si no hay USB | lectura |
| Velocidad de rueda del ratón | Escalar la rueda | Funcionaba | Igual | `wheelDelta` |
| Clic derecho = Atrás | Atrás en reproducción | Funcionaba | Igual | lectura |
| Gestionar grupos | Ocultar grupos de TV | No existía | Conmutador por grupo | lectura |
| PIN de la app | Guardar/quitar PIN | Guardaba | Guardar y quitar | lectura |

**Eliminados por no poder aplicarse:** "Tamaño del cursor" (el cursor lo dibuja Android, no la app) y "Tema oscuro" (solo había un valor).

## Cómo probar
1. **Mando:** ↑/↓ recorre, ←/→ cambia de zona o mueve la guía 30 min, OK abre pantalla completa, Atrás vuelve, ★/Menú favoritos. Desde la columna de grupos, ← pasa al carril de iconos (⚙ Ajustes siempre visible).
2. **Fibrilación:** abre un canal desde la vista previa a pantalla completa y vuelve: debe verse sin parpadeo ni reconexión. Si aun así tiembla en tu caja, prueba con "Auto frame rate" desactivado (ya es el valor por defecto) y con Aceleración por hardware activada.
3. **Auto-scroll:** acerca el ratón al borde derecho/izquierdo (guía y categorías) o inferior/superior (listas): se desplaza solo, suave.
4. **Listas:** desconecta la red y abre la app: debe verse la lista guardada con aviso "Sin conexión". Pon una URL mala: mensaje concreto.

## Lo que NO está hecho o no es 100 % igual a las fotos
- **No hay APK compilado** (ver arriba).
- **Idioma de la interfaz:** la app está en español con textos fijos; no hay selector de idioma de interfaz (hacerlo bien exige pasar todos los textos a recursos). Sí hay idioma de audio y de subtítulos.
- **Logo "tv" y nombre TiviMate:** no se copian; la disposición, colores y comportamiento sí.
- **Colores:** tomados de fotos hechas con móvil a la pantalla; son aproximados.
- **Pantalla "Guía EPG" independiente** (`EpgScreen`) se mantiene como estaba; la guía principal ahora está en TV en vivo.
- **Limpieza de código muerto y logs:** solo la hecha en los archivos tocados. Contraseñas Xtream siguen guardadas en los datos de la app, como antes.
- **Miniatura en otras pantallas:** ahora es un aviso "Reproduciendo…" sin vídeo (una sola vista de vídeo evita la fibrilación).
- **Rendimiento (<2 s de arranque, +10.000 canales):** el diseño lo favorece (carga única, cálculo fuera del hilo principal, listas perezosas) pero **no está medido**.


---

# 1.3.1 — corrección del cierre al abrir TV en vivo

El informe de fallo mostraba `java.lang.VerifyError` en `LiveTvScreenKt.LiveTvScreen`: el método compuesto era demasiado grande y el verificador de Android 13 rechazaba una copia del `Composer`. Se dividió la pantalla en composables pequeños (`GroupPane`, `PreviewPane`, `TimeHeader`, `ChannelGuide`) para reducir el método y los registros. Sin cambios visuales ni de comportamiento.

---

# 1.4.0 — persistencia definitiva, EPG, ficha de película y reproductor

## Decisión de ingeniería
Se repara la base existente (no se reconstruye): la arquitectura ya separa datos, parser, catálogo, reproductor y pantallas. Los fallos eran causas concretas, no un diseño inservible.

## Persistencia (listas que ya no desaparecen)
- `data/JsonStore.kt`: escritura atómica real (temporal + `fsync`), copia `.bak` antes de sustituir, lectura automática de la copia si el principal está corrupto y restauración de la copia buena.
- `data/AppRepository.kt`: los datos pesados (`pldata_<id>.json`) se separan de los ajustes (`plmeta_<id>.json`). Cambiar un bloque ya no reescribe canales/películas/series.
- El manifiesto y la lista de listas activas se escriben al final; si el proceso muere antes, `loadAll()` recupera los archivos `plmeta_`/`pldata_`.
- `loadAll()` es idempotente, no se repite al rotar/recrear la actividad, escanea archivos huérfanos y conserva la última lista válida.
- Se guardan las listas activas al añadir/importar; se conservan `blockedBlocks` al editar una lista.
- `MainActivity.onStop()` espera brevemente (`flush`) a que la última lista y la caché EPG queden escritas.
- `CatalogService`: si una sección Xtream/M3U falla o vuelve vacía, se conserva la sección anterior; solo se reemplaza lo que llegó válido. Estado visible: “Cargando desde caché”, “Actualizando…”, “Sin conexión…” y “Mostrando lista guardada”.

## EPG
- `M3uParser`: captura `url-tvg` / `x-tvg-url` de la cabecera M3U y `tvg-name` de cada canal.
- `data/XmlTvParser.kt`: parseo por streaming, nombres de canal XMLTV, alias normalizados (`name:<nombre>`), filtro por ventana temporal y coincidencia por `tvg-id` → `tvg-name` → nombre visible.
- `AppRepository.programsFor`: busca por id interno, epg-id, tvg-name y nombre normalizado.
- `LiveTvScreen`: muestra programa actual, siguiente, horario y progreso; “Sin información de programación” cuando falta.
- `EpgScreen`: usa la misma asociación y muestra actual/siguiente por canal.

## Películas
- `ui/components/VodDetailDialog.kt` (nuevo): ficha con póster, título, sinopsis completa, año, género/categoría, duración, calidad, valoración y botón Reproducir.
- Un solo clic abre la ficha; no reproduce. Se cierra con X, Cerrar o tocando fuera. Doble clic sigue reproduciendo directamente.
- Descripción ausente: “Sin descripción disponible”. Aplicado en catálogo y en Inicio.

## Reproductor
- Controles compactos (48 dp de área táctil, iconos/texto 11–12 sp), fondo semitransparente, autoocultado a los 3 s y reaparición al tocar o mover el ratón.
- `VideoSeekBar`: arrastre con ratón/táctil, tiempo exacto `45:32 / 1:52:10`, indicador de arrastre; doble toque izquierda/derecha = −10 s/+10 s y aviso flotante con el tiempo resultante.
- Mando: ←/→ = ±10 s en VOD; botones −10 s/+10 s; el resto de funciones se mantiene.
- Pestaña **Info**: título, descripción, resolución actual, códec, bitrate si existe, duración total y tiempo restante (`MediaInfo` desde ExoPlayer).
- Pestaña **Calidad**: AUTO/4K/1080p/720p/480p/360p según variantes reales; cambia de pista sin reiniciar y conserva la posición.
- `PlayItem` lleva descripción/póster para la ficha de información.

## Pestañas desplazables
- `ui/components/HorizontalTabs.kt` (nuevo): arrastre táctil, rueda del ratón, flechas visibles ◀/▶ y relleno final para que ninguna pestaña quede cortada.
- Aplicado a la fila de listas del editor, tipos de cuenta, bloqueo por tipo/país y acciones masivas.

## Verificación
- `./gradlew assembleDebug` correcto con el SDK/ARM64 indicado.
- No se pudo probar en el equipo físico desde este entorno; la verificación es de compilación, lectura de código y contratos de Media3/Compose.
