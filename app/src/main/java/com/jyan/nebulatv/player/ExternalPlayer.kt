package com.jyan.nebulatv.player

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

object ExternalPlayer {
    data class Target(
        val label: String,
        val packageName: String,
        /** true = la app acepta posición por Intent de forma conocida; false/null = no confirmado. */
        val supportsPosition: Boolean? = null,
    )

    val targets = listOf(
        Target("VLC", "org.videolan.vlc", supportsPosition = true),
        Target("MX Player", "com.mxtech.videoplayer.ad", supportsPosition = true),
        Target("MPV", "is.xyz.mpv", supportsPosition = true),
        Target("Kodi", "org.xbmc.kodi", supportsPosition = false),
    )

    fun supportsPositionFor(preferred: String): Boolean? =
        targets.firstOrNull { it.label.equals(preferred, true) }?.supportsPosition

    /**
     * Abre el stream en un reproductor externo. Devuelve null si se abrió bien o el mensaje del problema.
     * Nunca lanza excepciones: antes un fallo al abrir cerraba la app.
     * [positionMs] es la posición exacta a continuar (ms). Se pasa por los extras conocidos de cada reproductor.
     */
    fun launch(context: Context, item: PlayItem, preferred: String, positionMs: Long = 0L): String? {
        val uri = try {
            Uri.parse(item.url)
        } catch (e: Exception) {
            return "La dirección del canal no es válida"
        }
        val userAgent = item.headers.entries.firstOrNull { it.key.equals("User-Agent", true) && it.value.isNotBlank() }?.value
            ?: "VLC/3.0.20 LibVLC/3.0.20"
        val headerPairs = item.headers.filterKeys { !it.equals("User-Agent", true) }
            .flatMap { listOf(it.key, it.value) }.toTypedArray()
        val mime = when {
            item.url.contains(".m3u8", true) -> "application/x-mpegURL"
            item.url.startsWith("rtmp://", true) -> "video/*"
            else -> "video/*"
        }

        fun build(pkg: String?): Intent = Intent(Intent.ACTION_VIEW).apply {
            // setDataAndType: asignar el tipo después borraba la URL y el reproductor se cerraba.
            setDataAndType(uri, mime)
            pkg?.let { setPackage(it) }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra("title", item.title)
            putExtra("User-Agent", userAgent)
            putExtra("headers", arrayOf("User-Agent", userAgent) + headerPairs)
            if (positionMs > 0L) {
                val pos = positionMs.coerceAtLeast(0L)
                // VLC (ms)
                putExtra("position", pos)
                putExtra("from_start", false)
                // MX Player (ms, int) y resultado opcional
                putExtra("position", pos.toInt())
                putExtra("return_result", true)
                // MPV / genéricos
                putExtra("seek_position", pos)
                putExtra("start_position", pos)
                // Algunos reproductores usan segundos
                putExtra("position_ms", pos)
                putExtra("seconds", (pos / 1000L).toInt())
            }
        }

        val preferredPkg = targets.firstOrNull { it.label.equals(preferred, true) }?.packageName
        val candidates = (listOfNotNull(preferredPkg) + targets.map { it.packageName }).distinct()
        for (pkg in candidates) {
            try {
                context.startActivity(build(pkg))
                return null
            } catch (_: ActivityNotFoundException) {
                // no instalado: se prueba el siguiente
            } catch (_: Throwable) {
            }
        }
        return try {
            context.startActivity(Intent.createChooser(build(null), "Abrir con").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            null
        } catch (_: ActivityNotFoundException) {
            "No hay ningún reproductor externo instalado (instala VLC o MX Player)"
        } catch (e: Throwable) {
            "No se pudo abrir el reproductor externo: ${e.message}"
        }
    }
}
