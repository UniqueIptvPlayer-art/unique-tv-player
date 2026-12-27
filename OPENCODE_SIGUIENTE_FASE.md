# Instrucciones para OpenCode — siguiente fase NebulaTV

Trabaja sobre este proyecto y conserva los cambios documentados en `DIAGNOSTICO_CARGA_Y_GUARDADO.md`.

Objetivo: eliminar la acumulación de catálogos completos en memoria y permitir que listas grandes se descarguen y guarden progresivamente sin perder la última versión válida.

Requisitos obligatorios:
1. Diseñar una tabla de staging de catálogo identificada por `playlistId` y `generationId`; no borrar la generación activa durante la descarga.
2. Xtream: decodificar cada elemento y enviarlo a un buffer limitado (p. ej. 300 filas); persistir el buffer en staging y liberar sus referencias. No devolver `List<Channel>`/`List<VodItem>` como resultado principal del proceso.
3. M3U: parser callback/Flow que emita registros a lotes limitados; no acumular `channels`, `movies` y `series` completos.
4. Al completar la descarga, validar que la respuesta terminó correctamente, que la generación no está vacía de forma inesperada y que los contadores coinciden. Solo entonces, dentro de una transacción, activar la nueva generación y eliminar la anterior.
5. Si hay cancelación, timeout, JSON truncado, error de red, error de serialización o error Room, descartar solo el staging y conservar la generación activa.
6. Cambiar las pantallas para consultar Room de forma paginada/por categoría. No llamar `dao.all()` para catálogos grandes ni crear listas completas en `StateFlow`.
7. Mostrar progreso real: bytes si el servidor los informa, sección, elementos leídos, elementos persistidos, duración, errores y si se conserva el catálogo anterior.
8. Evitar reintentar la descarga completa varias veces. Reintentar solo peticiones transitorias con límites explícitos y visibles.
9. Añadir pruebas unitarias/instrumentadas para: JSON truncado, lista vacía, fallo en mitad del lote, cancelación, colisión de IDs entre playlists, rollback y reanudación/recuperación.
10. No afirmar que está terminado sin compilar Release y ejecutar pruebas con una lista real grande. Registrar memoria máxima y tiempos por etapa.

No cambies el reproductor, el diseño visual ni funciones ajenas al motor de catálogo salvo que sea imprescindible para paginación. No inventes datos de proveedores ni simules descargas exitosas.
