# NEBULA IPTV V4 — pruebas y resultados

Fecha: 8 de diciembre de 2026 · Compilación en ARM64 (Ubuntu 24.04, proot), JDK 17,
Android SDK 35, Gradle 8.11.1.

Solo se incluyen resultados ejecutados realmente en este entorno. Lo que necesita
un dispositivo Android o una lista IPTV autorizada **no** se declara probado.

## 1. Pruebas unitarias JVM

Comando:

```bash
./gradlew testDebugUnitTest --no-daemon
```

Resultado: **BUILD SUCCESSFUL** · **129 pruebas, 0 fallos, 0 errores, 0 omitidas**
(20 suites, 6 min 42 s).

| Suite | Pruebas | Qué demuestra |
|---|---:|---|
| `RecentHistoryTest` | 4 | Máximo 3 recientes, lo último primero, sin duplicados, id vacío no borra, historial separado por tipo y perfil antiguo sigue cargando con valores por defecto |
| `ResumeSeekCoordinatorTest` | 9 | No salta antes del timeline; un solo salto por intento; no guarda progreso hasta aplicar; no buscable se rinde con aviso; progreso al final se descarta; reintento rearma el salto; mirror conserva la posición; fallo permanente limpia; sin progreso no hay nada pendiente |
| `CredentialDropTest` | 10 | Bloque de 3 credenciales se reparte; un dato suelto va solo a su campo; etiquetas en español; la contraseña nunca se imprime |
| `CatalogMigrationAndSortTest` | 3 | Migración 3→4 sobre SQLite real (columnas `source_order`/`added_at`), orden por nombre/lista/añadidos y paginación en SQL |
| `UiPausePolicyTest` | 3 | Ajustes y subpantallas pausan; catálogo/reproductor no; solo pausa si hay algo cargado y sonando |
| `V4UiRegressionTest` | 10 | Favoritos/recientes por sección y tipo, cartulinas de favoritos con descripción, Películas sin cabecera ni países, orden persistente/paginado, diálogos de pistas con D-pad, reanudación honesta, pausa al navegar, una sola superficie sin `GONE`, arrastrar credenciales y Acerca de |
| `V3UiRegressionTest` | 9 | Regresiones V3 adaptadas a V4 (tres pestañas, sin chip «SALIR DE PANTALLA COMPLETA») |
| `ArchitecturePaginationTest` | 6 | DAO paginado, pantallas sin listas completas, progreso real, favoritos intactos |
| `CatalogGenerationEngineTest` | 12 | Lotes, activación/rollback, cancelación, duplicados, colisión entre listas, recuperación, actualización parcial |
| `CatalogRowMapperTest` | 5 | Serialización, payload corrupto, clasificación |
| `M3uStreamingTest` | 8 | Emisión progresiva, metadatos, línea mala, fallo a mitad, cancelación |
| `XtreamStreamingTest` | 8 | Catálogo grande, JSON truncado, HTTP 401 sin reintento, red cortada, respaldo por categoría |
| `XtreamScopeTest` | 4 | Alcance TV/Películas/Series independiente |
| `XtreamCredentialsTest` | 9 | Bloques de credenciales: URL con query, embebidas, etiquetas, JSON, host:puerto, línea suelta; contraseña no impresa |
| `ResumePolicyTest` | 6 | Reanudar solo con >30 s y <95 %; grupos sin distinguir mayúsculas |
| `NavigationBackTest` | 4 | Prioridad de Atrás |
| `TrackLabelsTest` | 3 | Códigos ISO legibles e «Idioma no identificado» |
| `StreamDiagnosticsTest` | 4 | URL/errores redactados sin credenciales |
| `StreamProbeTest` | 11 | Detección real de HLS/DASH/TS/MP4/errores y cabeceras |
| `LoadProbeTest` | 1 | Carga reproducible de 30.000 M3U/Xtream |

## 2. Compilación

```bash
./gradlew assembleDebug --no-daemon     # BUILD SUCCESSFUL (2 min 8 s)
./gradlew assembleRelease --no-daemon   # BUILD SUCCESSFUL (6 min 15 s)
```

- `applicationId` / `namespace`: `com.jyan.nebulatv`
- `versionCode`: **10** · `versionName`: **1.8.0**
- Release firmado (configuración de depuración para instalación por sideload).

## 3. Verificación del APK de Release

```bash
apksigner verify --verbose --print-certs NebulaTV_V4.apk
```

Resultado: **Verifies** · esquema v2 · 1 firmante (`CN=Android Debug`).
`aapt2 dump badging`: `package name='com.jyan.nebulatv' versionCode='10'
versionName='1.8.0'`, `targetSdkVersion 35`, etiqueta `NEBULA IPTV`.

SHA-256:

- `NebulaTV_V4.apk` — `2b850f4df7b99a942158ec586716b7e6b67c65f36df9e98b988fb8950a46f6e2`
- `NebulaTV_V4_debug.apk` — `5bd4682eb6d3c915fe307dc4558862059fb3de6f3bb2c0403eb6d5fe78bc3fa0`

Los registros de compilación y pruebas no contienen URLs, credenciales, tokens ni
cabeceras.

## 4. No probado en este entorno (honestidad)

- **Reproducción real en dispositivo**: no hay X88 PRO 13, Android TV ni ADB
  disponibles; no se ejecutó reproducción real ni reanudación sobre un stream.
- **Arrastrar y soltar real con ratón/táctil**: la lógica de reparto y la
  interceptación están cubiertas por pruebas JVM y de código; el gesto físico del
  sistema no se pudo ejecutar sin dispositivo.
- **Pruebas instrumentadas / Room en tiempo de ejecución**: Robolectric no publica
  binarios Room para ARM64; la migración 3→4 se validó con SQLite real por JDBC
  (`CatalogMigrationAndSortTest`), no sobre una base de usuario en dispositivo.
- **Actualización sobre la app instalada**: la firma es la misma configuración de
  depuración; la conservación de datos se apoya en el `applicationId` sin cambios
  y en la migración Room, pero no se ejecutó una actualización real sobre el
  dispositivo.
