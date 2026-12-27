package com.jyan.nebulatv.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Descarga el APK y el ZIP del último Release y los deja en
 * Download/NebulaTV/ sin pedir al usuario que elija carpeta.
 *
 * Android 10+ usa MediaStore (no requiere permisos de almacenamiento).
 * Android 8/9 escribe directamente en la carpeta pública de Descargas.
 */
object UpdateDownloader {
    const val DEFAULT_BASE_URL = "https://github.com/jyan/NebulaTV/releases/latest/download"
    const val FOLDER = "NebulaTV"
    private const val APK = "NebulaTV.apk"
    private const val ZIP = "NebulaTV.zip"

    data class Result(val message: String, val files: List<Uri>)

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun downloadLatest(context: Context, baseUrl: String): Result = withContext(Dispatchers.IO) {
        val base = baseUrl.trim().trimEnd('/').ifBlank { DEFAULT_BASE_URL }
        val saved = ArrayList<Uri>(2)
        val targets = listOf(
            APK to "application/vnd.android.package-archive",
            ZIP to "application/zip",
        )
        for ((name, mime) in targets) {
            val request = Request.Builder()
                .url("$base/$name")
                .header("Accept", "application/octet-stream")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("$name: HTTP ${response.code} (${base}/$name)")
                }
                val body = response.body ?: throw IOException("$name: respuesta vacía")
                saved += save(context, name, mime, body.byteStream())
            }
        }
        Result("APK y ZIP guardados en Download/$FOLDER/", saved)
    }

    private fun save(context: Context, name: String, mime: String, input: java.io.InputStream): Uri {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/$FOLDER")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("No se pudo crear Download/$FOLDER/$name")
            try {
                resolver.openOutputStream(uri)?.use { out -> input.use { it.copyTo(out) } }
                    ?: throw IOException("No se pudo abrir Download/$FOLDER/$name")
                resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
                return uri
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }
        }
        @Suppress("DEPRECATION")
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), FOLDER)
        if (!dir.exists() && !dir.mkdirs()) throw IOException("No se pudo crear ${dir.absolutePath}")
        val file = File(dir, name)
        input.use { source -> FileOutputStream(file).use { target -> source.copyTo(target) } }
        return Uri.fromFile(file)
    }
}
