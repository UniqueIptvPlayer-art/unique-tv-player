package com.jyan.nebulatv.data

import android.util.Xml
import com.jyan.nebulatv.data.model.Program
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Parser XMLTV por streaming.
 *
 * Además de `tvg-id`, guarda alias por `display-name` normalizado. Así un canal M3U sin tvg-id
 * (pero con tvg-name o nombre igual al de la guía) también encuentra su programación.
 */
object XmlTvParser {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(120, java.util.concurrent.TimeUnit.SECONDS)
        .callTimeout(0, java.util.concurrent.TimeUnit.MILLISECONDS)
        .build()
    private val fullFormat = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
    private val shortFormat = SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }

    /** Normaliza títulos y nombres para comparar "La 1 HD", "la1-hd" y "LA 1" como el mismo canal. */
    fun normalizeName(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace("\\p{M}+".toRegex(), "")
            .lowercase(Locale.ROOT)
            .replace("[^a-z0-9]+".toRegex(), "")

    suspend fun parseUrl(
        url: String,
        wanted: Set<String>? = null,
        wantedNames: Set<String>? = null,
        fromMs: Long = 0L,
        toMs: Long = Long.MAX_VALUE,
    ): Map<String, List<Program>> = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("User-Agent", "NebulaTVBox/1.0").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
            val raw = response.body?.byteStream() ?: throw IllegalStateException("EPG vacío")
            val stream = if (url.substringBefore('?').endsWith(".gz", true)) java.util.zip.GZIPInputStream(raw) else raw
            parse(stream, wanted, wantedNames, fromMs, toMs)
        }
    }

    /**
     * @param wanted ids de canal que interesan (null = todos)
     * @param wantedNames nombres de canal que interesan (tvg-name / nombre visible)
     * @param fromMs / toMs ventana de tiempo que interesa guardar
     */
    fun parse(
        stream: java.io.InputStream,
        wanted: Set<String>? = null,
        wantedNames: Set<String>? = null,
        fromMs: Long = 0L,
        toMs: Long = Long.MAX_VALUE,
    ): Map<String, List<Program>> {
        val parser = Xml.newPullParser()
        parser.setInput(stream, null)
        val result = mutableMapOf<String, MutableList<Program>>()
        val channelNames = mutableMapOf<String, MutableList<String>>()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "channel") {
                val id = parser.getAttributeValue(null, "id").orEmpty()
                val names = mutableListOf<String>()
                var depth = 1
                while (depth > 0 && parser.next() != XmlPullParser.END_DOCUMENT) {
                    when (parser.eventType) {
                        XmlPullParser.START_TAG -> {
                            if (parser.name == "display-name") {
                                names += parser.nextText().orEmpty().trim()
                            } else depth++
                        }
                        XmlPullParser.END_TAG -> depth--
                    }
                }
                if (id.isNotBlank()) channelNames[id] = names.filter { it.isNotBlank() }.toMutableList()
            }
            if (event == XmlPullParser.START_TAG && parser.name == "programme") {
                // Los atributos solo existen en la etiqueta de apertura: hay que leerlos antes de recorrer el contenido.
                val channel = parser.getAttributeValue(null, "channel").orEmpty()
                val start = parseTime(parser.getAttributeValue(null, "start"))
                val end = parseTime(parser.getAttributeValue(null, "stop"))
                val idMatch = wanted == null || channel in wanted
                val nameMatch = wantedNames != null && channelNames[channel].orEmpty().any { normalizeName(it) in wantedNames }
                val keep = channel.isNotBlank() && (idMatch || nameMatch) && end > fromMs && start < toMs
                val title = mutableListOf<String>()
                val desc = mutableListOf<String>()
                val category = mutableListOf<String>()
                var icon = ""
                var depth = 1
                while (depth > 0 && parser.next() != XmlPullParser.END_DOCUMENT) {
                    when (parser.eventType) {
                        XmlPullParser.START_TAG -> {
                            if (keep) {
                                when (parser.name) {
                                    "title" -> title += parser.nextText().orEmpty()
                                    "desc" -> desc += parser.nextText().orEmpty()
                                    "category" -> category += parser.nextText().orEmpty()
                                    "icon" -> { icon = parser.getAttributeValue(null, "src").orEmpty(); depth++ }
                                    else -> depth++
                                }
                            } else {
                                depth++
                            }
                        }
                        XmlPullParser.END_TAG -> depth--
                    }
                }
                if (keep) {
                    result.getOrPut(channel) { mutableListOf() } += Program(
                        channelId = channel,
                        title = title.firstOrNull() ?: "Sin título",
                        description = desc.firstOrNull().orEmpty(),
                        start = start,
                        end = end,
                        category = category.firstOrNull().orEmpty(),
                        icon = icon,
                    )
                }
            }
            event = parser.next()
        }
        stream.close()
        val out = LinkedHashMap<String, List<Program>>()
        result.forEach { (id, list) ->
            val sorted = list.sortedBy { p -> p.start }
            out[id] = sorted
            // Solo se guardan alias que realmente puede buscar algún canal del M3U. Antes se
            // duplicaba la lista por cada display-name del XMLTV, multiplicando la caché EPG.
            if (wantedNames != null) {
                channelNames[id].orEmpty()
                    .map { normalizeName(it) }
                    .filter { it.isNotBlank() && it in wantedNames }
                    .distinct()
                    .take(3)
                    .forEach { normalized ->
                        val key = "name:$normalized"
                        if (key.length > 5 && !out.containsKey(key)) out[key] = sorted
                    }
            }
        }
        return out
    }

    private fun parseTime(value: String?): Long {
        if (value.isNullOrBlank()) return 0L
        return try { fullFormat.parse(value)?.time ?: 0L } catch (_: Exception) {
            try { shortFormat.parse(value.take(14))?.time ?: 0L } catch (_: Exception) { 0L }
        }
    }
}
