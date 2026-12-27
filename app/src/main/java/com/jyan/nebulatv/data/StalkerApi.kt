package com.jyan.nebulatv.data

import com.jyan.nebulatv.data.db.CatalogDbStore
import com.jyan.nebulatv.data.model.Channel
import com.jyan.nebulatv.data.model.Playlist
import com.jyan.nebulatv.util.isAdult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

object StalkerApi {
    private val client = OkHttpClient.Builder().callTimeout(40, TimeUnit.SECONDS).build()
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    data class Result(val channels: List<Channel>, val token: String, val cookie: String)

    suspend fun fetch(playlist: Playlist): Result = withContext(Dispatchers.IO) {
        val portal = playlist.portalUrl.trim().trimEnd('/')
        if (!portal.startsWith("http")) throw IllegalStateException("La URL del portal debe empezar por http:// o https://")
        val userAgent = "Mozilla/5.0 (QtEmbedded; U; Linux; C) AppleWebKit/533.3 (KHTML, like Gecko) MAG250 stbapp ver: 2 rev: 250 Safari/533.3"
        val stalkerAgent = "Model: MAG250; Link: Ethernet; MAC: ${playlist.mac.ifBlank { "00:1A:4B:0F:2C:9D" }}"

        val handshakeUrl = "$portal/server/api.php?action=handshake&token=${playlist.token}&JsHttpRequest=1-xml"
        val handshake = get(handshakeUrl, userAgent, stalkerAgent, "")
        val token = handshake.str("token").ifBlank { playlist.token }
        val cookie = handshake.str("cookie").ifBlank {
            client.newCall(Request.Builder().url(handshakeUrl).header("User-Agent", userAgent).header("X-User-Agent", stalkerAgent).build())
                .execute().use { it.headers("Set-Cookie").firstOrNull()?.substringBefore(';').orEmpty() }
        }

        val channelsUrl = "$portal/server/api.php?action=get_channels&token=$token&JsHttpRequest=1-xml"
        val channelsObj = get(channelsUrl, userAgent, stalkerAgent, cookie)
        val data = (channelsObj["data"] as? JsonArray) ?: JsonArray(emptyList())
        val channels = data.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val id = o.str("id").ifBlank { return@mapNotNull null }
            val name = o.str("name").ifBlank { id }
            val group = o.str("category_name").ifBlank { o.str("group").ifBlank { "General" } }
            val stream = o.str("stream_url").ifBlank { "$portal/streaming/channels/$id.ts?token=$token" }
            val countryInfo = com.jyan.nebulatv.util.CountryResolver.detect(
                o.str("country"), group, name, o.str("xmltv_id"),
            )
            Channel(
                id = "stalker-${playlist.id}-$id",
                name = name,
                streamId = id,
                categoryId = CatalogDbStore.categoryKey(group),
                logo = o.str("stream_icon").ifBlank { o.str("logo") },
                group = group,
                streamUrl = stream,
                userAgent = userAgent,
                headers = mapOf("Cookie" to cookie, "X-User-Agent" to stalkerAgent),
                adult = isAdult(name) || isAdult(group),
                country = countryInfo.name,
                countryCode = countryInfo.code,
                countryName = countryInfo.name,
                genre = com.jyan.nebulatv.util.CountryResolver.cleanGroup(group),
            )
        }
        Result(channels, token, cookie)
    }

    private fun get(url: String, userAgent: String, stalkerAgent: String, cookie: String): JsonObject {
        val builder = Request.Builder().url(url).header("User-Agent", userAgent).header("X-User-Agent", stalkerAgent)
        if (cookie.isNotBlank()) builder.header("Cookie", cookie)
        client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code} en portal Stalker")
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) throw IllegalStateException("Respuesta vacía del portal")
            return try { json.parseToJsonElement(body).jsonObject } catch (e: Exception) { throw IllegalStateException("Portal no responde formato MAG: ${e.message}") }
        }
    }

    private fun JsonObject.str(key: String): String = this[key]?.jsonPrimitive?.content.orEmpty()
}
