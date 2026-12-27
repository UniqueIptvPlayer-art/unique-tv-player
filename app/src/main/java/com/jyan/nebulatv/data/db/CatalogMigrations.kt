package com.jyan.nebulatv.data.db

/**
 * SQL de migraciones del catálogo, separado de la base Room para poder
 * probarlo con SQLite real en la JVM (el host ARM64 no ejecuta Room nativo).
 *
 * Nunca borra ni reescribe filas: solo añade columnas con valor por defecto,
 * de modo que una lista ya descargada sigue funcionando tras actualizar.
 */
internal object CatalogMigrations {
    val V3_TO_V4: List<String> = listOf(
        "ALTER TABLE `catalog_items` ADD COLUMN `source_order` INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE `catalog_items` ADD COLUMN `added_at` INTEGER NOT NULL DEFAULT 0",
    )
}
