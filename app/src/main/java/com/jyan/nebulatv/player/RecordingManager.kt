package com.jyan.nebulatv.player

import android.content.Context
import android.net.Uri
import com.jyan.nebulatv.data.AppRepository
import com.jyan.nebulatv.data.SettingsStore
import com.jyan.nebulatv.data.model.Recording
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.UUID

class RecordingManager(
    private val context: Context,
    private val repository: AppRepository,
    @Suppress("UNUSED_PARAMETER") private val settings: SettingsStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient()

    fun recordNow(name: String, url: String, headers: Map<String, String> = emptyMap(), durationMinutes: Int = 0): Recording {
        val recording = Recording(
            id = UUID.randomUUID().toString(),
            name = name,
            url = url,
            startTime = System.currentTimeMillis(),
            durationMinutes = durationMinutes,
            headers = headers,
        )
        repository.addRecording(recording)
        scope.launch { download(recording) }
        return recording
    }

    fun schedule(name: String, url: String, startAt: Long, durationMinutes: Int, headers: Map<String, String> = emptyMap()) {
        val recording = Recording(
            id = UUID.randomUUID().toString(),
            name = name,
            url = url,
            startTime = startAt,
            durationMinutes = durationMinutes,
            headers = headers,
        )
        repository.addRecording(recording)
        scope.launch {
            val wait = startAt - System.currentTimeMillis()
            if (wait > 0) delay(wait.coerceAtMost(24L * 3600 * 1000))
            download(recording)
        }
    }

    /** USB / tarjeta si el ajuste lo pide y hay un volumen extraíble montado; si no, almacenamiento interno. */
    private fun recordingsDir(): File {
        if (settings.current.recordingFolder == "USB") {
            val dirs = context.getExternalFilesDirs("Grabaciones")
            // El índice 0 es el almacenamiento interno; los siguientes son USB / SD.
            val removable = dirs.drop(1).firstOrNull { it != null && android.os.Environment.getExternalStorageState(it) == android.os.Environment.MEDIA_MOUNTED }
            if (removable != null) return removable
            repository.notify("No hay USB montado: se graba en el almacenamiento interno")
        }
        return context.getExternalFilesDir("Grabaciones") ?: File(context.filesDir, "Grabaciones")
    }

    private suspend fun download(recording: Recording) = withContext(Dispatchers.IO) {
        try {
            repository.notify("Grabando ${recording.name}…")
            val requestBuilder = Request.Builder().url(recording.url)
            recording.headers.forEach { (k, v) -> requestBuilder.header(k, v) }
            val destination = recording.filePath.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                ?: Uri.fromFile(File(recordingsDir(), "${System.currentTimeMillis()}.ts").apply { parentFile?.mkdirs() })

            val output = context.contentResolver.openOutputStream(destination, "wt")
                ?: throw IllegalStateException("No se pudo abrir el destino de grabación")
            val deadline = if (recording.durationMinutes > 0) System.currentTimeMillis() + recording.durationMinutes * 60_000L else Long.MAX_VALUE
            client.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
                val input = response.body?.byteStream() ?: throw IllegalStateException("Stream vacío")
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                output.use {
                    while (System.currentTimeMillis() < deadline) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        it.write(buffer, 0, read)
                        total += read
                    }
                    it.flush()
                }
                input.close()
                repository.updateRecording(recording.copy(done = true, filePath = destination.toString()))
                repository.notify("Grabación guardada: ${recording.name} (${total / 1_048_576} MB)")
            }
        } catch (e: Exception) {
            repository.notify("Error de grabación: ${e.message}")
        }
    }
}
