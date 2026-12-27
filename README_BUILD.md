# NEBULA IPTV — Código fuente

App Android TV (Kotlin + Jetpack Compose) para X88 PRO 13 (RK3528, Android 13).

Paquete: `com.jyan.nebulatv` · Versión: 1.7.0 (`versionCode 9`)

## Requisitos para compilar

- JDK 17
- Android SDK Platform 35 + Build Tools 35.0.0
- Gradle 8.11.1 (incluido por wrapper)

## Compilar sin PC (GitHub Actions)

1. Sube esta carpeta a un repositorio de GitHub.
2. Pestaña **Actions → Compilar APK → Run workflow**.
3. Al terminar, descarga el artefacto **NebulaTV-apk** (contiene `NebulaTV.apk`).

## Compilar el APK en un PC

1. Crea `local.properties` en la raíz de `nebula/` con la ruta de tu SDK:

```properties
sdk.dir=/ruta/a/Android/Sdk
```

2. Ejecuta:

```bash
./gradlew assembleDebug
```

Para el APK de Release (el que se entrega):

```bash
./gradlew assembleRelease
```

Pruebas del motor progresivo (JVM, sin dispositivo):

```bash
./gradlew testDebugUnitTest
```

El informe de pruebas queda en `app/build/reports/tests/testDebugUnitTest/` y la
prueba de carga escribe sus métricas en `app/build/reports/load-test.txt`.

El APK queda en:

```
app/build/outputs/apk/debug/app-debug.apk
app/build/outputs/apk/release/app-release.apk
```

Para entregarlo con el nombre final:

```bash
cp app/build/outputs/apk/debug/app-debug.apk NebulaTV.apk
```

## Estructura principal

- `app/src/main/java/com/jyan/nebulatv/` — código Kotlin
  - `data/db/` — Room: catálogo local (TV/Películas/Series) y EPG
  - `data/` — Xtream, M3U, EPG, repositorio y respaldo JSON
  - `player/` — reproductor Media3/ExoPlayer (buffer, anti-freeze, failover)
  - `ui/` — Compose TV: Live TV 4 zonas, VOD, ajustes, login
- `app/src/main/AndroidManifest.xml` — permisos y configuración TV
- `INSTRUCCIONES.md` — instalación en el X88 PRO 13

## Nota

No se incluye `local.properties` ni carpetas de build (`.gradle/`, `build/`).
El APK compilado se entrega como `NebulaTV.apk`.
