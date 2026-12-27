# NEBULA IPTV V3 — cambios

Versión: **1.7.0** (`versionCode 9`) · Paquete: `com.jyan.nebulatv`

Actualización funcional sobre el motor V2 por generaciones. No se ha cambiado el
`applicationId` ni el `namespace`, así que la app conserva los datos locales al
actualizar (si la firma del APK coincide).

## 1. Reproducción IPTV (prioridad)

Ver el informe completo en `DIAGNOSTICO_REPRODUCCION.md`. Resumen:

- Sonda HTTP real (`StreamProbe`) para identificar HLS, DASH, MPEG-TS, MP4,
  HTML/JSON de error, código HTTP y Content-Type cuando la URL es ambigua.
- Selección de `MediaSource` por evidencia (extensión de ruta, `output=`/`type=`,
  Content-Type), nunca por conjetura.
- Errores permanentes (401/403/404, formato, decoder) no se reintentan; los
  transitorios tienen máximo 3 reintentos con backoff 1/2/4 s y mirrors.
- Token de reproducción: un canal nuevo cancela reintentos y sondas del anterior.
- Watchdog de conexión: 20 s sin datos → error concreto en lugar de «Conectando»
  infinito.
- Diagnóstico visible y redactado (sin credenciales) en el reproductor.
- Acciones de error: Reintentar · Reproductor externo · Siguiente canal · Volver.
- La reanudación VOD se aplica al alcanzar READY, no antes del timeline.

## 2. Navegación y panel lateral

- Cuatro pestañas principales idénticas: TV EN VIVO, PELÍCULAS, SERIES y
  FAVORITOS (ya no hay una entrada pequeña duplicada en ACCESOS).
- Doble clic/doble OK en una pestaña: vista inmersiva a pantalla completa sin
  panel lateral, con botón visible para salir. Un solo clic navega.
- Atrás unificado (`resolveBackTarget`): teclado → menú → diálogo → inmersiva →
  reproductor a miniatura → pila → confirmación de salida.
- Clic derecho = Atrás en toda la app cuando el ajuste está activo; el menú
  rápido sigue en el botón MENU del mando.
- Al llegar a la raíz: diálogo «¿Salir de NEBULA IPTV?» con Salir/Cancelar; Salir
  guarda el progreso y termina la Activity.

## 3. TV en vivo

- Al volver del reproductor se restaura el mismo canal, grupo y posición de la
  guía desde `AppNav`.
- Si el canal desapareció, se avisa y se muestra la posición más cercana.
- La fila en reproducción se marca con `▶`, distinta del canal resaltado.

## 4. Ajustes

- Paleta oscura: fondo `#0B0F14`, panel `#151B23`, cabecera `#202A36`; el acento
  azul solo en foco/selección.
- Tres gestores de grupos independientes: TV, películas y series, con recuento,
  mostrar/ocultar todos (confirmación si hay muchos) y persistencia separada.
  `hiddenGroups` antiguo se mantiene como compatibilidad para TV.
- El filtrado de grupos ocultos se aplica en las consultas paginadas y en las
  categorías mostradas; no borra nada de Room.
- Sin banner inferior permanente: se eliminó el uso de `cacheStatus` como aviso
  fijo y el arranque desde Room limpia el estado transitorio.
- Pantalla «Acerca de NEBULA IPTV» con autoría (Juan Francisco D.), descripción,
  funciones, aviso legal y dispositivo/diagnóstico.

## 5. Descargas y actualizaciones por sección

- Selector de alcance antes de descargar o actualizar: TODO, SOLO TV, SOLO
  PELÍCULAS, SOLO SERIES; permite elegir playlist si hay varias y cancelar.
- Xtream consulta solo los endpoints de las secciones elegidas.
- M3U emite al motor solo los tipos seleccionados.
- Stalker/MAG solo ofrece TV; las demás opciones se deshabilitan con el motivo.
- Cada sección conserva su generación activa: actualizar TV no toca películas ni
  series (y viceversa). Un fallo de una sección conserva su generación anterior.

## 6. Reproducción VOD y pistas

- Antes de abrir un VOD con progreso válido (>30 s y <95 %) se pregunta:
  Continuar desde HH:MM:SS · Empezar desde el principio · Cancelar.
- Sin progreso válido se reproduce directamente.
- Progreso por episodio (ID único), guardado al pausar, en el watchdog y al
  salir; se borra al terminar para no reanudar desde el final.
- Pistas de audio/subtítulos con idioma legible (ISO 639-1/2/BCP-47), códec,
  canales («Español · AAC · estéreo»), marca de forzados y de pista seleccionada.
  Idioma desconocido se muestra como «Idioma desconocido», sin adivinar.

## 7. Marca y documentación

- Nombre visible: **NEBULA IPTV** (launcher, splash, panel, servicio, README).
- Documentos: `CAMBIOS_V3.md`, `PRUEBAS_V3.md`, `DIAGNOSTICO_REPRODUCCION.md`.

## 8. Credenciales Xtream: pegar y arrastrar

- Cada casilla (servidor, usuario, contraseña) acepta **Ctrl+V**, el **menú Pegar**
  del teclado en pantalla y **arrastrar texto** sobre ella.
- Un bloque con varios datos se detecta y se reparte solo entre servidor, usuario
  y contraseña: URL con `?username=..&password=..`, URL con credenciales
  embebidas (`http://usuario:clave@host:puerto`), pares `Servidor:/Usuario:/
  Contraseña:`, JSON y líneas o tokens sueltos en ese orden.
- Un único dato pegado se escribe **solo** en la casilla de destino; no se reparte.
- La contraseña está **oculta por defecto**, con botón **Ver/Ocultar** temporal.
  Al cambiar de pantalla vuelve a ocultarse.
- Confirmación discreta junto al botón («✓ Credenciales Xtream aplicadas»,
  «✓ Pegado») que desaparece sola; nunca se muestra la contraseña.
- No se registra ni se muestra ninguna credencial en logs ni diagnósticos.
- Flujo existente intacto: la conexión y el guardado siguen igual; el formulario
  solo rellena casillas y el usuario confirma con **Conectar**. No se sobrescribe
  ninguna lista guardada sin pulsar el botón.

## Lo que no se ha podido validar aquí

- Reproducción real en el X88 PRO 13 (no hay dispositivo ni lista autorizada).
- Migración de una base de usuario real y pruebas instrumentadas de Room
  (Robolectric no puede ejecutar Room en ARM64).
- RTSP/RTMP con cabeceras personalizadas: Media3 solo permite User-Agent en RTSP.
