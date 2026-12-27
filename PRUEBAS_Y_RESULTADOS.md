# NebulaTV V2 — pruebas y resultados

Fecha: 6 de diciembre de 2026 · Equipo de compilación: ARM64, Ubuntu 24.04 (proot),
JDK 17, Android SDK 35, Gradle 8.11.1.

Los resultados de este documento son los obtenidos realmente en este entorno. No
se incluyen cifras de un dispositivo que no se haya ejecutado.

## 1. Pruebas unitarias JVM

Comando:

```bash
./gradlew testDebugUnitTest --no-daemon
```

Resultado final: **BUILD SUCCESSFUL** · **38 pruebas, 0 fallos, 0 omitidas**.

| Suite | Pruebas | Fallos | Qué demuestra |
|---|---:|---:|---|
| `CatalogGenerationEngineTest` | 10 | 0 | Lotes de 300; activación solo tras validar; rollback ante error de Room; generación vacía no activa; cancelación borra staging y conserva la activa; duplicados; misma identidad en dos listas no se sobrescribe; recuperación tras cierre; puntero huérfano; validación por recuento real |
| `CatalogRowMapperTest` | 5 | 0 | Serialización/deserialización de canal y VOD; tipo no soportado falla; payload corrupto se detecta; clasificación y claves |
| `M3uStreamingTest` | 8 | 0 | 5.000 elementos emitidos mientras se lee (primer elemento antes de la mitad del texto); metadatos; metadatos incompletos; línea mala continúa; clasificación; lista vacía = error; fallo de red a mitad; cancelación en el elemento 10 |
| `XtreamStreamingTest` | 8 | 0 | Catálogo pequeño con categorías; 5.000 elementos uno a uno; JSON truncado detectado; respuesta vacía = error; HTTP 401 sin reintento; red cortada; respaldo por categoría; cancelación a mitad |
| `ArchitecturePaginationTest` | 6 | 0 | DAO con `LIMIT/OFFSET` y sin `all()` de catálogo; pantallas sin listas completas; uso real de APIs paginadas; progreso desde el motor; favoritos no tocados por generaciones; staging + parsers progresivos |
| `LoadProbeTest` | 1 | 0 | Carga reproducible de 30.000 M3U y 30.000 Xtream con escritura por lotes |
| **Total** | **38** | **0** | |

## 2. Prueba de carga

`LoadProbeTest` genera un conjunto reproducible (no usa listas privadas):

- M3U: 30.000 canales con `tvg-id`, nombre, logo y grupo.
- Xtream: 20.000 canales TV + 5.000 películas + 5.000 series mediante
  `MockWebServer`.

Mide el motor real: parser progresivo → buffer de 300 → serialización → escritura
SQLite por lotes con las mismas claves e índices que Room. El heap se muestrea cada
20 ms con `Runtime.totalMemory() - freeMemory()`.

Resultado real (JVM de pruebas, heap máximo 1024 MB):

```
M3U     items=30000  guardados=30000  lotes=100  total=19948 ms
        escritura=7193 ms  parseo=12755 ms  heapPico=70 MB  error=none  validacion=OK

Xtream  TV=20000  peliculas=5000  series=5000  guardados=30000  lotes=101
        total=10870 ms  escritura=1895 ms  descargaYParseo=8975 ms
        heapPico=84 MB  error=none  validacion=OK
```

Comprobaciones del test: todos los elementos se guardaron, el recuento en la base
coincide, ningún lote supera 300 filas y la generación se completó validada.

### Honestidad sobre la medición

- La escritura es **SQLite JDBC** sobre el mismo esquema de claves e índices, no
  Room sobre Android. En este contenedor ARM64, Robolectric no puede ejecutar Room
  porque `nativeruntime-dist-compat` solo publica binarios `linux/x86_64`.
- No hay un dispositivo Android conectado (sin ADB), por lo que no se midieron
  tiempos de dispositivo ni memoria del box. Las cifras anteriores son de la JVM
  de este equipo y deben tomarse como orden de magnitud, no como promesa del box.
- La prueba usa listas generadas; no se ha usado una lista real del usuario.

## 3. Pruebas que no se pueden ejecutar aquí

- Pruebas instrumentadas de Room (migración 2→3 real, transacciones, DAO
  paginado) en dispositivo/emulador: requieren Android real.
- Migración de una base de usuario existente: el código de `MIGRATION_2_3` está
  implementado y revisado, pero no se ha ejecutado sobre una base real.
- Reproducción de vídeo/EPG/grabaciones: requieren el box.

Se recomienda ejecutar las pruebas instrumentadas en el X88 PRO 13 o un emulador
antes de publicar la versión.

## 4. Compilación

- `compileDebugKotlin`: correcto.
- `testDebugUnitTest`: correcto (38/38).
- `assembleRelease`: **BUILD SUCCESSFUL** (34 min 41 s en este equipo ARM64).
  APK: `app-release.apk`, 36.736.402 bytes,
  SHA-256 `d238556be6ba0e0137034b870a96edd1a9854dc9378cb374c17893e6f51f9ecd`.
- ZIP de fuentes: ver el tamaño y hash finales en la entrega.
