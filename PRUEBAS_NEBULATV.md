# PRUEBAS NEBULA TV — revisión 1.9.0

Base: `NebulaTV_V4_fuentes.zip` (v1.8.0). Este documento recoge los comandos
ejecutados, los resultados reales, las pruebas incluidas en el proyecto y las
pruebas que **no** se ejecutaron (requieren dispositivo físico).

## Entregables

- Proyecto fuente completo (sin `local.properties` ni artefactos de build):
  `/tmp/opencode/nebulatv/entrega/NebulaTV_V4_1.9.0_fuentes.zip`
  (archivos en la raíz, igual que el zip original).
- APK debug: `/tmp/opencode/nebulatv/entrega/NebulaTV_V4_1.9.0_debug.apk`
  (también en `app/build/outputs/apk/debug/app-debug.apk`).
- APK release: `/tmp/opencode/nebulatv/entrega/NebulaTV_V4_1.9.0_release.apk`
  (también en `app/build/outputs/apk/release/app-release.apk`).
- Documentos: `CAMBIOS_NEBULATV.md` y `PRUEBAS_NEBULATV.md` en la raíz del
  proyecto.

Nota: el zip no incluye la línea `android.aapt2FromMavenOverride` de
`gradle.properties`, porque es un ajuste específico de esta máquina (aarch64
con AAPT2 x86_64 ejecutado vía qemu). Ver sección 1.

## 1. Entorno de compilación

- Host: Linux aarch64.
- JDK 17: `/usr/lib/jvm/java-17-openjdk-arm64`.
- Android SDK: `/tmp/opencode/android/sdk` (plataforma 35, build-tools 35.0.0;
  AGP instaló también build-tools 34.0.0).
- `local.properties` apunta a `sdk.dir=/tmp/opencode/android/sdk`.

### Nota sobre AAPT2 (entorno aarch64)

El host es aarch64, pero el binario AAPT2 que descarga AGP desde Maven es de
x86_64, por lo que la fase de recursos (`processDebugResources`) fallaba con
“Daemon startup failed”. Se trabajó alrededor sin cambiar el proyecto:

```bash
DEBIAN_FRONTEND=noninteractive apt-get install -y qemu-user-static
# binario x86_64 de aapt2 (ya presente en /root/.gradle/caches/8.11.1/transforms)
mkdir -p /tmp/opencode/custombin
cat > /tmp/opencode/custombin/aapt2 <<'EOS'
#!/bin/bash
exec qemu-x86_64-static -L /tmp/opencode/x86libs /tmp/opencode/aapt2-real "$@"
EOS
chmod +x /tmp/opencode/custombin/aapt2
printf 'android.aapt2FromMavenOverride=/tmp/opencode/custombin/aapt2\n' >> gradle.properties
```

El proyecto necesita esa línea en `gradle.properties` (valor específico de
esta máquina); en una máquina x86_64 no hace falta.

## 2. Comandos y resultados

