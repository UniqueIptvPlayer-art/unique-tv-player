# Unique IPTV Player 1.9.2 — Cine solo con lo habilitado, mando en las barras y scroll que se conserva

Paquete: `com.jyan.nebulatv` · `versionName 1.9.2` · `versionCode 16` (el anterior era 1.9.1 / 15).
Es una **actualización** de la app instalada: no cambia el `applicationId`, ni Room, ni los ajustes
guardados, así que se conservan listas, credenciales, favoritos y progreso.

> ⚠️ Estos cambios se escribieron **sin poder compilar ni ejecutar** (el entorno donde se
> prepararon no tiene SDK de Android ni red). La primera compilación real es la de opencode:
> si falla, corregir con el cambio mínimo y lanzar otra vez `tools/build_and_deliver.sh`.

## 1. Cine solo muestra lo habilitado

### Qué fallaba
- **Bloques ocultados o bloqueados que se colaban.** En `AppRepository` el filtro de visibilidad
  se aplicaba sin saber de qué lista era cada bloque: lo ocultado «solo para la lista X»
  (clave `lista::grupo`) se ignoraba en el listado y en las categorías, y los bloqueos del Editor
  de categorías se **unían entre todas las listas** (un bloqueo en una lista afectaba al mismo
  nombre en otra, y no al revés).
- **Catálogo entero cuando «no había categoría».** `vodPage/vodCount` con `rawCategories = null`
  devolvían TODO el catálogo (con lo oculto y lo bloqueado). Eso ocurría al entrar y, sobre todo,
  **al volver de la ficha o del reproductor**: la primera carga se hacía con las categorías aún
  vacías y, como el listado no se volvía a pedir al llegar las categorías, se quedaba así.
- **Listas «fantasma».** La columna LISTAS y las secciones del listado mostraban todas las listas
  activas aunque no tuvieran ya nada visible (todos sus bloques ocultos/bloqueados).
- **Favoritos y Vistos recientes** mostraban películas de bloques ocultados o bloqueados.

### Qué se ha hecho
- `AppRepository.kt`: `vodVisibility(series)` es la regla única `(categoría, lista) → visible`
  (bloqueo del Editor **de esa lista** + oculto global + oculto `lista::grupo`, también para el
  grupo sin nombre). `blockedVodFor(series, listaId)` sustituye a `blockedVod(series)`.
  `visibleVodRaw()` nunca devuelve «el catálogo entero»: con reglas, devuelve las categorías visibles.
  `vodCategories`, `vodCountries`, `vodPage`, `vodCount`, `searchVod`, `searchVodInList` y
  `previewVod` consultan **lista a lista** y filtran con la regla de SU lista.
  `itemsByIds(ids, hideBlocked = true)` se usa en Favoritos/Vistos de Cine y Series.
- `CatalogScreen.kt`: `visibleLists` = listas habilitadas **con contenido visible**; solo esas salen
  en LISTAS y en las secciones (una sección sin películas en la categoría no pinta encabezado).
  El listado **no se pide hasta que categorías y listas están resueltas** (`categoriesReady`,
  `listsReady`) y se vuelve a pedir si cambia `rawCategories`.

## 2. Mando en las barras de la izquierda

### Qué fallaba
Las barras dependían del foco nativo de Compose: ↑/↓ saltaban según la geometría, el carril
reaccionaba distinto a OK (DPAD_CENTER vs ENTER), → mandaba siempre al buscador (no a las
cartulinas), ← volvía siempre a la primera pestaña, y al elegir Películas/TV en vivo la pantalla
nueva **robaba el foco** al carril. Además la lista de categorías es perezosa y el foco se perdía
cuando una fila salía de pantalla.

### Qué se ha hecho (misma idea que en las fichas de 1.9.1: selección por índice)
- **Carril** (`AppRoot.kt → AppRail`): es UN destino de foco con `railIndex` (6 elementos: TV EN
  VIVO, PELÍCULAS, SERIES, Buscar, Grabaciones, Ajustes). ↑/↓ cambian de elemento, **OK** lo
  acciona (el foco se queda en el carril; doble OK = vista inmersiva como antes), **→** entra en
  la pantalla (`nav.contentFocus`), ← no hace nada. Resalte: relleno blanco, texto oscuro y borde
  azul grueso (distinto de «pantalla actual», que sigue siendo azul→violeta).
  `nav.railFocused` evita que Películas/Series/TV en vivo roben el foco al carril al abrirse.
