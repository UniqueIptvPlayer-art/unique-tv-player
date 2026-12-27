# Unique IPTV Player 1.9.1 — mando a distancia en fichas y reproductor

Paquete: `com.jyan.nebulatv` · `versionName 1.9.1` · `versionCode 15` (el anterior era 1.9.0 / 14).
Es una **actualización** de la app ya instalada: no cambia el `applicationId`, ni Room, ni los
ajustes guardados, así que se conservan listas, credenciales, favoritos y progreso.

## Qué fallaba

1. **Ficha de película (cartulina)**: al abrirse, el foco de Compose caía en un elemento sin
   resalte (la «✕» de cerrar o el póster), y la petición de foco inicial se hacía desde fuera del
   diálogo, donde fallaba en silencio. Resultado: el mando no mostraba ninguna selección y
   ←/→ parecían no hacer nada.
2. **Ficha de serie**: las pestañas de temporada (T1, T2…) eran una fila fija de botones sin
   desplazamiento (con muchas temporadas se salían de pantalla) y sin foco inicial fiable.
3. **Reproductor interno**: ←/→ solo mostraban los controles y a los 3 s la barra se ocultaba
   **mientras se navegaba por ella** (la navegación no reiniciaba el contador), perdiendo el foco.
   La primera pulsación se gastaba en mostrar los controles.
4. **Diálogos del reproductor** (audio, subtítulos, guía, calidad, más opciones…): el resalte
   aparecía solo tras una segunda pulsación, porque el foco inicial no llegaba a la ventana.

## Qué se ha hecho

- **Selección propia por índice** en lugar de depender de dónde caiga el foco de Compose. La
  pantalla decide qué botón está seleccionado y lo dibuja siempre con un resalte muy visible:
  relleno blanco, texto oscuro, borde azul grueso, escala y sombra.
- **Ficha de película** (`VodDetailDialog.kt`): ←/→ pasan entre *Reproducir*, *Favoritos* y
  *Volver*; **OK** acciona el seleccionado; ↑/↓ desplazan la sinopsis; ATRÁS cierra. La «✕» solo
  responde a ratón/táctil. Se ignora la repetición de OK y el OK que abrió la ficha.
- **Ficha de serie** (`CatalogScreen.kt → SeriesDetail`): ←/→ entre botones y entre pestañas de
  temporada (la fila se desplaza sola); ↓/↑ cambian de zona (acciones → temporadas → episodios)
  y recorren los episodios con auto-scroll; **OK** acciona el botón, elige la temporada o
  reproduce el episodio resaltado. ← en el primer elemento devuelve el foco al panel lateral.
- **Reproductor interno** (`PlayerScreen.kt`): la barra inferior es ahora una lista de botones
  con índice. ←/→ entran en la barra (en ▶/❚❚) y pasan de botón en botón; **OK** ejecuta el
  botón resaltado; ↑ devuelve el control al vídeo; ↓ baja a la barra. La barra permanece
  visible mientras se navega (7 s desde la última pulsación). Sin selección en la barra, OK
  sigue pausando/reanudando y ↑/↓ siguen cambiando de canal en TV en vivo.
- **Diálogos** del reproductor y de acciones largas (`autoFocusFirst`): llevan el foco al primer
  botón al abrirse, con reintentos, para que el resalte se vea desde el principio.
- `SharedVideo.kt`: la vista nativa de vídeo se marca como no focusable para que nunca capture
  las teclas del mando.
- Nuevos componentes comunes en `ui/components/TvVirtualFocus.kt`
  (`tvVirtualFocus`, `TvSelectButton`, `autoFocusFirst`).

## Ficheros modificados

- `app/build.gradle.kts` (versionCode 15, versionName 1.9.1)
- `ui/components/TvVirtualFocus.kt` (nuevo)
- `ui/components/VodDetailDialog.kt`
- `ui/components/Widgets.kt` (solo `TvActionDialog`: foco inicial)
- `ui/components/SharedVideo.kt` (vista nativa no focusable)
- `ui/screens/CatalogScreen.kt` (solo `SeriesDetail` + imports)
- `ui/screens/PlayerScreen.kt` (barra, teclas, diálogos)

## Lista de comprobación en el dispositivo

1. Películas → pulsar OK en una cartulina: debe verse **Reproducir** resaltado; → pasa a
   *Favoritos*, → a *Volver*; ← retrocede; OK acciona; ATRÁS cierra.
2. Series → abrir una serie: ← → entre Reproducir/Favoritos/Volver; ↓ a las pestañas T1…Tn;
   ← → cambian de pestaña; OK elige la temporada; ↓ baja a los episodios; OK reproduce.
3. Reproductor interno (película y canal): ← o → muestra la barra con ▶/❚❚ resaltado; seguir
   con ← → recorre los botones **sin que la barra se oculte**; OK acciona; ↑ vuelve al vídeo.
4. Abrir Audio / Subtítulos / Calidad / Más opciones: el primer botón aparece resaltado nada
   más abrir y ↑/↓ lo mueven.
5. Tras instalar sobre la versión anterior: listas, credenciales Xtream/M3U, favoritos y
   progreso siguen ahí.

## Nota

Este código se ha revisado pero **no se ha podido compilar en el entorno donde se editó** (sin
Android SDK ni red). La primera compilación real es la de opencode; si aparece algún error de
compilación, debe corregirse de forma mínima en los ficheros de la lista anterior, sin cambiar
el comportamiento descrito.
