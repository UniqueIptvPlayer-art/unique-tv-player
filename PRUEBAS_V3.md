# NEBULA IPTV V3 — pruebas y resultados

Fecha: 6 de diciembre de 2026 · Equipo de compilación: ARM64, Ubuntu 24.04 (proot),
JDK 17, Android SDK 35, Gradle 8.11.1.

Solo se incluyen resultados ejecutados realmente en este entorno. Lo que requiere
un dispositivo Android no se declara probado.

## 1. Pruebas unitarias JVM

Comando:

```bash
./gradlew testDebugUnitTest --no-daemon
```

Resultado: **BUILD SUCCESSFUL** · **90 pruebas, 0 fallos, 0 omitidas** (6 min 35 s).

| Suite | Qué demuestra |
|---|---|
| `CatalogGenerationEngineTest` | Lotes de 300, activación tras validar, rollback, cancelación, duplicados, colisión entre listas, recuperación, actualización parcial (solo TV) sin tocar películas/series y fallo parcial que conserva la generación anterior |
| `CatalogRowMapperTest` | Serialización/deserialización, tipo no soportado, payload corrupto, clasificación |
| `M3uStreamingTest` | Emisión progresiva, metadatos, línea mala continúa, lista vacía, fallo de red a mitad, cancelación |
| `XtreamStreamingTest` | Catálogo pequeño/grande, JSON truncado, respuesta vacía, HTTP 401 sin reintento, red cortada, respaldo por categoría, cancelación |
| `XtreamScopeTest` | SOLO TV no consulta películas ni series; SOLO PELÍCULAS no consulta TV ni series; SOLO SERIES no consulta TV ni películas; TODO consulta las tres |
| `ArchitecturePaginationTest` | DAO paginado sin `all()`, pantallas sin listas completas, progreso real, favoritos intactos, motor progresivo |
| `V3UiRegressionTest` | Cuatro pestañas iguales con Favoritos tras Series, doble clic inmersivo y Atrás, sin banner permanente, paleta oscura, tres gestores de grupos, selector de alcance, Acerca de con autoría/aviso legal, selección de fuente por evidencia, restauración del canal |
| `NavigationBackTest` | Prioridad de Atrás: teclado → menú → diálogo → inmersiva → reproductor → pila → confirmación de salida |
| `ResumePolicyTest` | Reanudar solo con >30 s y <95 %; sin progreso o al final no se ofrece; grupos sin distinguir mayúsculas |
| `TrackLabelsTest` | Códigos ISO 639-1/2 legibles, idioma desconocido sin adivinar, canales mono/estéreo/5.1/7.1 |
| `StreamDiagnosticsTest` | URL redactada sin usuario/contraseña/query y mensajes de error sin credenciales |
| `StreamProbeTest` | Detección real de HLS, DASH, MPEG-TS, MP4, HTML/JSON de error, 401, respuesta vacía, respuesta cortada, cabeceras del canal y token en la petición |
| `XtreamCredentialsTest` | Bloques de credenciales: URL con query, credenciales embebidas, etiquetas, JSON, host:puerto, líneas sueltas; un dato solo no se reparte; la contraseña no se imprime |
| `LoadProbeTest` | Carga reproducible de 30.000 M3U y 30.000 Xtream con escritura por lotes |

## 2. Pruebas de reproducción real

No ejecutadas: este entorno no tiene un X88 PRO 13 ni una lista IPTV autorizada.
El procedimiento reproducible para el box está en `DIAGNOSTICO_REPRODUCCION.md`
(sección 4). La lógica de selección de fuente, sonda y redacción sí está cubierta
por pruebas JVM.

## 3. Pruebas instrumentadas de Room

No ejecutadas: Robolectric no puede ejecutar Room en ARM64 (solo publica binarios
`linux/x86_64`) y no hay dispositivo ADB. La migración 2→3 está implementada con
SQL explícito y revisada, pero no se ha ejecutado sobre una base de usuario real.

## 4. Compilación

Resultado: **BUILD SUCCESSFUL**.

- `./gradlew assembleDebug --no-daemon` → APK Debug generado (`app/build/outputs/apk/debug/app-debug.apk`).
- `./gradlew assembleRelease --no-daemon` → **BUILD SUCCESSFUL** en 6 min 51 s
  (45 tareas; 9 ejecutadas, 1 desde caché, 35 al día).
- APK Release: `app/build/outputs/apk/release/app-release.apk`, 36.769.174 bytes
  (≈36 MB), `versionName 1.7.0`, `versionCode 9`, paquete `com.jyan.nebulatv`.
- Firma verificada con `apksigner verify` (Android Debug: instalable por sideload;
  para Play Store se debe firmar con un keystore propio).
- SHA-256 del APK Release:
  `395ed16409f33bfbacbf183a92764710586b96e5ec20c8f8a7a2ba78027d49d9`.

## 5. Probado en emulador / dispositivo físico

- Emulador: no disponible en este entorno.
- X88 PRO 13: no conectado. **No se declara validada la reproducción IPTV real.**
