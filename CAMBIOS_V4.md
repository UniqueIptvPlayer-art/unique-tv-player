# NEBULA IPTV V4 — cambios

Versión: **1.8.0** (`versionCode 10`) · Paquete: `com.jyan.nebulatv`

Actualización incremental sobre V3 (misma base de código, mismo `applicationId` y
`namespace`). Se conservan credenciales, perfiles, listas, generaciones de Room,
EPG, grabaciones, favoritos, Xtream/M3U/Stalker, actualizador y controles de
ratón/mando. La base de datos sube a la versión 4 con migración compatible.

## 1. Favoritos e historial dentro de cada sección

- El acceso **FAVORITOS** deja de ser una pestaña del raíl y una entrada del menú
  rápido; ahora vive dentro de TV, Películas y Series.
- En la barra de categorías de **TV en vivo** y en la de **Películas/Series** se
  añaden arriba, antes de las categorías reales:
  - **★ FAVORITOS**
  - **▶ VISTOS RECIENTEMENTE**
- **Vistos recientemente**: máximo **3** por tipo (TV, películas, series), por
  perfil, sin duplicados y con lo último primero. Solo se guardan identificadores
  estables (sin credenciales ni URLs) y se actualiza cuando la reproducción real
  arranca (`status.playing`), no al pulsar Play.
- Favoritos y recientes quedan **estrictamente separados por tipo**: una película
  nunca aparece en la lista de series ni un canal en la de VOD.

## 2. Favoritos de películas y series como cartulinas completas

- La lista de favoritos de VOD muestra **póster, título y descripción** en una
  tarjeta grande, en lugar de una fila de texto.
- En la barra lateral, abrir **★ FAVORITOS** muestra solo películas o solo series
  según la sección.

## 3. Vista limpia de Películas

- **Películas** queda como cuadrícula de cartulinas + navegación por categorías.
- Se elimina la cabecera superior y los chips de país («Todos los países» y
  países) en Películas. Los datos de país se siguen guardando internamente y el
  filtro por país se conserva en **Series**, que sí lo necesita.

## 4. Pantalla completa sin chip flotante

- Se elimina el aviso flotante **«SALIR DE PANTALLA COMPLETA»**.
- Salir de la pantalla completa sigue funcionando con **BACK/ESC** y con el
  retroceso unificado de la app.

## 5. Orden compacto, persistente y paginado

- Control compacto **Orden de lista · Nombre · Añadidos** en Películas y Series.
- El orden se aplica en **SQL sobre todas las páginas** (`source_order`,
  `added_at`, desempate por `item_key`), no solo a la primera página.
- Se guarda **por perfil** (`Profile.vodSort`) y por defecto es **Orden de lista**.
- Migración Room **3→4** que añade `source_order` y `added_at` a `catalog_items`
  sin perder datos.

## 6. Diálogos de audio y subtítulos operables con mando

- Listas en `LazyColumn` con altura máxima y desplazamiento: todas las pistas son
  alcanzables con el D-pad.
- Foco visible en cada pista y opción.
- Idioma no identificado se muestra como **«Idioma no identificado»**.
- Se mantiene **Desactivar subtítulos** y **Añadir desde USB (SRT/VTT)**.

## 7. Reanudación de VOD sin «Conectando» infinito

- La reanudación espera a **READY y a la línea de tiempo**; nunca se hace `seekTo`
  antes de preparar.
- Un **único salto** por intento; los reintentos y los mirrors **rearman la misma
  posición** pendiente sin perderla.
- Si el contenido no es buscable, se avisa con honestidad y se reproduce desde el
  inicio; no hay spinner infinito.
- Al aplicarse el salto o al fallar de forma permanente se limpia el estado.
- Las **cabeceras y URLs** se conservan y el progreso parcial no pisa el progreso
  válido ya guardado.
- No se crea un segundo `ExoPlayer`: se reutiliza el mismo.

## 8. Pausa al entrar en Ajustes y subpantallas

- Al entrar en **Ajustes** o subpantallas (Listas, Perfiles, Grabaciones,
  Búsqueda, EPG…) el audio se **pausa de inmediato**.
- Al volver se muestra la **miniatura en pausa**; no se reanuda ni se reconecta
  automáticamente.
- Se mantiene **el mismo ExoPlayer**.

## 9. Miniaturas y pantalla completa sin parpadeo

- Una sola superficie de vídeo (`PlayerView`), siempre adjunta: se mueve fuera de
  pantalla en lugar de ocultarse con `GONE`, y nunca se pone `player = null`.
- No se remonta ni se vuelve a preparar al pasar de miniatura a pantalla completa
  o al revés; el cambio de disposición es atómico.

## 10. Arrastrar y soltar credenciales Xtream

- Arrastrar y soltar real sobre los campos **servidor**, **usuario** y
  **contraseña**.
- Se captura el contenido del `DROP` y se asigna al campo de destino; la raíz de
  la Activity intercepta el evento antes que el campo de texto o la navegación.
- Un bloque completo de 3 credenciales se reparte automáticamente entre los tres
  campos; un dato suelto va **solo** al campo donde se suelta.
- El contenido permanece tras soltar, cambiar de pantalla y guardar.
- Se conserva **Ctrl+V** y el pegado normal.
- Compatible con ratón, teclado físico y táctil donde el sistema soporte DnD.
- **No** se pisan credenciales de una conexión ya completa sin confirmación.

## 11. Acerca de — compatibilidad

- El texto pasa de referirse solo a Rockchip a **dispositivos compatibles con
  Android** (Android TV, TV boxes…), sin prometer funcionamiento universal.
- Se conserva la autoría (**Juan Francisco D.**) y el aviso legal.
