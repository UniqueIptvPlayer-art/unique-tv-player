# NEBULA IPTV

App Android TV (Kotlin + Jetpack Compose) para X88 PRO 13 (RK3528, Android 13).

- Paquete: `com.jyan.nebulatv`
- Versión: **1.9.2** (`versionCode 16`)
- APK instalable firmado.

## Descarga directa

> Estos enlaces apuntan al último Release publicado por el workflow. Si publicas el
> repositorio con otro usuario u otro nombre, cambia `jyan/NebulaTV` en los enlaces
> y en **Ajustes → Otro → URL de actualizaciones**.

- **APK:** https://github.com/jyan/NebulaTV/releases/latest/download/NebulaTV.apk
- **ZIP con el proyecto completo:** https://github.com/jyan/NebulaTV/releases/latest/download/NebulaTV.zip

El botón **Ajustes → Descargar actualización / Exportar APK y ZIP** descarga ambos
archivos y los guarda automáticamente en `Download/NebulaTV/` del dispositivo,
sin pedir que elijas carpeta.

## Qué incluye esta versión

- **NEBULA IPTV 1.7.0**: reproducción con detección real del tipo de stream
  (HLS/DASH/TS/MP4), diagnóstico visible sin credenciales, reintentos limitados
  solo para fallos transitorios y acciones de error (reintentar, reproductor
  externo, siguiente canal, volver).
- **Cuatro pestañas principales iguales** (TV, Películas, Series, Favoritos) con
  doble clic para vista inmersiva; Atrás unificado para mando y ratón.
- **Grupos independientes** de TV, películas y series en Ajustes.
- **Actualización por secciones**: TODO, SOLO TV, SOLO PELÍCULAS o SOLO SERIES,
  sin tocar las generaciones no elegidas.
- **Reanudar VOD** con confirmación (continuar / empezar / cancelar), pistas de
  audio y subtítulos con idioma legible.
- **Pegar/arrastrar credenciales Xtream** (Ctrl+V, menú Pegar o arrastrar texto):
  un bloque completo se reparte entre servidor, usuario y contraseña.
- **Motor V2 por generaciones**: descarga y guardado progresivos con buffer de 300
  filas, staging en Room y activación solo tras validar. Si falla, se cancela o se
  cierra la app a mitad, se conserva la última lista válida.
- **Parsers progresivos**: Xtream decodifica elemento a elemento y M3U se emite
  línea a línea, sin acumular el catálogo completo en memoria.
- **Consultas paginadas**: TV, películas, series, búsqueda, favoritos y EPG se
  cargan por páginas/consultas limitadas; la interfaz ya no mantiene las listas
  completas en memoria.
- **Progreso real**: lista, sección, recibidos, guardados, lotes, tiempo,
  velocidad, validación, errores y si el catálogo anterior sigue disponible.
- **Persistencia definitiva en Room**: la lista se guarda por lotes y al volver a
  abrir la app se carga desde la base local, sin descargar ni leer JSON gigantes.
  Solo se reemplaza al pulsar **Actualizar lista**.
- **Ajustes → Listas**: última actualización, actualizar y borrar lista guardada.
- Barra izquierda grande con **TV EN VIVO**, **PELÍCULAS** y **SERIES**.
- Segunda barra solo con categorías habilitadas; países en un filtro aparte.
- Editor con **HABILITADO / BLOQUEADO** por categoría o lista.
- Mini reproductor interno arriba a la derecha al salir de pantalla completa,
  usando el mismo ExoPlayer (sin reiniciar el canal).
- Corte de audio al salir de la app; el PiP del sistema es la única excepción.
- Detección de países con bandera y nombre, guardada en Room.
- Grid limpio de pósters y ficha de detalle con sinopsis, reparto, director,
  favoritos y botón **Reproducir**.
- Sinopsis: Xtream → M3U → TMDB (clave configurable) → OMDb (respaldo).

## Compilar

Requisitos: JDK 17, Android SDK Platform 35 y Build Tools 35.

```bash
./gradlew assembleRelease
```

El APK queda en `app/build/outputs/apk/release/`. El workflow
`.github/workflows/build-apk.yml` compila, crea `NebulaTV.apk`, empaqueta
`NebulaTV.zip` y publica ambos en un Release de GitHub.

## Instalar en el X88 PRO 13

1. Descarga `NebulaTV.apk` en el box o pásalo por USB.
2. Abre el APK desde el explorador de archivos e instala.
3. Añade tu lista en **Ajustes → Listas**.

## Estructura

- `app/src/main/java/com/jyan/nebulatv/data/db/` — Room (catálogo y EPG).
- `app/src/main/java/com/jyan/nebulatv/data/` — Xtream, M3U, Stalker, EPG, repositorio.
- `app/src/main/java/com/jyan/nebulatv/player/` — Media3/ExoPlayer.
- `app/src/main/java/com/jyan/nebulatv/ui/` — Compose TV.
- `INSTRUCCIONES.md` — instalación y controles del mando.
- `CAMBIOS.md` y `CAMBIOS_1_5_0.md` — historial de cambios.

## Nota

`local.properties` y las carpetas de build no forman parte del ZIP entregable.
