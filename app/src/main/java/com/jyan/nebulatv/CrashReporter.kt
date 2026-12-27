package com.jyan.nebulatv

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/** Escribe el stack trace de cualquier crash en Descargas para poder diagnosticarlo sin logcat. */
object CrashReporter {
    private const val TAG = "IPTVUltraCrash"
    const val FILE_NAME = "iptv_ultra_crash.txt"
    private val marks = mutableListOf<String>()

    fun mark(stage: String) {
        marks += "${System.currentTimeMillis()} $stage"
        if (marks.size > 60) marks.removeAt(0)
    }

    fun install(context: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val sw = StringWriter()
            throwable.printStackTrace(PrintWriter(sw))
            val report = buildString {
                append("IPTV Ultra crash report\n")
                append("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})\n")
                append("Android: ${Build.VERSION.RELEASE} / SDK ${Build.VERSION.SDK_INT}\n")
                append("Thread: ${thread.name}\n\n")
                append("Stages:\n")
                marks.forEach { append("  $it\n") }
                append("\nStack trace:\n")
                append(sw.toString())
            }
            writeToDownloads(context.applicationContext, report)
            runCatching {
                val manager = context.applicationContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                manager?.setPrimaryClip(ClipData.newPlainText("IPTV Ultra crash", report))
            }
            Log.e(TAG, report)
            previous?.uncaughtException(thread, throwable)
                ?: System.exit(1)
        }
    }

    /** Copia el último informe guardado al portapapeles para poder pegarlo en el chat. */
    @Suppress("DEPRECATION")
    fun copyLastReportToClipboard(context: Context): Boolean {
        return try {
            val resolver = context.applicationContext.contentResolver
            val cursor = resolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Downloads._ID),
                "${MediaStore.Downloads.DISPLAY_NAME} LIKE ?",
                arrayOf("$FILE_NAME%"),
                "${MediaStore.Downloads.DATE_ADDED} DESC",
            )
            val text = cursor?.use { c ->
                if (!c.moveToFirst()) null
                else {
                    val id = c.getLong(c.getColumnIndexOrThrow(MediaStore.Downloads._ID))
                    val uri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id)
                    resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }
            }?.takeIf { it.isNotBlank() }
                ?: File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), FILE_NAME)
                    .takeIf { it.exists() }?.readText()
            if (text.isNullOrBlank()) return false
            val manager = context.applicationContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return false
            manager.setPrimaryClip(ClipData.newPlainText("IPTV Ultra crash", text))
            true
        } catch (e: Exception) {
            Log.e(TAG, "No se pudo copiar el informe", e)
            false
        }
    }

    fun writeToDownloads(context: Context, text: String) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, FILE_NAME)
                    put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
                resolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } else {
                @Suppress("DEPRECATION")
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                File(dir, FILE_NAME).writeText(text)
            }
        } catch (e: Exception) {
            Log.e(TAG, "No se pudo escribir el informe de crash", e)
        }
    }
}
