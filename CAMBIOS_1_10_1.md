# Unique IPTV Player 1.10.1 (versionCode 18) — actualización sobre 1.10.0

Mismo `applicationId` (`com.jyan.nebulatv`), sin cambios de Room ni de ajustes ni del formato de la
«foto» de arranque: conserva listas, credenciales y favoritos **si se firma con la misma clave**.

> ⚠️ Escrito SIN compilar y SIN probar en dispositivo (en el entorno donde se escribió no hay SDK de
> Android ni red). La compilación y las pruebas JVM las hace opencode; la reproducción real solo se
> puede comprobar en el móvil/box. Las causas de abajo salen de leer el código: son las más
> probables, no están demostradas en un dispositivo.

## Las tres peticiones

| Petición | Causa encontrada en el código | Cambio |
|---|---|---|
| **1. Lista visible al abrir** | Room y la lista guardada empezaban a abrirse recién después del primer fotograma (`AppRoot`) | `NebulaApp.onCreate` lanza `loadAll()` en segundo plano YA, en paralelo con la creación de la interfaz. La foto de lo último visto (1.10.0) sigue pintándose en el primer fotograma. `loadAll()` es idempotente |
| **2. Destello de imagen (vista previa y pantalla completa)** | `SharedVideoLayer` usaba `key(useTexture)`: al entrar/salir de pantalla completa **destruía** la vista TextureView y creaba otra SurfaceView (y al volver, al revés). Ese cambio de superficie es el destello. Además `bufferingSeconds == 12` reenganchaba la superficie estando en BUFFERING (otro destello inútil) y `capVideoHeight()` forzaba una pista nada más arrancar, reiniciando el decodificador | Una única vista SurfaceView para todos los modos (solo cambian tamaño/posición). Quitado el reenganche en BUFFERING. El tope de calidad solo actúa si alguna variante lo supera |
| **3. Canal en «Cargando» con el reproductor interno (el externo sí va)** | (a) `preload()` abría conexiones HTTP al canal anterior y siguiente cada vez que se movía la selección, y para URL sin extensión se hacía además una sonda previa: con proveedores de 1–2 conexiones por cuenta eso deja ocupado el cupo y el canal real no entrega datos. El externo abre UNA conexión. (b) El extractor TS por defecto no acepta muchos flujos IPTV (fotogramas clave no marcados como IDR): se queda cargando o en negro aunque VLC lo reproduzca. (c) Dos escaleras de respaldo se pisaban (20 s y 25 s) y el fallo final tardaba ~60 s | (a) `preload()` ya no hace red; `play()` ya no sondea antes de reproducir (una sola conexión; la sonda queda solo para diagnosticar tras un error). (b) `FLAG_ALLOW_NON_IDR_KEYFRAMES` + `FLAG_DETECT_ACCESS_UNITS` en el extractor TS progresivo y en HLS. (c) Una sola escalera, escalones de 12 s |

También: `rebuffer` nunca supera el mínimo de buffer (con buffer de 2 s `DefaultLoadControl` lanzaba una
excepción).

## Pruebas automáticas (opencode las ejecuta; sin ellas no hay APK)
`V1101PlaybackRegressionTest` fija estas decisiones sobre el código real. Se actualizaron dos
comprobaciones de `V10UiRegressionTest` que fijaban el comportamiento anterior (TextureView/SurfaceView
según modo y los contadores `bufferingSeconds`).

## Pruebas en el dispositivo (las únicas que demuestran que está arreglado)
1. Cerrar la app del todo y abrirla: TV en vivo y Películas aparecen pintadas, sin «Cargando canales…».
2. Elegir 5 canales distintos en la vista previa, uno tras otro: sin destellos de imagen.
3. Doble clic para pantalla completa y volver, 5 veces: sin destello en ninguno de los dos cambios.
4. Elegir un canal que antes se quedaba en «CARGANDO…» (el que sí iba con el externo): debe haber
   imagen en menos de ~15 s. Si no, abrir Información → anotar «Estado», «HTTP», «Tipo», «Primer fotograma».
5. Elegir una película y repetir 2 y 3.
6. Con el mando: moverse por la lista de canales sin reproducir nada: no debe cortarse el canal que suena.

Si la 4 sigue fallando, NO es un problema de imagen sino del servidor/cuenta: la pestaña Información
da la evidencia (HTTP, tipo de contenido, error de Media3) para la siguiente corrección.