- **Barra de categorías** (`CatalogScreen.kt`): un único destino de foco con `sideIndex` sobre una
  lista plana (LISTAS · buscador · ★ FAVORITOS · ▶ VISTOS · categorías). ↑/↓ saltan cabeceras y
  mantienen la fila visible; **OK** (al soltar) acciona; **OK mantenido** abre el orden ▲/▼ de la
  categoría; **→** entra en las cartulinas (la última usada o la primera visible); **←** vuelve al
  carril. Con el buscador resaltado, OK abre el teclado de TV y el teclado físico escribe.
  Las filas ya no son focusables por sí mismas (ni `tvNeonHover`).
- **Cartulinas**: ← en la primera columna (o desde los filtros) vuelve a la barra de categorías.
- **TV en vivo**: sin cambios de lógica; solo no toma el foco si llega desde el carril.

## 3. El scroll se conserva al abrir una ficha y al volver del reproductor

### Qué fallaba
- Abrir una ficha enriquece los metadatos (`updateVodMetadata`) y eso sube `catalogVersion`, que
  recargaba el listado con **solo la primera página (120)**: la cuadrícula «encogía» y el scroll
  saltaba arriba. Lo mismo al marcar favorito o al registrar «visto» (el listado dependía de
  `favoriteList` y `recentList` aunque no se estuviera viendo Favoritos).
- Al volver del reproductor solo se recargaban 120 elementos: un scroll más profundo se recortaba.
- La orden `scrollToItem(0)` se ejecutaba también al entrar en la pantalla.

### Qué se ha hecho
- Una recarga del **mismo listado** conserva todo lo ya cargado (`loadedSignature`); un listado
  distinto parte de una página. Al volver se piden de una vez los elementos que había cargados al
  salir (`nav.movieLoaded` / `nav.seriesLoaded`) y después se repone `firstVisibleItemIndex` +
  desplazamiento (`restoring`). Favoritos/Vistos ya solo recargan cuando se está viendo ese listado.
- `scrollToItem(0)` solo ocurre en un cambio real de categoría/lista/orden/búsqueda.
- Se recuerda también Favoritos/Vistos abierto (`nav.movieSpecial` / `nav.seriesSpecial`) y, al
  volver, el foco vuelve a la cartulina exacta (reintentos hasta que esté dibujada).

## Ficheros tocados
`data/AppRepository.kt` · `ui/AppRoot.kt` · `ui/screens/CatalogScreen.kt` · `ui/screens/LiveTvScreen.kt` ·
`ui/components/MiniPoster.kt` (`onFocusChange`) · `app/build.gradle.kts` (versión) ·
`tools/build_and_deliver.sh`, `tools/estado.sh` (nuevos) · pruebas: `V192RegressionTest.kt` (nueva) y
`V10UiRegressionTest.kt` (una aserción obsoleta desde 1.9.1: `focusRequester(playFocus)` → `focusRequester(rootFocus)`).

## Cómo probarlo en la caja (X88 PRO 13)
1. **Cine filtrado**: en Ajustes oculta un bloque de películas y bloquea otro en el Editor de una
   lista; en Películas no deben salir ni en CATEGORÍAS ni en el listado ni en Favoritos/Vistos. Una
   lista con todos sus bloques ocultos no debe salir en LISTAS ni como sección.
2. **Carril**: ↓/↑ recorren los 6 elementos con el resalte blanco; OK en PELÍCULAS cambia de
   pantalla y el resalte se queda en el carril; → entra en la columna de categorías (resaltada en
   blanco); ↓/↑ la recorren; → entra en las cartulinas; ← en la primera columna vuelve.
3. **TV en vivo**: desde el carril, → entra en grupos/canales; ← en grupos vuelve al carril.
4. **Scroll**: baja varios cientos de películas, abre una ficha (cierra con Atrás) y reproduce
   otra; al volver, la cuadrícula debe estar en el mismo punto y con el foco en esa cartulina.
