package com.jyan.nebulatv.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import kotlinx.serialization.serializer
import java.io.File
import java.io.FileOutputStream

/**
 * Almacén JSON local con escritura atómica y copia de seguridad.
 *
 * Antes se borraba el archivo bueno antes de renombrar el temporal: si Android mataba el proceso
 * en ese instante, la lista desaparecía. Ahora el archivo anterior se copia a `.bak`, se escribe y
 * se sincroniza el temporal, y solo entonces se sustituye el principal. Al leer, si el principal
 * está corrupto se usa automáticamente la copia de seguridad.
 */
@OptIn(ExperimentalSerializationApi::class)
class JsonStore(private val context: Context) {
    val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val writeLock = Mutex()

    suspend fun <T> load(name: String, default: T, serializer: KSerializer<T>): T = withContext(Dispatchers.IO) {
        val file = File(context.filesDir, "$name.json")
        val backup = File(context.filesDir, "$name.bak")
        read(file, serializer)?.let { return@withContext it }
        read(backup, serializer)?.let { recovered ->
            // Restaura la copia buena para que el siguiente arranque no dependa del .bak.
            runCatching { backup.copyTo(file, overwrite = true) }
            return@withContext recovered
        }
        default
    }

    private fun <T> read(file: File, serializer: KSerializer<T>): T? = try {
        if (file.exists() && file.length() > 0) {
            file.inputStream().use { json.decodeFromStream(serializer, it) }
        } else null
    } catch (_: Throwable) {
        null
    }

    /** Devuelve true solo si el archivo principal quedó escrito y sincronizado. */
    suspend fun <T> save(name: String, value: T, serializer: KSerializer<T>): Boolean = withContext(Dispatchers.IO) {
        writeLock.withLock {
            val file = File(context.filesDir, "$name.json")
            val backup = File(context.filesDir, "$name.bak")
            val tmp = File(context.filesDir, "$name.tmp")
            try {
                FileOutputStream(tmp).use { out ->
                    json.encodeToStream(serializer, value, out)
                    out.flush()
                    out.fd.sync()
                }
                if (file.exists() && file.length() > 0) {
                    runCatching { file.copyTo(backup, overwrite = true) }
                }
                if (file.exists() && !file.delete()) {
                    tmp.copyTo(file, overwrite = true)
                } else if (!tmp.renameTo(file)) {
                    tmp.copyTo(file, overwrite = true)
                }
                if (tmp.exists()) tmp.delete()
                file.exists() && file.length() > 0
            } catch (_: Throwable) {
                runCatching { tmp.delete() }
                false
            }
        }
    }

    suspend inline fun <reified T> load(name: String, default: T): T = load(name, default, serializer<T>())

    suspend inline fun <reified T> save(name: String, value: T): Boolean = save(name, value, serializer<T>())
}