Todos los comandos se ejecutan desde `/tmp/opencode/nebulatv/src` con:

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-arm64
export PATH=$JAVA_HOME/bin:$PATH
export ANDROID_HOME=/tmp/opencode/android/sdk
```

### 2.1 Compilación

```bash
./gradlew --no-daemon :app:compileDebugKotlin
```

Resultado (log: `/tmp/opencode/build-compile8.log`):

```
BUILD SUCCESSFUL in 4m 12s
15 actionable tasks: 2 executed, 13 up-to-date
EXIT=0
```

Durante la primera pasada hubo errores de resolución en `MainActivity.kt`
(`ClipData.Item` no expone `text`/`uri` como propiedades: se usan
`getItemAt(i)` + `getText()`/`getUri()`) y en `LiveTvScreen.kt`
(`container` fuera de alcance en `ChannelGuide`). Ambos se corrigieron; la
compilación vuelve a ser exitosa.

### 2.2 Pruebas unitarias

```bash
./gradlew --no-daemon :app:testDebugUnitTest
```

Resultado (log: `/tmp/opencode/test-run2.log`):

```
BUILD SUCCESSFUL in 4m 26s
25 actionable tasks: 7 executed, 18 up-to-date
EXIT=0
```

Resumen de los resultados (de los XML de Gradle): **136 tests, 0 fallos, 0
errores**.

Nota: la primera ejecución mostró 2 fallos en `V4UiRegressionTest`
(“orden compacto persistente y paginado en SQL” y “dialogos de audio y
subtitulos operables con mando”). Ambos eran aserciones sobre el texto fuente
que mis cambios intencionales habían modificado: se restauró
`LazyColumn(Modifier.heightIn(max = 380.dp))` en el diálogo de subtítulos de
`PlayerScreen.kt` y se actualizó la aserción `PAGE_SIZE, sort)` a la nueva
firma de llamada `... PAGE_SIZE, sort, playlistFilter)` (el parámetro
`playlistFilter` se añadió con el punto I). Con esos ajustes la suite pasa.

### 2.3 APK debug

```bash
./gradlew --no-daemon :app:assembleDebug
```

Resultado (log: `/tmp/opencode/assemble1.log`):

```
BUILD SUCCESSFUL in 6m 2s
37 actionable tasks: 19 executed, 18 up-to-date
EXIT=0
```

APK generado: `/tmp/opencode/nebulatv/src/app/build/outputs/apk/debug/app-debug.apk`
(tamaño: 41 999 887 bytes ≈ 40,1 MiB).

### 2.4 APK release

```bash
./gradlew --no-daemon :app:assembleRelease
```

Resultado (log: `/tmp/opencode/assemble-release2.log`):

```
BUILD SUCCESSFUL in 2m 35s
45 actionable tasks: 9 executed, 36 up-to-date
EXIT=0
```

El release usa la signing config de debug (no hay keystore propio en el
proyecto), por lo que el APK release es instalable. APK generado:
`/tmp/opencode/nebulatv/src/app/build/outputs/apk/release/app-release.apk`
(tamaño: 36 834 710 bytes ≈ 35,1 MiB).

## 3. Pruebas automatizadas incluidas

Clases de test (resultado: 136 tests, 0 fallos, 0 errores):

| Clase | Tests |
|---|---|
| com.jyan.nebulatv.ArchitecturePaginationTest | 6 |
| com.jyan.nebulatv.V3UiRegressionTest | 9 |
| com.jyan.nebulatv.V4UiRegressionTest | 10 |
| com.jyan.nebulatv.data.CredentialDropTest | 10 |
| com.jyan.nebulatv.data.DisplayGenreTest | 3 |
| com.jyan.nebulatv.data.LoadProbeTest | 1 |
| com.jyan.nebulatv.data.M3uStreamingTest | 8 |
| com.jyan.nebulatv.data.RecentHistoryTest | 4 |
| com.jyan.nebulatv.data.ResumePolicyTest | 6 |
| com.jyan.nebulatv.data.XtreamCredentialsTest | 9 |
| com.jyan.nebulatv.data.XtreamExpirationTest | 4 |
| com.jyan.nebulatv.data.XtreamScopeTest | 4 |
| com.jyan.nebulatv.data.XtreamStreamingTest | 8 |
| com.jyan.nebulatv.data.db.CatalogGenerationEngineTest | 12 |
| com.jyan.nebulatv.data.db.CatalogMigrationAndSortTest | 3 |
| com.jyan.nebulatv.data.db.CatalogRowMapperTest | 5 |
| com.jyan.nebulatv.player.ResumeSeekCoordinatorTest | 9 |
| com.jyan.nebulatv.player.StreamDiagnosticsTest | 4 |
| com.jyan.nebulatv.player.StreamProbeTest | 11 |
| com.jyan.nebulatv.player.TrackLabelsTest | 3 |
| com.jyan.nebulatv.ui.NavigationBackTest | 4 |
| com.jyan.nebulatv.ui.UiPausePolicyTest | 3 |

Casos nuevos de la revisión: `XtreamExpirationTest` (parseo de `exp_date` en
epoch o fechas legibles, `null` si no hay) y `DisplayGenreTest` (genero real,
nunca `VOD`/`Movie`).

## 4. Pruebas no ejecutadas (requieren dispositivo físico, p. ej. X86 PRO 13)

- Arrastrar credenciales Xtream (o texto/URI) desde otra app y soltar en el
  campo de login: intercepción `DropInterceptLayout`/`CredentialDropRouter`
  (verificado por pruebas JVM de enrutado, no en dispositivo).
- Pulsación larga sobre filas de la guía de TV y cartulinas de catálogo (E).
- Doble clic en cartulinas de Películas/Series (D).
- Selector de idioma y RTL árabe (J).
- PIN en Ajustes → Control parental (L).
- Expiración por lista con cuenta Xtream real (B).
- Offset de subtítulos con archivo SRT/VTT externo (G).
- Progreso persistente (K): descargar una lista, matar el proceso, reabrir la
  app y comprobar que queda como interrumpida/error.
- Reproducción con mando (D-pad/A/B), mini reproductor, reproducción externa
  (Media3 y app externa).
- Conteos reales por lista (H) y separación de listas (I) en UI.

## 5. Limitaciones conocidas

- **Drag-and-drop entre apps**: requiere dos apps con soporte de
  drag-and-drop (p. ej. editor de texto). El desvío de coordenadas entre
  ventanas está implementado (`handleLooseDrop`), pero solo se puede probar en
  X86 PRO 13.
- **Formatos de streams propietarios**: sin motor alternativo; solo Media3
  (ExoPlayer) con decodificadores del sistema y FFmpeg del bundle.
- **Offset de subtítulos embebidos**: no se pueden reescribir las marcas de
  tiempo de pistas incrustadas; el offset se aplica a SRT/VTT externos.
- **Idiomas**: selector, persistencia y RTL funcionan; los textos de la app
  siguen en español (ver CAMBIOS_NEBULATV.md, punto J).

---

# Revisión 2 (10 puntos)

## Comandos y resultados reales

```bash
./gradlew --no-daemon :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease
```

Log: `/tmp/opencode/final-build.log`

```
BUILD SUCCESSFUL in 6m 30s
89 actionable tasks: 19 executed, 70 up-to-date
EXIT=0
```

Resultados de test: **136 pruebas, 0 fallos, 0 errores**.
APK debug: `app/build/outputs/apk/debug/app-debug.apk` (42 393 919 bytes).
APK release: `app/build/outputs/apk/release/app-release.apk` (36 851 094 bytes).

Durante la revisión hubo dos fallos de compilación (imports de foco y de
`PlayItem`/`ExternalPlayer`, `Char.isNotBlank`) y uno de test
(`V3UiRegressionTest` esperaba las pestañas del carril con su texto original);
todos se corrigieron y la pasada final es limpia.

## Comprobaciones no ejecutadas (requieren dispositivo)

- Cambio de idioma en pantalla (recreación automática) en Android TV real.
- Búsqueda escribiendo con mando/teclado en el dispositivo.
- Reanudación tras mini reproductor y tras volver de segundo plano.
- Subtítulos con sombra / posición sobre un vídeo real.
- Respaldo automático del reproductor con streams que solo van en VLC.
- Ventana de pulsación larga con mando.
- Recorrido completo del foco entre carril | grupos | guía.

---

# Revisión 3

```bash
./gradlew --no-daemon :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease
```

Log: `/tmp/opencode/final-v3c.log`

```
BUILD SUCCESSFUL in 5m 42s
89 actionable tasks: 16 executed, 73 up-to-date
EXIT=0
```

Resultados de test: **137 pruebas, 0 fallos, 0 errores** (se añadió un caso de
género compuesto en `DisplayGenreTest`).
APK debug: 42 398 630 bytes · APK release: 36 867 478 bytes.

Un test (`V3UiRegressionTest`) falló en una pasada intermedia porque la
aserción exige la estructura `if (failure.permanent)` en el gestor de
reproducción; se reestructuró el código manteniendo la semántica (con candado
se reintenta el mismo canal) y la pasada final es limpia.

## No ejecutado (requiere dispositivo)

- Ventanilla de idioma con mando, cambio en caliente y RTL árabe.
- Clic derecho real saliendo a la miniventana.
- Precarga al volver de un vídeo en el equipo.
- Candado con pérdida real de conexión (los 10 reintentos).
- Subtítulos con sombra y posición sobre vídeo real.

---

# Revisión 4

```bash
./gradlew --no-daemon :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease
```

Log: `/tmp/opencode/final-v4b.log`

```
BUILD SUCCESSFUL in 5m 16s
89 actionable tasks: 15 executed, 74 up-to-date
EXIT=0
```

Resultados de test: **138 pruebas, 0 fallos, 0 errores**
(`DisplayGenreTest` incluye ahora un caso de carpeta `EN - LATEST MOVIES`
inferida como Terror y otro sin pistas que no inventa género).
APK debug: 42 410 548 bytes · APK release: 36 867 478 bytes.

Fallos intermedios corregidos: un `mapOf` con `:` en lugar de `to` en
`TrackLabels.kt` y una aserción de `V4UiRegressionTest` que exige la cadena
`UiPausePolicy.shouldPause(nav.screen)` en `AppRoot.kt`.

## No ejecutado (requiere dispositivo)

- Contador de sección durante una descarga real.
- Pista de audio con/sin idioma en un stream real.
- Miniventana y audio al navegar entre secciones con reproducción activa.
- Género inferido en fichas reales de la lista del usuario.
- Grupos ocultos visibles en la barra lateral tras ocultarlos.

---

# Revisión 5 (género real)

```bash
./gradlew --no-daemon :app:testDebugUnitTest
```

Log: `/tmp/opencode/test-v5-2.log`

```
BUILD SUCCESSFUL in 4m 14s
25 actionable tasks: 6 executed, 19 up-to-date
EXIT=0
```

Resultado: **140 pruebas, 0 fallos, 0 errores**.

```bash
./gradlew --no-daemon :app:assembleDebug :app:assembleRelease
```

Log: `/tmp/opencode/assemble-v5.log`

```
BUILD SUCCESSFUL in 4m 38s
82 actionable tasks: 9 executed, 73 up-to-date
EXIT=0
```

APK debug: 42 530 511 bytes · APK release: 36 867 478 bytes.

Un fallo intermedio en `DisplayGenreTest` («Sci-Fi» se partía por el guion) se
corrigió tratando primero los géneros conocidos; la pasada final es limpia.

## No ejecutado (requiere dispositivo)

- Ficha de una película real con categoría «EN - LATEST MOVIES» y género del
  proveedor/TMDB/OMDb.
- Comprobación visual de que la línea «Género:» desaparece cuando no hay dato.

---

# Revisión 6

```bash
./gradlew --no-daemon :app:testDebugUnitTest
./gradlew --no-daemon :app:assembleDebug :app:assembleRelease
```

Logs: `/tmp/opencode/test-v6-2.log` y `/tmp/opencode/assemble-v6.log`

```
BUILD SUCCESSFUL in 3m 23s
EXIT=0
BUILD SUCCESSFUL in 7m
82 actionable tasks: 18 executed, 1 from cache, 63 up-to-date
EXIT=0
```

Resultados de test: **143 pruebas, 0 fallos, 0 errores**.
APK debug: 42 721 743 bytes · APK release: 36 900 714 bytes.

Fallos intermedios corregidos durante la revisión: línea corrupta en
`AppRepository` al editar `liveGroupVisible`, referencias locales usadas antes
de declararse en `CatalogScreen`/`LiveTvScreen` y una aserción de
`V3UiRegressionTest` que esperaba el nombre anterior de la app (se actualizó al
nuevo nombre).

## No ejecutado (requiere dispositivo)

- Doble clic real en carril/grupos y navegación con mando.
- Clic derecho saliendo de pantalla completa con y sin diálogo abierto.
- Vuelta a la misma casilla del catálogo con foco.
- Progreso de una segunda lista real y grupos ocultos por lista.
- ▲/▼ de orden manual y persistencia tras reinicio.
- Panel de imagen sobre vídeo real.
