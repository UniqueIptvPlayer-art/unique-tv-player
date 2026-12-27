# Diagnóstico de reproducción IPTV

Fecha: 6 de diciembre de 2026 · Proyecto: NEBULA IPTV 1.7.0 (`com.jyan.nebulatv`)

> Este informe distingue lo que se ha verificado en código y pruebas JVM de lo que
> requiere el dispositivo real. No hay un X88 PRO 13 ni una lista autorizada
> conectados a este entorno, así que **no se afirma que la reproducción IPTV real
> esté validada**: eso queda pendiente de la prueba en el box.

## 1. Hallazgos en el código recibido (V2)

1. **«Conectando…» podía quedarse para siempre.** El watchdog solo actuaba cuando
   `isPlaying` era cierto. Si el servidor abría la conexión pero no enviaba datos
   (o enviaba muy pocos), ExoPlayer permanecía en `BUFFERING` sin límite y la
   pantalla seguía mostrando «Conectando…».
2. **Se reintentaba todo.** `scheduleReconnect()` se aplicaba también a errores
   permanentes (401/403/404, formato no soportado, decoder), con hasta 6 intentos
   y cambios de mirror, manteniendo el mensaje de conexión durante minutos.
3. **Carrera al cambiar de canal.** `play()` cancelaba el watchdog pero no la
   reconexión pendiente del canal anterior; una respuesta tardía podía preparar
   de nuevo el reproductor después de haber cambiado de canal.
4. **Selección de fuente por conjetura de URL.** Solo se buscaba `.mpd`/`.m3u8`
   en la URL completa. Una URL Xtream sin extensión o con `output=` caía en
   `ProgressiveMediaSource` aunque el servidor devolviera un manifest HLS.
5. **Sin detección previa de errores HTTP.** Si el servidor devolvía HTML/JSON de
   error o 401/403, ExoPlayer acababa con un error de parseo críptico sin código
   HTTP ni Content-Type visibles.
6. **Diagnóstico incompleto.** No se conservaban código de error Media3, cadena
   de causas, HTTP, Content-Type, tiempo hasta READY ni primer fotograma.
7. **Reanudación frágil.** `seekTo(resumeMs)` se ejecutaba justo tras `prepare()`;
   en HLS podía perderse si el timeline aún no estaba listo.

## 2. Correcciones aplicadas

### Sonda y detección de tipo (evidencia, no conjetura)
- `StreamProbe` (OkHttp, 6 s) lee unos kilobytes con `Range` y detecta por
  contenido real: `#EXTM3U` → HLS, `<MPD` → DASH, sincronía `0x47` → MPEG-TS,
  `ftyp` → MP4, HTML/JSON → cuerpo de error. Devuelve código HTTP y Content-Type.
- La sonda se usa solo cuando la URL no tiene extensión reconocible (o para
  enriquecer un error), y se aplican las cabeceras del canal.
- `kindForUrl()` usa la **ruta** (sin query) y pistas explícitas (`output=`,
  `type=`, `format=`). Sin evidencia no se fuerza HLS/DASH.
- `HlsMediaSource`, `DashMediaSource`, `ProgressiveMediaSource`, `RtspMediaSource`
  y RTMP se eligen según esa evidencia.

### Estado y reintentos
- Errores **permanentes** (401/403/404, formato no soportado, decoder, DRM) ya no
  se reintentan: se muestra el motivo y las acciones.
- Errores **transitorios** (red, 5xx, timeout): máximo 3 reintentos, backoff
  1/2/4 s y cambio de mirror si existe.
- `playToken`: cada reproducción invalida reintentos y sondas anteriores; un
  error tardío del canal viejo se ignora.
- Watchdog de conexión: si `bufferedPosition` no avanza durante 20 s mientras
  está en `BUFFERING`, se muestra un error concreto, se lanza la sonda de
  diagnóstico y se detiene el intento. El anti-freeze durante reproducción se
  mantiene.

### Interfaz
- `PlayerScreen` muestra `ERROR DE STREAM`, el motivo, el resumen del
  diagnóstico y cuatro acciones: **Reintentar**, **Reproductor externo**,
  **Siguiente canal** y **Volver**.
- La pestaña Información incluye: URL redactada, protocolo, tipo, estado, HTTP,
  Content-Type, error Media3, causa, decoder, tiempo a READY, primer fotograma y
  reintentos.
- `PlaybackDiagnostics` calcula el tiempo hasta READY y hasta el error.

### Privacidad de los logs
- `StreamProbe.redactUrl()` deja solo esquema, host y último segmento de ruta
  (sin usuario, contraseña, token ni query).
- `sanitizeMessage()` redacta cualquier URL presente en mensajes de excepción.
- Nunca se registran cabeceras de autorización ni cookies.

## 3. Verificado en este entorno vs pendiente en el X88

| Comprobación | Estado |
|---|---|
| Detección HLS/DASH/TS/MP4/HTML/JSON con servidor local | Verificado (JVM, `StreamProbeTest`) |
| Redacción de URLs y mensajes de error | Verificado (`StreamDiagnosticsTest`) |
| Idioma legible de pistas de audio/subtítulos | Verificado (`TrackLabelsTest`) |
| Reanudación válida (>30 s y <95 %) | Verificado (`ResumePolicyTest`) |
| El alcance parcial no consulta las secciones no elegidas | Verificado (`XtreamScopeTest`) |
| Reproducción real de un canal IPTV, primer fotograma | **Pendiente en el X88 PRO 13** |
| Cambio rápido de canal / cancelación mientras conecta | Implementado; **pendiente de prueba en dispositivo** |
| RTSP/RTMP con cabeceras personalizadas | Limitación de Media3: RTSP solo User-Agent; documentado |

## 4. Procedimiento de prueba en el X88 PRO 13

1. Instalar el APK de esta entrega (desinstalar antes si la firma cambia).
2. Conectar el box por ADB o abrir una terminal local y ejecutar:
   ```bash
   adb logcat -c
   adb logcat | grep -iE "NebulaTV|ExoPlayer|Media3|PlaybackException|HTTP"
   ```
3. Abrir un canal, comprobar que aparece la imagen y que en Información → el
   diagnóstico muestra `READY`, HTTP 200, tipo correcto y «Primer fotograma: Sí».
4. Probar tres canales de distinto tipo (TS, HLS si existe, y uno caído).
5. En un canal caído comprobar que aparece un error concreto (HTTP o timeout) en
   menos de ~20 s + backoff, sin bucle infinito de «Conectando».
6. Cambiar rápido entre dos canales y comprobar que el anterior no se reproduce
   después.
7. Adjuntar el Logcat redactado si algún caso falla: el diagnóstico de la app ya
   no contiene credenciales.
