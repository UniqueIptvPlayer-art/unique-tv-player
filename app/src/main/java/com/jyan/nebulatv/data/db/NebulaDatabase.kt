package com.jyan.nebulatv.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [CatalogEntity::class, CatalogGenerationEntity::class, CatalogActiveEntity::class, EpgEntity::class],
    version = 4,
    exportSchema = false,
)
abstract class NebulaDatabase : RoomDatabase() {
    abstract fun catalogDao(): CatalogDao
    abstract fun epgDao(): EpgDao

    companion object {
        @Volatile
        private var instance: NebulaDatabase? = null

        /**
         * v1 nunca se distribuyó con este esquema; se recrea la tabla antigua
         * para que la migración a generaciones pueda copiarla.
         */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `catalog_items` (" +
                        "`id` TEXT NOT NULL, `playlist_id` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                        "`stream_id` TEXT NOT NULL, `category_id` TEXT NOT NULL, `category_name` TEXT NOT NULL, " +
                        "`type` TEXT NOT NULL, `logo` TEXT NOT NULL, `epg_id` TEXT NOT NULL, `url` TEXT NOT NULL, " +
                        "`country` TEXT NOT NULL, `country_code` TEXT NOT NULL, `country_name` TEXT NOT NULL, " +
                        "`group_name` TEXT NOT NULL, `playlist_updated` INTEGER NOT NULL, `payload` TEXT NOT NULL, " +
                        "PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `epg_programs` (" +
                        "`program_id` TEXT NOT NULL, `channel_id` TEXT NOT NULL, `epg_id` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, `start_time` INTEGER NOT NULL, `end_time` INTEGER NOT NULL, " +
                        "`description` TEXT NOT NULL, `payload` TEXT NOT NULL, PRIMARY KEY(`program_id`))",
                )
            }
        }

        /**
         * Migración real 2 → 3: el catálogo existente se conserva. Cada fila
         * antigua pasa a una generación "migrated-…" completa y se activa; las
         * credenciales/URLs viven en los JSON de metadatos y no se tocan.
         */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `catalog_generations` (" +
                        "`generation_id` TEXT NOT NULL, `playlist_id` TEXT NOT NULL, `content_type` TEXT NOT NULL, " +
                        "`status` TEXT NOT NULL, `started_at` INTEGER NOT NULL, `finished_at` INTEGER NOT NULL, " +
                        "`items_received` INTEGER NOT NULL, `items_saved` INTEGER NOT NULL, `batches` INTEGER NOT NULL, " +
                        "`error` TEXT NOT NULL, `validation` TEXT NOT NULL, PRIMARY KEY(`generation_id`))",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_catalog_generations_playlist_id` ON `catalog_generations` (`playlist_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_catalog_generations_status` ON `catalog_generations` (`status`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `catalog_active` (" +
                        "`playlist_id` TEXT NOT NULL, `content_type` TEXT NOT NULL, `generation_id` TEXT NOT NULL, " +
                        "`activated_at` INTEGER NOT NULL, PRIMARY KEY(`playlist_id`, `content_type`))",
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `catalog_items_new` (" +
                        "`item_key` TEXT NOT NULL, `playlist_id` TEXT NOT NULL, `generation_id` TEXT NOT NULL, " +
                        "`name` TEXT NOT NULL, `stream_id` TEXT NOT NULL, `category_id` TEXT NOT NULL, " +
                        "`category_name` TEXT NOT NULL, `type` TEXT NOT NULL, `logo` TEXT NOT NULL, " +
                        "`epg_id` TEXT NOT NULL, `epg_name` TEXT NOT NULL, `url` TEXT NOT NULL, " +
                        "`country` TEXT NOT NULL, `country_code` TEXT NOT NULL, `country_name` TEXT NOT NULL, " +
                        "`group_name` TEXT NOT NULL, `genre` TEXT NOT NULL, `year` TEXT NOT NULL, " +
                        "`description` TEXT NOT NULL, `playlist_updated` INTEGER NOT NULL, `payload` TEXT NOT NULL, " +
                        "PRIMARY KEY(`playlist_id`, `generation_id`, `type`, `item_key`))",
                )

                // Generaciones de migración: una por lista y tipo de contenido.
                db.execSQL(
                    "INSERT OR REPLACE INTO `catalog_generations` " +
                        "(`generation_id`, `playlist_id`, `content_type`, `status`, `started_at`, `finished_at`, " +
                        "`items_received`, `items_saved`, `batches`, `error`, `validation`) " +
                        "SELECT 'migrated-' || playlist_id || '-' || type, playlist_id, type, 'COMPLETED', 0, 0, " +
                        "COUNT(*), COUNT(*), 0, '', 'Migración desde esquema 2' " +
                        "FROM `catalog_items` GROUP BY playlist_id, type",
                )
                // Copia de filas. Las columnas nuevas se rellenan de forma segura;
                // el payload conserva los metadatos completos del modelo.
                db.execSQL(
                    "INSERT OR REPLACE INTO `catalog_items_new` " +
                        "(`item_key`, `playlist_id`, `generation_id`, `name`, `stream_id`, `category_id`, " +
                        "`category_name`, `type`, `logo`, `epg_id`, `epg_name`, `url`, `country`, `country_code`, " +
                        "`country_name`, `group_name`, `genre`, `year`, `description`, `playlist_updated`, `payload`) " +
                        "SELECT id, playlist_id, 'migrated-' || playlist_id || '-' || type, name, stream_id, category_id, " +
                        "category_name, type, logo, epg_id, '', url, country, country_code, country_name, group_name, " +
                        "'', '', '', playlist_updated, payload FROM `catalog_items`",
                )
                db.execSQL(
                    "INSERT OR REPLACE INTO `catalog_active` (`playlist_id`, `content_type`, `generation_id`, `activated_at`) " +
                        "SELECT playlist_id, type, 'migrated-' || playlist_id || '-' || type, 0 " +
                        "FROM `catalog_items` GROUP BY playlist_id, type",
                )
                db.execSQL("DROP TABLE `catalog_items`")
                db.execSQL("ALTER TABLE `catalog_items_new` RENAME TO `catalog_items`")

                db.execSQL("CREATE INDEX IF NOT EXISTS `index_catalog_items_playlist_id_generation_id_type` ON `catalog_items` (`playlist_id`, `generation_id`, `type`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_catalog_items_playlist_id_generation_id_country_name` ON `catalog_items` (`playlist_id`, `generation_id`, `country_name`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_catalog_items_playlist_id_generation_id_group_name` ON `catalog_items` (`playlist_id`, `generation_id`, `group_name`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_catalog_items_playlist_id_generation_id_name` ON `catalog_items` (`playlist_id`, `generation_id`, `name`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_catalog_items_category_id` ON `catalog_items` (`category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_catalog_items_item_key` ON `catalog_items` (`item_key`)")

                // La tabla EPG conserva su esquema; si faltaba, se crea.
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `epg_programs` (" +
                        "`program_id` TEXT NOT NULL, `channel_id` TEXT NOT NULL, `epg_id` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, `start_time` INTEGER NOT NULL, `end_time` INTEGER NOT NULL, " +
                        "`description` TEXT NOT NULL, `payload` TEXT NOT NULL, PRIMARY KEY(`program_id`))",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_epg_programs_channel_id` ON `epg_programs` (`channel_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_epg_programs_epg_id` ON `epg_programs` (`epg_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_epg_programs_start_time` ON `epg_programs` (`start_time`)")
            }
        }

        /**
         * Migración real 3 → 4: añade el orden original del proveedor y la
         * fecha de incorporación. No se borra ni se reescribe ninguna fila y
         * las credenciales siguen viviendo fuera del catálogo.
         */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                CatalogMigrations.V3_TO_V4.forEach { db.execSQL(it) }
            }
        }

        fun get(context: Context): NebulaDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    NebulaDatabase::class.java,
                    "nebula_tv.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { instance = it }
            }
    }
}
