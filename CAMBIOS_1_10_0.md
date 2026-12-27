# Unique IPTV Player 1.10.0 (versionCode 17) — actualización sobre 1.9.2

Mismo `applicationId` (`com.jyan.nebulatv`), sin cambios de Room ni de ajustes: conserva listas,
credenciales y favoritos **si se firma con la misma clave**.

> ⚠️ Escrito sin compilar ni probar en dispositivo. La primera compilación es la de opencode.

| Petición | Causa encontrada | Cambio |
|---|---|---|
| Listas al instante | Al arrancar todo esperaba a Room, más una pantalla de inicio de 900 ms | Foto de lo último visto (`UiSnapshotStore`) pintada al abrir; Room refresca detrás. Sin pantalla de inicio |
| Contador de favoritos | TV sumaba favoritos de películas, series y canales que ya no existen | Solo cuentan canales existentes; Películas/Series muestran su número |
| Anterior/siguiente lentos o sin respuesta | El zapping consultaba la base al pulsar; el ratón solo resaltaba, OK actuaba sobre otra cosa | Vecinos precargados, clic al pulsar, el botón bajo el ratón queda seleccionado |
| Destellos tras doble clic | La capa de vídeo soltaba y reenganchaba la superficie en cada recomposición | Eliminado; la vista retirada suelta el reproductor (causa probable, verificar en la caja) |
| Atrás / clic derecho no salen | Con vista ampliada, el primer Atrás solo cerraba la ampliación, invisible en el reproductor | Sale a la primera, actúa al pulsar y no se ejecuta dos veces |
| Mando en diálogos (subtítulos) | Cada botón tenía dos focos; el diálogo no cabía en pantalla | Un solo foco; subtítulos y audio son una lista ↑/↓, OK, ←/→ |
| Buscador | Las películas se reproducían al pulsar y se perdían los resultados | Ficha primero, resultados y posición conservados, solo pestañas TV / Películas / Series activables |
| Doble clic en Películas | Solo ocultaba el carril | 1.º oculta el carril; doble clic en una categoría oculta las categorías; Atrás/clic derecho deshace un paso |
| Actualizaciones visibles | La tarea periódica usaba el mismo flujo que la manual | En silencio: sin ventana ni avisos. Se aplaza si se está reproduciendo |

También: se corrige un acceso a ExoPlayer desde un hilo secundario en `CatalogWorker` y se admiten
`BUTTON_A`/`BUTTON_SELECT` como OK.

Se quitan del buscador los filtros de género, año y A-Z.

## Pruebas en la caja
1. Cerrar y abrir: TV y Películas aparecen ya pintadas.
2. 3 canales favoritos → «3 canales».
3. Pantalla completa: ⏮/⏭ con OK y con clic; clic derecho y Atrás salen a la primera.
4. Subtítulos con el mando: ↑/↓ y OK.
5. Buscar, abrir ficha, volver: siguen los resultados.
6. Doble clic PELÍCULAS → doble clic categoría → Atrás → Atrás.
7. Con actualización automática pendiente y la app sin reproducir: no aparece ninguna ventana.
