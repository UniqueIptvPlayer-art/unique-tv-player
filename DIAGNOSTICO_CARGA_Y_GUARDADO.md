# NebulaTV — revisión del motor de carga y guardado

## Base revisada

Archivo recibido: `NebulaTV.zip` (6 de diciembre de 2026). Se ha inspeccionado el código fuente incluido en ese ZIP, no una copia anterior.

## Hallazgos confirmados en el código recibido

1. **Xtream no era streaming de extremo a extremo.** `streamArray()` leía el JSON desde el stream HTTP, pero acumulaba todos los objetos transformados en un `ArrayList<T>`. `XtreamApi.fetch()` esperaba a completar TV, películas y series antes de devolver un resultado.
2. **Una respuesta JSON cortada podía aceptarse como descarga correcta.** Si ya se había leído algún elemento, `streamArray()` ignoraba una excepción de parseo y devolvía el prefijo recibido. Eso permitía reemplazar una sección completa por una sección incompleta.
3. **M3U leía línea a línea, pero conservaba todos los elementos en tres listas** (`channels`, `movies`, `series`) antes de devolverlos. Por tanto, tampoco guardaba progresivamente en Room.
4. **El guardado creaba una segunda representación completa en memoria.** `CatalogDbStore.rowsFor()` construía una lista de entidades y serializaba cada elemento antes de llamar a Room.
5. **Los errores de serialización se ocultaban.** En el código recibido, `rowsFor()`/`vodRow()` descartaban silenciosamente elementos cuyo JSON no se podía serializar. La aplicación podía terminar con menos registros sin declarar el error.
6. **El repositorio publicaba los datos nuevos antes de confirmar Room.** Si el guardado fallaba, `StateFlow` podía mostrar temporalmente el catálogo nuevo aunque la base local siguiera teniendo el anterior.
7. **Las claves M3U no estaban aisladas por lista.** La identidad calculada no incluía el ID de la playlist, mientras que la clave primaria de Room es global. Dos listas con el mismo canal podían colisionar y sobrescribirse.
8. **La carga desde Room también materializa todo el catálogo.** `CatalogDbStore.loadInto()` usa `dao.all()`, agrupa todas las filas y vuelve a reconstruir listas completas en memoria. La interfaz y los índices siguen dependiendo de esas listas.
9. **La ruta de actualización Xtream tiene peticiones secuenciales y reintentos.** Hay un límite total de 10 minutos por llamada HTTP y la descarga de TV, películas y series se ejecuta en secuencia. Los reintentos de sección y de operación podían multiplicar la espera.

## Cambios aplicados en esta revisión

- `XtreamApi.streamArray()` ahora rechaza una respuesta JSON incompleta en vez de aceptar silenciosamente los elementos recibidos antes del error.
- Los errores de memoria (`OutOfMemoryError`) se propagan sin transformarlos en un error de formato.
- El reintento interno de Xtream se limita a errores transitorios de red; no repite errores de formato que no se arreglan esperando.
- Se muestran mensajes de progreso antes de descargar cada sección Xtream (TV, películas y series).
- `CatalogDbStore.savePlaylist()` genera las filas bajo demanda y las inserta en lotes de 300 dentro de una única transacción Room. Si falla la serialización o la escritura, la transacción revierte y conserva el catálogo previo.
- La sustitución masiva del DAO divide también las inserciones en lotes de 400.
- Los errores de serialización de canales, películas o series ya no se ignoran: abortan el guardado para evitar una lista guardada incompleta.
- `AppRepository.setPlaylistData()` confirma primero la escritura en Room y solo después publica el nuevo catálogo en `StateFlow`.
- Los identificadores M3U incorporan el ID de la playlist para evitar colisiones entre listas distintas.

## Lo que todavía NO está resuelto

Esta revisión mejora integridad, diagnóstico y presión de memoria durante la persistencia, pero **no convierte todavía el motor en streaming real de extremo a extremo**:

- Xtream todavía devuelve `List` y mantiene los resultados completos en memoria.
- M3U todavía acumula los modelos completos antes de guardarlos.
- La interfaz sigue cargando todas las filas desde Room y reconstruyendo listas completas.
- No existe todavía una tabla de staging/generaciones para descargar y publicar bloques progresivamente sin tocar el catálogo anterior.
- No se ha implementado paginación/consulta bajo demanda en las pantallas Compose.
- La descarga por categorías Xtream sigue siendo secuencial cuando el proveedor no devuelve una lista global.

Por eso no se debe presentar esta revisión como solución definitiva para listas de cientos de miles de elementos. La solución estructural requiere: tabla de staging por generación, escritura por lotes durante la lectura de red, validación de final de descarga, intercambio transaccional de generación y pantallas basadas en consultas/paginación de Room.

## Verificación

- El ZIP original recibido se pudo listar y pasó `unzip -t`.
- Se aplicaron los cambios descritos en el código fuente.
- Se intentó ejecutar `./gradlew :app:compileDebugKotlin --no-daemon`.
- **La compilación no pudo completarse** porque el entorno no pudo resolver `services.gradle.org` (`UnknownHostException`) y no tenía la distribución Gradle 8.11.1 en caché.
- No se ha generado ni probado un APK de esta revisión. Se necesita compilarla en OpenCode/Android Studio con acceso a Gradle y después probarla con la URL/lista real del usuario.

## Siguiente fase técnica recomendada

Implementar el flujo completo por bloques y la lectura paginada desde Room. No aumentar más los timeouts ni añadir más reintentos como sustituto de esa arquitectura.

---

# Resolución V2 (6 de diciembre de 2026)

Los puntos pendientes de la revisión anterior se han resuelto con el motor
progresivo por generaciones descrito en `CAMBIOS_V2.md`:

- **Xtream ya no acumula el catálogo**: `streamCatalog()` decodifica objeto a
  objeto y entrega cada elemento al motor; ya no existe `ArrayList` del catálogo
  completo en el flujo principal.
- **M3U ya no acumula modelos**: `streamReader()`/`streamUrl()`/`streamUri()`
  emiten cada elemento al completarse. `parseReader()` se conserva solo por
  compatibilidad.
- **Escritura progresiva**: buffer de 300 filas, transacciones cortas en
  `Dispatchers.IO`, sin segunda copia completa del catálogo.
- **Staging y activación**: tablas `catalog_generations`, `catalog_active` y
  `catalog_items`; la generación anterior sigue visible hasta validar y activar
  la nueva. Fallo/cancelación/cierre inesperado conserva la última lista válida.
- **JSON truncado**: se detecta el final incompleto y los bytes sobrantes; la
  sección no se activa.
- **Errores de serialización**: ya no se descartan filas; abortan la generación.
- **Paginación**: el catálogo se consulta con `LIMIT/OFFSET` y agregados SQL; las
  pantallas no mantienen TV, películas y series completas a la vez.
- **Progreso real**: la tarjeta de progreso muestra lista, conexión, sección,
  estado, recibidos, guardados, lotes, tiempo, velocidad, bytes, validación,
  errores y disponibilidad del catálogo anterior.
- **Cancelación**: corta la red, cierra la conexión, borra el staging (incluso
  bajo cancelación) y conserva la lista activa.
- **Migración 2→3 real** sin borrado destructivo.

Verificación detallada en `PRUEBAS_Y_RESULTADOS.md`.
