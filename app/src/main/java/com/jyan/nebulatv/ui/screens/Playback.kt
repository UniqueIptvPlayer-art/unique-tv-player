package com.jyan.nebulatv.ui.screens

import com.jyan.nebulatv.AppContainer
import com.jyan.nebulatv.data.model.Channel
import com.jyan.nebulatv.data.model.playHeaders
import com.jyan.nebulatv.data.model.Episode
import com.jyan.nebulatv.data.model.VodItem
import com.jyan.nebulatv.player.ExternalPlayer
import com.jyan.nebulatv.player.PlayItem
import com.jyan.nebulatv.ui.AppNav
import com.jyan.nebulatv.ui.ResumePrompt

fun playChannel(nav: AppNav, container: AppContainer, channel: Channel, startAtMs: Long = 0L) {
    container.settings.update { it.copy(lastChannelId = channel.id) }
    val url = if (startAtMs > 0 && channel.catchup) {
        "${channel.streamUrl.substringBefore('?')}?start=$startAtMs"
    } else channel.streamUrl
    openItem(
        nav, container,
        PlayItem(
            key = channel.id,
            title = channel.name,
            url = url,
            headers = channel.playHeaders(),
            mirrors = channel.mirrorUrls,
            channelId = channel.id,
            live = startAtMs == 0L || !channel.catchup,
            resumeMs = container.repository.progressFor(channel.id),
            contentType = "live",
        )
    )
}

fun playVod(nav: AppNav, container: AppContainer, item: VodItem, episode: Episode? = null) {
    val url = episode?.streamUrl?.ifBlank { item.streamUrl } ?: item.streamUrl
    val key = episode?.id ?: item.id
    val progress = container.repository.progressEntry(key)
    val resumeMs = com.jyan.nebulatv.data.ResumePolicy.validResumeMs(progress)
    val validResume = progress?.takeIf { resumeMs > 0L }?.copy(positionMs = resumeMs)
    val playItem = PlayItem(
        key = key,
        title = if (episode != null) "${item.name} — ${episode.name}" else item.name,
        url = url,
        headers = item.headers,
        live = false,
        subtitleUrl = "",
        resumeMs = validResume?.positionMs ?: 0L,
        description = episode?.description?.ifBlank { item.description } ?: item.description,
        poster = item.poster,
        contentType = if (item.isSeries) "series" else "movie",
        historyKey = item.id,
    )
    // El reproductor externo no reporta posición: no se le ofrece reanudar.
    if (validResume != null && container.settings.current.playerMode != "EXTERNAL") {
        nav.resumePrompt = ResumePrompt(playItem, validResume.positionMs, validResume.durationMs)
    } else {
        openItem(nav, container, playItem.copy(resumeMs = if (validResume != null) 0L else playItem.resumeMs))
    }
}

/** Abre el contenido en el reproductor interno o, si el ajuste lo pide, en VLC / MX / MPV / Kodi. */
private fun openItem(nav: AppNav, container: AppContainer, item: PlayItem) {
    val settings = container.settings.current
    if (settings.playerMode == "EXTERNAL") {
        // Captura la posición exacta antes de salir al externo y guarda progreso.
        val pos = when {
            !item.live && container.player.currentItem?.key == item.key -> container.player.player.value.currentPosition
            else -> item.resumeMs
        }
        if (!item.live && pos > 0L) container.repository.saveProgress(item.key, pos, 0L)
        container.player.stop() // libera el decodificador para que el externo pueda usarlo
        val support = ExternalPlayer.supportsPositionFor(settings.externalPlayer)
        val error = ExternalPlayer.launch(container.app, item.copy(resumeMs = pos), settings.externalPlayer, pos)
        if (error != null) {
            container.repository.notify(error)
        } else if (!item.live && pos > 0L && support == false) {
            container.repository.notify("Este reproductor no acepta continuar en ${com.jyan.nebulatv.util.formatDuration(pos)}; tu progreso queda guardado")
        }
        return
    }
    nav.play(item)
}
