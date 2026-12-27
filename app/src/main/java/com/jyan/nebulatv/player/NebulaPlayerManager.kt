package com.jyan.nebulatv.player

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.rtmp.RtmpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioCapabilities
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.analytics.AnalyticsListener
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.DefaultHlsExtractorFactory
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.jyan.nebulatv.data.AppRepository
import com.jyan.nebulatv.data.SettingsStore
import com.jyan.nebulatv.util.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class PlayItem(
    val key: String,
    val title: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val mirrors: List<String> = emptyList(),
    val channelId: String = "",
    val live: Boolean = true,
    val subtitleUrl: String = "",
    val resumeMs: Long = 0L,
    /** Sinopsis para la pestaña Información del reproductor. */
    val description: String = "",
    val poster: String = "",
    /** live | movie | series. Solo para favoritos/historial; nunca se envía a red. */
    val contentType: String = if (live) "live" else "movie",
    /** Id estable que se guarda en el historial (la serie, no el episodio). */
    val historyKey: String = "",
)

data class PlayerStatus(
    val message: String = "",
    val error: String = "",
    val buffering: Boolean = false,
    val playing: Boolean = false,
    val position: Long = 0L,
    val duration: Long = 0L,
    val volume: Float = 1f,
)

data class TrackInfo(
    val group: Int,
    val track: Int,
    val label: String,
    val type: Int,
    val selected: Boolean = false,
    val language: String = "",
    val codec: String = "",
)

/** Datos reales del vídeo que está decodificando ExoPlayer, para la pestaña Información. */
data class MediaInfo(
    val width: Int = 0,
    val height: Int = 0,
    val codec: String = "",
    val bitrate: Long = 0L,
    val qualityLabel: String = "Auto",
)

class NebulaPlayerManager(
    private val context: Context,
    private val repository: AppRepository,
    private val settingsStore: SettingsStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var current: PlayItem? = null
    private var reconnectJob: Job? = null
    private var watchdogJob: Job? = null
    private var probeJob: Job? = null
    private var failures = 0
    /** Identificador de la reproducción actual: una respuesta tardía del canal anterior no puede pisarla. */
    private var playToken = 0L
    private var resolvedKind: StreamKind? = null
    /** Un solo salto de reanudación, después de que ExoPlayer tenga línea de tiempo. */
    private val resume = ResumeSeekCoordinator()
    /** Momento en que se preparó el medio actual, para rendirse si nunca hay línea de tiempo. */
    private var preparedAt = 0L
    private var resumeTimedOut = false
    private var mirrorIndex = 0
    private var cappedKey = ""
    private var networkMaxHeight = Int.MAX_VALUE
    /** Calidad elegida manualmente en el reproductor; null = Auto (ABR). */
    private var manualQuality: String? = null
    /** 0 = normal, 1 = probando otra pista de audio, 2 = audio desactivado por códec no compatible. */
    private var audioFallbackStage = 0
    /**
     * Cadena de respaldo automática antes de mostrar error:
     * 0 = configuración detectada, 1 = otro contenedor (HLS↔progresivo),
     * 2 = otro User-Agent. El decodificador software se prueba aparte.
     */
    private var fallbackStage = 0
    private var overrideKind: StreamKind? = null
    private var forceSwDecoder = false
    /** Evita repetir el log DECODER_DEBUG en cada onTracksChanged del mismo vídeo. */
    private var decoderLoggedKey = ""
    /** Recuperación única para VOD clasificado como HLS cuyo manifiesto es inválido. */
    private var malformedManifestRecoveryTried = false

    private val _player = MutableStateFlow(buildPlayer())
    val player: StateFlow<ExoPlayer> = _player.asStateFlow()

    private val _status = MutableStateFlow(PlayerStatus())
    val status: StateFlow<PlayerStatus> = _status.asStateFlow()

    /**
     * Token que pide a la capa de vídeo un reinicio limpio de la superficie
     * (TextureView) cuando hay audio pero no imagen. El reproductor y el audio
     * no se tocan: solo se vuelve a enganchar la superficie.
     */
    private val _videoStalled = MutableStateFlow(0)
    val videoStalled: StateFlow<Int> = _videoStalled.asStateFlow()
    /** Evita reconectar sin fin por «audio sin imagen» en el mismo contenido. */
    private var noFrameReconnectKey = ""

    /**
     * Candado del canal actual: lo fija y, si se cae la conexión, reintenta
     * el mismo canal hasta [MAX_LOCK_RETRIES] veces sin salir de pantalla completa.
     */
    private val _channelLocked = MutableStateFlow(false)
    val channelLocked: StateFlow<Boolean> = _channelLocked.asStateFlow()

    private val _mediaInfo = MutableStateFlow(MediaInfo())
    val mediaInfo: StateFlow<MediaInfo> = _mediaInfo.asStateFlow()

    private val _diagnostics = MutableStateFlow(PlaybackDiagnostics())
    /** Evidencia real de la reproducción actual; el detalle técnico nunca incluye credenciales. */
    val diagnostics: StateFlow<PlaybackDiagnostics> = _diagnostics.asStateFlow()

    var onFatalError: ((String) -> Unit)? = null
    var onEnded: (() -> Unit)? = null
    var onEndedKey: ((String) -> Unit)? = null
    var onProgress: ((String, Long, Long) -> Unit)? = null

    // Mismo User-Agent por defecto que usa el reproductor externo (VLC): muchos
    // servidores IPTV rechazan agentes desconocidos y con VLC sí entregan el stream.
    private val httpFactory = DefaultHttpDataSource.Factory()
        .setUserAgent(DEFAULT_UA)
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(20_000)
        .setAllowCrossProtocolRedirects(true)

    /** UA efectivo: cabecera de la lista > por defecto; en el último intento se prueba un navegador. */
    private fun userAgent(): String {
        if (fallbackStage >= 2) return BROWSER_UA
        return current?.headers?.entries
            ?.firstOrNull { (k, v) -> k.equals("User-Agent", true) && v.isNotBlank() }
            ?.value
            ?: DEFAULT_UA
    }

    private val resolvingFactory = ResolvingDataSource.Factory(httpFactory) { spec ->
        val headers = current?.headers.orEmpty()
        spec.withAdditionalHeaders(headers.filterKeys { !it.equals("User-Agent", true) } + ("User-Agent" to userAgent()))
    }

    val currentItem: PlayItem? get() = current

    private val preloadClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.SECONDS)
        .build()

    /**
     * Desactivado a propósito. Antes abría una conexión HTTP al canal anterior y al siguiente cada
     * vez que se movía la selección. La mayoría de proveedores IPTV permiten 1 o 2 conexiones por
     * cuenta: esas peticiones ocupaban el cupo y el canal elegido se quedaba en «Cargando» mientras
     * el reproductor externo (una sola conexión) sí funcionaba. El zapping ya no depende de esto.
     */
    @Suppress("UNUSED_PARAMETER")
    fun preload(urls: List<String>) = Unit

    /**
     * Orden real de decodificadores de vídeo que se entrega a ExoPlayer:
     * - SW: solo software (y el renderizador FFmpeg pasa delante).
     * - HW+: hardware, priorizando los Codec2 (c2.*) sobre el resto.
     * - HW: hardware en el orden del sistema; si no hay, cualquier decodificador.
     * El respaldo por error fuerza primero los software.
     */
    private fun videoDecoderCandidates(all: List<MediaCodecInfo>, setting: String, forceSw: Boolean): List<MediaCodecInfo> {
        if (forceSw) return all.filter { it.isSw() } + all.filterNot { it.isSw() }
        return when (setting.uppercase()) {
            "SW" -> all.filter { it.isSw() }
            "HW+" -> all.filterNot { it.isSw() }
                .sortedByDescending { it.name.startsWith("c2.") }
                .ifEmpty { all.sortedByDescending { it.name.startsWith("c2.") } }
            else -> all.filterNot { it.isSw() }.ifEmpty { all }
        }
    }

    private fun buildPlayer(): ExoPlayer {
        val s = settingsStore.current
        // Buffer configurable de "Pequeño" (3 s) a "Ultra" (30 s). El tope en bytes evita quedarse sin memoria en cajas baratas.
        val seconds = s.bufferSeconds.coerceIn(2, 30)
        val minBuffer = seconds * 1000
        val maxBuffer = (seconds * 1000 + 10_000).coerceAtLeast(15_000)
        val playback = 1_500.coerceAtMost(minBuffer)
        val rebuffer = 3_000.coerceAtMost(minBuffer)
        val maxBytes = when {
            seconds <= 5 -> 8 * 1024 * 1024
            seconds <= 10 -> 16 * 1024 * 1024
            seconds <= 20 -> 32 * 1024 * 1024
            else -> 48 * 1024 * 1024
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(minBuffer, maxBuffer, playback, rebuffer)
            .setTargetBufferBytes(maxBytes)
            // Con buffers grandes manda el tope de bytes (memoria); con pequeños manda el tiempo.
            .setPrioritizeTimeOverSizeThresholds(seconds <= 10)
            .build()

        // NextRenderersFactory añade decodificadores FFmpeg (AC3/EAC3/DTS...): el TV no trae Dolby.
        // ON = primero el decodificador del sistema; FFmpeg solo si el sistema no puede.
        val renderers = NebulaRenderersFactory(context, s.audioPassthrough)
            // Si el decodificador preferido falla, prueba con otro disponible.
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(
                if (s.hardwareAcceleration && !s.decoder.equals("SW", ignoreCase = true)) DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
                else DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
            )
            .setMediaCodecSelector { mime, secure, tunneling ->
                val all = MediaCodecUtil.getDecoderInfos(mime, secure, tunneling)
                if (!mime.startsWith("video/")) return@setMediaCodecSelector all
                videoDecoderCandidates(all, s.decoder, forceSwDecoder)
            }

        val audio = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setUsage(C.USAGE_MEDIA)
            .build()

        return ExoPlayer.Builder(context)
            .setRenderersFactory(renderers)
            .setLoadControl(loadControl)
            .setAudioAttributes(audio, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
            .also { p ->
                p.volume = s.volume
                // AFR: OFF = nunca se cambia la frecuencia de la pantalla (evita parpadeo/pantalla negra al entrar);
                // ON = solo si el cambio es sin corte.
                // Idioma de audio / subtítulos preferidos y subtítulos por defecto (Ajustes → Reproducción).
                p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                    .setPreferredAudioLanguage(s.audioLanguage.ifBlank { null })
                    .setPreferredTextLanguage(s.subtitleLanguage.ifBlank { null })
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !s.subtitlesEnabled)
                    .build()
                p.setVideoChangeFrameRateStrategy(
                    if (s.autoFrameRate) C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS
                    else C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF,
                )
                // Decodificador MediaCodec que ExoPlayer inicializa de verdad (no solo el preferido).
                p.addAnalyticsListener(object : AnalyticsListener {
                    override fun onVideoDecoderInitialized(
                        eventTime: AnalyticsListener.EventTime,
                        decoderName: String,
                        initializedTimestampMs: Long,
                        initializationDurationMs: Long,
                    ) {
                        Log.d(
                            "DECODER_DEBUG",
                            "real(MediaCodec)=$decoderName ajuste=${settingsStore.current.decoder.uppercase()} " +
                                "respaldoSW=${forceSwDecoder} initMs=$initializationDurationMs",
                        )
                    }
                })
                p.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) {
                        val stateName = when (state) {
                            Player.STATE_IDLE -> "IDLE"
                            Player.STATE_BUFFERING -> "BUFFERING"
                            Player.STATE_READY -> "READY"
                            Player.STATE_ENDED -> "ENDED"
                            else -> state.toString()
                        }
                        _diagnostics.value = _diagnostics.value.copy(
                            state = stateName,
                            readyAt = if (state == Player.STATE_READY && _diagnostics.value.readyAt == 0L) {
                                System.currentTimeMillis()
                            } else {
                                _diagnostics.value.readyAt
                            },
                        )
                        _status.value = _status.value.copy(
                            buffering = state == Player.STATE_BUFFERING,
                            playing = p.isPlaying,
                            error = if (state == Player.STATE_IDLE) _status.value.error else "",
                            message = when (state) {
                                Player.STATE_READY -> ""
                                Player.STATE_ENDED -> ""
                                else -> _status.value.message
                            },
                        )
                        if (state == Player.STATE_READY) {
                            failures = 0
                            applyPendingResume(p)
                        }
                        if (state == Player.STATE_ENDED) {
                            current?.takeIf { !it.live }?.let { onEndedKey?.invoke(it.key) }
                            onEnded?.invoke()
                        }
                    }

                    override fun onRenderedFirstFrame() {
                        _diagnostics.value = _diagnostics.value.copy(
                            firstFrameAt = System.currentTimeMillis(),
                        )
                    }

                    override fun onIsPlayingChanged(playing: Boolean) {
                        _status.value = _status.value.copy(
                            playing = playing,
                            message = if (playing) "" else _status.value.message,
                        )
                        // Al pausar se guarda la posición confirmada, sin esperar al watchdog.
                        // Nunca mientras hay un salto de reanudación pendiente: el 0 s
                        // inicial no debe pisar el avance válido del usuario.
                        val item = current
                        if (!playing && item != null && !item.live && p.currentPosition > 0 &&
                            resume.canSaveProgress()
                        ) {
                            onProgress?.invoke(item.key, p.currentPosition, p.duration)
                        }
                    }

                    override fun onTracksChanged(tracks: Tracks) {
                        val key = current?.key.orEmpty()
                        if (key.isNotBlank() && cappedKey != key) {
                            cappedKey = key
                            capVideoHeight()
                        }
                        updateMediaInfo()
                        _diagnostics.value = _diagnostics.value.copy(decoder = describeTracks(tracks))
                        logDecoderDebug(tracks)
                    }

                    override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                        updateMediaInfo()
                    }

                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                        // Un error tardío del canal anterior no debe afectar al nuevo.
                        val token = playToken
                        val item = current
                        if (item != null && isAudioCodecError(error) && audioFallbackStage < 2) {
                            audioFallbackStage++
                            applyAudioFallback(p, error)
                            _status.value = _status.value.copy(message = "Códec de audio no compatible: probando alternativa…", error = "", buffering = true)
                            if (!item.live) resume.arm(p.currentPosition)
                            prepare(item)
                            return
                        }
                        if (item != null && tryMalformedManifestRecovery(error, item, p)) return
                        if (item != null && tryNextFallback(error, item)) return
                        val failure = classifyPlaybackError(error)
                        val math = _diagnostics.value
                        _diagnostics.value = math.copy(
                            state = "ERROR",
                            errorCode = error.errorCode,
                            errorCodeName = error.getErrorCodeName(),
                            cause = failure.detail,
                            httpCode = if (failure.httpCode > 0) failure.httpCode else math.httpCode,
                            contentType = failure.contentType.ifBlank { math.contentType },
                            errorAt = System.currentTimeMillis(),
                        )
                        _status.value = _status.value.copy(
                            error = buildString {
                                append(failure.label)
                                if (failure.httpCode > 0) append(" (HTTP ${failure.httpCode})")
                            },
                            message = "",
                            buffering = false,
                        )
                        if (failure.permanent) {
                            if (_channelLocked.value) {
                                // Con candado se reintenta el mismo canal aunque el error parezca definitivo.
                                scheduleReconnect(token)
                            } else {
                                reconnectJob?.cancel()
                                // No borramos el progreso guardado: el usuario puede volver y reanudar.
                                enrichErrorWithProbe(item, token)
                            }
                        } else {
                            scheduleReconnect(token)
                        }
                    }
                })
            }
    }

    private fun MediaCodecInfo.isSw(): Boolean =
        softwareOnly || name.contains("google", true) || name.contains("ffmpeg", true) || name.contains("software", true)

    private fun isAudioCodecError(error: androidx.media3.common.PlaybackException): Boolean {
        val exo = error as? ExoPlaybackException
        if (exo != null && exo.type == ExoPlaybackException.TYPE_RENDERER && MimeTypes.isAudio(exo.rendererFormat?.sampleMimeType)) return true
        return error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
            error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED
    }

    /** Primero intenta otra pista de audio compatible; si no hay, el vídeo sigue sin audio en vez de romperse. */
    private fun applyAudioFallback(p: ExoPlayer, error: androidx.media3.common.PlaybackException) {
        val failing = (error as? ExoPlaybackException)?.rendererFormat?.sampleMimeType
        var alternative: TrackSelectionOverride? = null
        if (audioFallbackStage == 1) {
            p.currentTracks.groups.forEach { group ->
                if (alternative != null || group.type != C.TRACK_TYPE_AUDIO) return@forEach
                for (i in 0 until group.length) {
                    if (group.isTrackSupported(i) && group.getTrackFormat(i).sampleMimeType != failing) {
                        alternative = TrackSelectionOverride(group.mediaTrackGroup, i)
                        break
                    }
                }
            }
        }
        val builder = p.trackSelectionParameters.buildUpon()
        val alt = alternative
        if (alt != null) {
            builder.setOverrideForType(alt)
        } else {
            audioFallbackStage = 2
            builder.setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
            repository.notify("Este canal usa un códec de audio que el equipo no soporta (${failing ?: "desconocido"}). Se ve sin audio: prueba «Reproductor externo» (VLC).")
        }
        p.trackSelectionParameters = builder.build()
    }

    fun play(item: PlayItem) {
        // Cancela reintentos/sondas del canal anterior: una respuesta tardía no puede pisar este.
        playToken++
        reconnectJob?.cancel()
        probeJob?.cancel()
        current = item
        audioFallbackStage = 0
        fallbackStage = 0
        overrideKind = null
        forceSwDecoder = false
        decoderLoggedKey = ""
        malformedManifestRecoveryTried = false
        noFrameReconnectKey = ""
        _videoStalled.value = 0
        manualQuality = null
        _mediaInfo.value = MediaInfo()
        _player.value.let { pl ->
            pl.trackSelectionParameters = pl.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                // Un override de vídeo del canal anterior no debe ocultar el vídeo del nuevo.
                .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
                .build()
        }
        failures = 0
        mirrorIndex = 0
        watchdogJob?.cancel()
        // Un solo salto pendiente por reproducción: se aplica recién cuando
        // ExoPlayer tenga línea de tiempo (nunca antes de prepare).
        resume.start(if (!item.live) item.resumeMs else 0L)
        val kind = kindForUrl(item.url)
        resolvedKind = kind
        _diagnostics.value = PlaybackDiagnostics(
            title = item.title,
            urlRedacted = StreamProbe.redactUrl(item.url),
            protocol = runCatching { java.net.URI(item.url).scheme?.uppercase().orEmpty() }.getOrDefault(""),
            kind = kind?.label ?: "Detectando…",
            state = "CONNECTING",
            startedAt = System.currentTimeMillis(),
        )
        _status.value = PlayerStatus(message = "Conectando…", volume = settingsStore.current.volume)
        // Una sola conexión con el proveedor: ya no se hace una sonda HTTP previa para las URL sin
        // extensión (abría una segunda conexión justo antes de la real y, con cuentas de 1 conexión,
        // dejaba el canal en «Cargando»). Sin extensión se prepara el flujo progresivo con detección
        // automática del contenedor; si el servidor entrega HLS/DASH, la cadena de respaldo
        // (tryNextFallback) cambia de fuente. La sonda solo se usa después de un error, para diagnosticar.
        prepare(item)
        startWatchdog()
    }

    /**
     * Solo para URLs ambiguas: lee unos kilobytes, identifica HLS/DASH/TS/MP4 o
     * un cuerpo de error y recién entonces prepara el reproductor. Evita el
     * síntoma «Conectando» eterno cuando el servidor devuelve HTML o JSON.
     */
    private fun prepareWithProbe(item: PlayItem, token: Long) {
        probeJob = scope.launch {
            val result = withContext(Dispatchers.IO) { StreamProbe.probe(item.url, item.headers) }
            if (token != playToken) return@launch
            resolvedKind = when (result.kind) {
                StreamKind.HLS -> StreamKind.HLS
                StreamKind.DASH -> StreamKind.DASH
                StreamKind.MPEG_TS -> StreamKind.MPEG_TS
                StreamKind.PROGRESSIVE -> StreamKind.PROGRESSIVE
                else -> null
            }
            _diagnostics.value = _diagnostics.value.copy(
                kind = result.kind.label,
                httpCode = result.httpCode,
                contentType = result.contentType,
                probeDetail = result.detail,
            )
            if (result.httpError || result.kind == StreamKind.ERROR_BODY) {
                val reason = if (result.httpError) "HTTP ${result.httpCode}" else "respuesta no válida (${result.contentType.ifBlank { "sin Content-Type" }})"
                _status.value = _status.value.copy(
                    error = "El servidor no devuelve vídeo: $reason. Revisa la URL, la lista o el estado del canal.",
                    message = "",
                    buffering = false,
                )
                _diagnostics.value = _diagnostics.value.copy(state = "ERROR", errorAt = System.currentTimeMillis())
                return@launch
            }
            prepare(item)
        }
    }

    /**
     * Devuelve el URI del subtítulo con el desfase aplicado. Para archivos
     * externos SRT/VTT se reescriben los tiempos en una copia temporal; si no
     * se puede leer, se usa el original y nunca se rompe la reproducción.
     */
    private fun offsetSubtitleUri(raw: String): Uri {
        val offset = settingsStore.current.subtitleOffsetMs
        if (offset == 0) return Uri.parse(raw)
        val original = Uri.parse(raw)
        return try {
            val text = if (original.scheme == "content") {
                context.contentResolver.openInputStream(original)?.bufferedReader()?.use { it.readText() }
                    ?: return original
            } else {
                java.io.File(original.path ?: "").readText()
            }
            val isVtt = raw.contains(".vtt", true) || text.trimStart().startsWith("WEBVTT", true)
            val out = java.io.File(
                context.cacheDir,
                if (isVtt) "nebula_subs_offset.vtt" else "nebula_subs_offset.srt",
            )
            out.writeText(shiftSubtitleTimes(text, offset))
            Uri.fromFile(out)
        } catch (_: Throwable) {
            original
        }
    }

    private fun prepare(item: PlayItem) {
        val p = _player.value
        val url = if (mirrorIndex == 0) item.url else item.mirrors.getOrNull(mirrorIndex - 1) ?: item.url
        val kind = overrideKind ?: kindForUrl(url) ?: resolvedKind
        val mediaItemBuilder = MediaItem.Builder().setUri(url).setMediaMetadata(
            androidx.media3.common.MediaMetadata.Builder().setTitle(item.title).build()
        )
        if (item.subtitleUrl.isNotBlank()) {
            val mime = when {
                item.subtitleUrl.contains(".vtt", true) -> MimeTypes.TEXT_VTT
                else -> MimeTypes.APPLICATION_SUBRIP
            }
            // G: el desfase se aplica reescribiendo los tiempos del archivo
            // externo SRT/VTT. Las pistas incrustadas no admiten offset en ExoPlayer.
            mediaItemBuilder.setSubtitleConfigurations(
                listOf(MediaItem.SubtitleConfiguration.Builder(offsetSubtitleUri(item.subtitleUrl)).setMimeType(mime).build())
            )
        }
        _diagnostics.value = _diagnostics.value.copy(
            kind = kind?.label ?: "Progresivo",
            state = "PREPARING",
            urlRedacted = StreamProbe.redactUrl(url),
        )
        preparedAt = System.currentTimeMillis()
        resumeTimedOut = false
        p.setMediaSource(mediaSource(url, mediaItemBuilder.build(), kind))
        p.prepare()
        p.playWhenReady = true
        // El salto de reanudación NO se hace aquí: se espera a STATE_READY con
        // una línea de tiempo válida. Hacerlo antes provoca el «Conectando»
        // eterno en servidores que ignoran un seek prematuro.
    }

    /**
     * Aplica el salto pendiente una sola vez, cuando el reproductor ya tiene
     * línea de tiempo. Si el contenido no permite buscar, se rinde de forma
     * honesta y se reproduce desde el inicio.
     */
    private fun applyPendingResume(p: ExoPlayer) {
        if (!resume.hasPending) return
        val duration = p.duration.takeIf { it > 0L } ?: 0L
        when (val decision = resume.onTimelineReady(duration, p.isCurrentMediaItemSeekable)) {
            is ResumeSeekCoordinator.Decision.Seek -> {
                p.seekTo(decision.positionMs)
                resume.onSeekApplied()
                _status.value = _status.value.copy(position = decision.positionMs)
            }
            is ResumeSeekCoordinator.Decision.GiveUp -> {
                resume.onSeekApplied()
                repository.notify(decision.reason)
            }
            ResumeSeekCoordinator.Decision.None -> Unit
        }
    }

    /**
     * Tipo de fuente por evidencia de la URL: extensión de la ruta (sin query) o
     * pistas explícitas de Xtream (`output=`/`type=`). Sin evidencia devuelve
     * null y se usa la sonda HTTP, nunca una conjetura HLS/DASH.
     */
    private fun kindForUrl(url: String): StreamKind? {
        if (url.startsWith("rtsp://", true)) return StreamKind.RTSP
        if (url.startsWith("rtmp://", true)) return StreamKind.RTMP
        val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return null
        val path = uri.path.orEmpty().lowercase()
        val query = uri.query.orEmpty().lowercase()
        return when (path.substringAfterLast('.', "")) {
            "m3u8", "m3u" -> StreamKind.HLS
            "mpd" -> StreamKind.DASH
            "ts", "mts", "m2ts" -> StreamKind.MPEG_TS
            "mp4", "mkv", "avi", "mov", "flv", "webm", "mpg", "mpeg", "wmv", "mp3", "aac", "m4v", "3gp" -> StreamKind.PROGRESSIVE
            else -> when {
                query.contains("output=m3u8") || query.contains("type=m3u8") || query.contains("format=m3u8") -> StreamKind.HLS
                query.contains("output=ts") || query.contains("type=ts") -> StreamKind.MPEG_TS
                else -> null
            }
        }
    }

    private fun mediaSource(url: String, mediaItem: MediaItem, kind: StreamKind?): MediaSource = when {
        url.startsWith("rtsp://", true) -> RtspMediaSource.Factory().setUserAgent(userAgent()).createMediaSource(mediaItem)
        url.startsWith("rtmp://", true) -> ProgressiveMediaSource.Factory(RtmpDataSource.Factory()).createMediaSource(mediaItem)
        kind == StreamKind.HLS -> HlsMediaSource.Factory(resolvingFactory)
            // Preparación sin descargar todos los segmentos: arranca antes en listas largas.
            .setAllowChunklessPreparation(true)
            // Muchos HLS IPTV no marcan bien los fotogramas clave: sin estas banderas el vídeo no
            // arranca (se queda cargando o en negro con audio) aunque VLC lo reproduzca.
            .setExtractorFactory(DefaultHlsExtractorFactory(IPTV_TS_FLAGS, true))
            .createMediaSource(mediaItem)
        kind == StreamKind.DASH -> DashMediaSource.Factory(resolvingFactory).createMediaSource(mediaItem)
        else -> ProgressiveMediaSource.Factory(
            resolvingFactory,
            // IPTV_TS_FLAGS: tolera TS en directo sin fotogramas IDR marcados (habitual en IPTV).
            DefaultExtractorsFactory()
                .setConstantBitrateSeekingEnabled(true)
                .setTsExtractorFlags(IPTV_TS_FLAGS),
        ).createMediaSource(mediaItem)
    }

    /**
     * Recuperación acotada para VOD HLS cuyo manifiesto es malformado/no-HLS.
     * Un solo intento: re-prepara la misma URL como fuente progresiva/directa,
     * conservando posición, cabeceras y mirror actual. No se usa para TV en vivo.
     */
    private fun tryMalformedManifestRecovery(
        error: androidx.media3.common.PlaybackException,
        item: PlayItem,
        p: ExoPlayer,
    ): Boolean {
        val codeName = runCatching { error.getErrorCodeName() }.getOrDefault("")
        val isMalformed = error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ||
            codeName.contains("PARSING_MANIFEST_MALFORMED", true)
        if (!isMalformed || item.live || malformedManifestRecoveryTried) return false
        val currentKind = overrideKind ?: resolvedKind ?: kindForUrl(item.url)
        if (currentKind != StreamKind.HLS) return false
        malformedManifestRecoveryTried = true
        val pos = when {
            p.duration > 0L -> p.currentPosition
            _status.value.position > 0L -> _status.value.position
            else -> item.resumeMs
        }
        if (pos > 0L) {
            resume.arm(pos)
            // guarda progreso fiable antes de reintentar (sin 0)
            onProgress?.invoke(item.key, pos, p.duration.takeIf { it > 0L } ?: _status.value.duration)
        }
        overrideKind = StreamKind.PROGRESSIVE
        _diagnostics.value = _diagnostics.value.copy(
            kind = "Progresivo (recuperación HLS)",
            state = "PREPARING",
            probeDetail = "HLS malformado: un intento como fuente directa/progresiva",
        )
        _status.value = _status.value.copy(
            message = "El servidor no entregó HLS válido: probando como archivo directo…",
            error = "",
            buffering = true,
        )
        prepare(item)
        return true
    }

    /**
     * Un intento automático más antes de rendirse: otro contenedor, otro UA o
     * decodificador software. Devuelve true si ya se está reintentando.
     */
    private fun tryNextFallback(error: androidx.media3.common.PlaybackException?, item: PlayItem): Boolean {
        val code = error?.errorCode ?: 0
        val decoderError = code == androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
            code == androidx.media3.common.PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
            code == androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FAILED
        if (decoderError && !forceSwDecoder) {
            forceSwDecoder = true
            _status.value = _status.value.copy(message = "Decodificador no compatible: probando software…", error = "", buffering = true)
            val pos = _player.value.takeIf { it.duration > 0 }?.currentPosition ?: 0L
            if (!item.live && pos > 0) resume.arm(pos)
            scope.launch {
                delay(80)
                _player.value.release()
                _player.value = buildPlayer()
                prepare(item)
            }
            return true
        }
        // Si venimos de un manifiesto HLS malformado en VOD, no insistir en bucle:
        // ya se hizo 1 intento como progresivo/directo.
        if (malformedManifestRecoveryTried && !item.live) {
            _status.value = _status.value.copy(
                error = "El servidor no entregó un formato reproducible para esta película.",
                message = "",
                buffering = false,
            )
            return false
        }
        if (fallbackStage < 2) {
            fallbackStage++
            if (fallbackStage == 1) {
                overrideKind = when (overrideKind ?: resolvedKind ?: kindForUrl(item.url)) {
                    StreamKind.HLS -> StreamKind.MPEG_TS
                    else -> StreamKind.HLS
                }
                _status.value = _status.value.copy(message = "Probando otra configuración de stream…", error = "", buffering = true)
            } else {
                _status.value = _status.value.copy(message = "Probando otro User-Agent…", error = "", buffering = true)
            }
            val pos = _player.value.takeIf { it.duration > 0 }?.currentPosition ?: 0L
            if (!item.live && pos > 0) {
                onProgress?.invoke(item.key, pos, _player.value.duration)
                resume.arm(pos)
            }
            prepare(item)
            return true
        }
        return false
    }

    private fun startWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = scope.launch {
            var lastPosition = -1L
            var frozen = 0
            var lastBuffered = -1L
            var stalled = 0
            var noFrameSeconds = 0
            var noFrameStage = 0
            // Guardar el progreso cada 5 s (y al pausar): escribir en disco cada
            // segundo ocupaba la CPU/IO que necesita el decodificador y podía
            // provocar micro-parones en escenas de movimiento rápido.
            var lastProgressSave = 0L
            while (isActive) {
                delay(1000)
                val p = _player.value
                val pos = p.currentPosition
                if (p.isPlaying && pos == lastPosition) frozen++ else frozen = 0
                lastPosition = pos
                if (p.isPlaying && pos > 0 && p.duration > 0) {
                    val nowMs = System.currentTimeMillis()
                    if (resume.canSaveProgress() && nowMs - lastProgressSave >= 5_000L) {
                        lastProgressSave = nowMs
                        onProgress?.invoke(current?.key.orEmpty(), pos, p.duration)
                    }
                    _status.value = _status.value.copy(position = pos, duration = p.duration)
                }
                // Nunca llega línea de tiempo: rendirse una vez, sin spinner eterno.
                if (resume.hasPending && !resumeTimedOut && preparedAt > 0L &&
                    System.currentTimeMillis() - preparedAt > RESUME_TIMEOUT_MS
                ) {
                    resumeTimedOut = true
                    if (p.duration > 0L) applyPendingResume(p)
                    if (resume.hasPending) {
                        resume.onNoTimelineTimeout()
                        repository.notify("No se pudo reanudar en el punto guardado; se reproduce desde el inicio.")
                    }
                }
                // Conexión sin datos: no dejar «Conectando» indefinidamente.
                if (p.playbackState == Player.STATE_BUFFERING && !p.isPlaying && _status.value.error.isBlank()) {
                    val buffered = p.bufferedPosition
                    if (buffered > lastBuffered) {
                        lastBuffered = buffered
                        stalled = 0
                    } else {
                        stalled++
                    }
                    if (stalled >= NO_DATA_STEP_SECONDS) {
                        stalled = 0
                        val item = current
                        if (item != null && tryNextFallback(null, item)) {
                            // Se está probando otra configuración: no mostrar error todavía.
                        } else if (_channelLocked.value) {
                            // Candado: la señal puede volver; no se abandona el canal.
                            scheduleReconnect(playToken)
                        } else {
                            _status.value = _status.value.copy(
                                error = "El servidor no envía datos (${NO_DATA_STEP_SECONDS} s sin avanzar en cada intento). Canal caído, URL no válida o red bloqueada.",
                                message = "",
                                buffering = false,
                            )
                            _diagnostics.value = _diagnostics.value.copy(
                                state = "ERROR",
                                errorAt = System.currentTimeMillis(),
                                errorCodeName = "TIMEOUT_SIN_DATOS",
                            )
                            enrichErrorWithProbe(current, playToken)
                            p.stop()
                        }
                    }
                } else {
                    stalled = 0
                    lastBuffered = -1L
                }
                // «Cargando» eterno: lo cubre el contador «stalled» de arriba (escalones de
                // NO_DATA_STEP_SECONDS). Sin acciones aquí: en BUFFERING la superficie de vídeo no es la causa, reenganchar
                // la superficie provocaba un destello, y el segundo escalón de respaldo ya lo gestiona
                // el contador «stalled» de arriba (antes los dos se pisaban y gastaban los respaldos).
                // READY y reproduciendo pero sin ni un frame de vídeo: hay audio
                // pero no imagen (habitual en TV boxes con ciertos códecs, HDR o
                // superficies atascadas). Recuperación por etapas SIN salir de
                // pantalla completa y sin tocar el audio en las dos primeras:
                //   4 s  → reinicio limpio de la superficie de vídeo.
                //  10 s  → decodificador software (el que usan VLC y externos).
                //  20 s  → segundo reinicio de superficie.
                //  30 s  → reconexión completa una sola vez por contenido.
                val videoSelected = p.currentTracks.groups.any { it.type == C.TRACK_TYPE_VIDEO && it.isSelected }
                val noFrame = p.playbackState == Player.STATE_READY && p.isPlaying && videoSelected &&
                    _diagnostics.value.firstFrameAt == 0L
                if (noFrame) {
                    noFrameSeconds++
                } else {
                    if (noFrameSeconds > 0 && _diagnostics.value.firstFrameAt != 0L) {
                        noFrameStage = 0
                        _videoStalled.value = 0
                    }
                    noFrameSeconds = 0
                }
                val item = current
                when {
                    noFrameSeconds >= 30 && noFrameStage < 4 -> {
                        noFrameStage = 4
                        val key = item?.key.orEmpty()
                        if (item != null && noFrameReconnectKey != key) {
                            noFrameReconnectKey = key
                            _status.value = _status.value.copy(
                                message = "Sin imagen: reconectando el canal…",
                                error = "",
                                buffering = true,
                            )
                            reconnectCurrent()
                        }
                    }
                    noFrameSeconds >= 20 && noFrameStage < 3 -> {
                        noFrameStage = 3
                        _videoStalled.value = _videoStalled.value + 1
                    }
                    noFrameSeconds >= 10 && noFrameStage < 2 -> {
                        noFrameStage = 2
                        if (!forceSwDecoder && item != null) {
                            forceSwDecoder = true
                            _status.value = _status.value.copy(
                                message = "Sin imagen: probando decodificador software…",
                                error = "",
                                buffering = true,
                            )
                            scope.launch {
                                delay(80)
                                _player.value.release()
                                _player.value = buildPlayer()
                                prepare(item)
                            }
                        }
                    }
                    noFrameSeconds >= 4 && noFrameStage < 1 -> {
                        noFrameStage = 1
                        _videoStalled.value = _videoStalled.value + 1
                    }
                }
                // La información de pista solo cambia en sus propios eventos
                // (onTracksChanged / onVideoSizeChanged): no se recalcula cada segundo.
                if (settingsStore.current.antiFreeze && frozen >= 3) {
                    // La congelación no debe agotar el límite de reintentos de red:
                    // el antifreezing sigue restableciendo el flujo mientras el
                    // reproductor permanezca en pantalla completa.
                    failures = 0
                    _status.value = _status.value.copy(message = "Anti-freeze: reconectando…")
                    scheduleReconnect(playToken)
                    frozen = 0
                }
            }
        }
    }

    /**
     * Reintentos limitados solo para fallos transitorios, con backoff
     * exponencial y cambio de mirror. Los errores permanentes (401/403/404,
     * formato no soportado, decoder) no se reintentan.
     */
    private fun scheduleReconnect(token: Long) {
        if (token != playToken) return
        if (reconnectJob?.isActive == true) return
        val item = current ?: return
        val locked = _channelLocked.value
        val maxRetries = if (locked) MAX_LOCK_RETRIES else MAX_RETRIES
        if (failures >= maxRetries) {
            _status.value = _status.value.copy(
                message = "",
                error = if (locked) {
                    "Canal bloqueado: sin señal tras $MAX_LOCK_RETRIES reintentos. Reintentos detenidos."
                } else {
                    _status.value.error.ifBlank { "No se pudo reproducir el stream tras $MAX_RETRIES intentos." }
                },
            )
            return
        }
        reconnectJob = scope.launch {
            val attempt = failures
            val retryDelay = 1000L shl attempt.coerceIn(0, 2)
            _status.value = _status.value.copy(
                message = (if (locked) "Canal bloqueado · reconectando ${attempt + 1}/$MAX_LOCK_RETRIES" else "Reintento ${attempt + 1}/$MAX_RETRIES") + " en ${retryDelay / 1000} s…",
            )
            delay(retryDelay)
            if (token != playToken) return@launch
            failures++
            _diagnostics.value = _diagnostics.value.copy(retries = failures)
            // Con candado se mantiene el mismo canal y su misma URL.
            if (!locked && failures >= 2 && mirrorIndex < item.mirrors.size) {
                mirrorIndex++
                repository.notify("Cambiando de servidor…")
                _status.value = _status.value.copy(message = "Probando servidor alternativo ${mirrorIndex}…")
            }
            val currentPos = if (!item.live) {
                val p = _player.value
                when {
                    p.duration > 0L -> p.currentPosition
                    _status.value.position > 0L -> _status.value.position
                    else -> item.resumeMs
                }
            } else 0L
            if (!item.live) {
                if (currentPos > 0L) {
                    onProgress?.invoke(item.key, currentPos, _player.value.duration.takeIf { it > 0L } ?: _status.value.duration)
                }
                if (resume.hasPending) resume.onRetry() else resume.arm(currentPos)
            }
            prepare(item)
            _status.value = _status.value.copy(message = "Conectando…", error = "")
        }
    }

    /** Completa el diagnóstico con una sonda HTTP cuando el error no trae código ni Content-Type. */
    private fun enrichErrorWithProbe(item: PlayItem?, token: Long) {
        if (item == null || token != playToken || item.url.isBlank()) return
        if (_diagnostics.value.httpCode > 0 && _diagnostics.value.contentType.isNotBlank()) return
        probeJob?.cancel()
        probeJob = scope.launch {
            val result = withContext(Dispatchers.IO) { StreamProbe.probe(item.url, item.headers) }
            if (token != playToken) return@launch
            val d = _diagnostics.value
            _diagnostics.value = d.copy(
                httpCode = if (result.httpCode > 0) result.httpCode else d.httpCode,
                contentType = result.contentType.ifBlank { d.contentType },
                probeDetail = result.detail,
            )
            if (_status.value.error.isNotBlank() && result.httpError) {
                _status.value = _status.value.copy(error = "${_status.value.error} · HTTP ${result.httpCode}")
            }
        }
    }

    /** Pistas reales del stream actual: códec, MIME y decodificadores disponibles. */
    private fun describeTracks(tracks: Tracks): String {
        val video = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO && it.isSelected } ?: return ""
        val index = (0 until video.length).firstOrNull { video.isTrackSelected(it) } ?: 0
        if (video.length <= index) return ""
        val format = video.getTrackFormat(index)
        val decoders = runCatching {
            MediaCodecUtil.getDecoderInfos(format.sampleMimeType.orEmpty(), false, false)
                .map { it.name }
                .take(2)
        }.getOrDefault(emptyList())
        return listOfNotNull(
            format.codecs?.takeIf { it.isNotBlank() },
            format.sampleMimeType,
            decoders.joinToString("/").takeIf { it.isNotBlank() },
        ).joinToString(" · ")
    }

    /**
     * Deja en logcat el decodificador que ExoPlayer usa de verdad para el vídeo actual.
     * Con SW (o aceleración por hardware desactivada) el renderizador FFmpeg va delante;
     * con HW/HW+ el primero de la lista es el códec MediaCodec que elige ExoPlayer.
     * Si el hardware falla y salta el respaldo, se registra el cambio.
     */
    private fun logDecoderDebug(tracks: Tracks) {
        val video = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO && it.isSelected } ?: return
        val index = (0 until video.length).firstOrNull { video.isTrackSelected(it) } ?: 0
        if (video.length <= index) return
        val format = video.getTrackFormat(index)
        val s = settingsStore.current
        val mime = format.sampleMimeType.orEmpty()
        val key = "${current?.key}|${s.decoder}|${s.hardwareAcceleration}|$forceSwDecoder|$mime|${format.codecs}|${format.width}x${format.height}"
        if (key == decoderLoggedKey) return
        decoderLoggedKey = key
        val all = runCatching { MediaCodecUtil.getDecoderInfos(mime, false, false) }.getOrDefault(emptyList())
        val candidates = videoDecoderCandidates(all, s.decoder, forceSwDecoder)
        val ffmpegFirst = !(s.hardwareAcceleration && s.decoder.uppercase() != "SW")
        val used = if (ffmpegFirst) "FFmpeg(software)" else candidates.firstOrNull()?.name ?: "FFmpeg(software)"
        val setting = if (forceSwDecoder) "${s.decoder.uppercase()}->SW(respaldo)" else s.decoder.uppercase()
        Log.d(
            "DECODER_DEBUG",
            "ajuste=$setting aceleracionHW=${s.hardwareAcceleration} preferido=$used " +
                "candidatos=${candidates.take(3).joinToString("/") { it.name }.ifBlank { "ninguno" }} " +
                "video=${format.codecs ?: mime} ${format.width}x${format.height}",
        )
    }

    fun togglePlayPause() {
        val p = _player.value
        if (p.isPlaying) p.pause() else p.play()
    }

    fun isChannelLocked(): Boolean = _channelLocked.value

    /**
     * Reconecta el contenido actual SIN cambiar de pantalla: se usa cuando el
     * stream en vivo termina o se bloquea. Mantiene la posición en VOD y
     * reinicia la cadena de respaldo en TV en vivo.
     */
    fun reconnectCurrent() {
        val item = current ?: return
        reconnectJob?.cancel()
        probeJob?.cancel()
        failures = 0
        fallbackStage = 0
        overrideKind = null
        _status.value = _status.value.copy(message = "Reconectando…", error = "", buffering = true)
        if (!item.live) {
            val p = _player.value
            val pos = when {
                p.duration > 0L -> p.currentPosition
                _status.value.position > 0L -> _status.value.position
                else -> item.resumeMs
            }
            if (pos > 0L) {
                onProgress?.invoke(item.key, pos, p.duration.takeIf { it > 0L } ?: _status.value.duration)
                resume.arm(pos)
            }
        }
        prepare(item)
        startWatchdog()
    }

    /** Bloquea/desbloquea el canal actual. Devuelve el estado nuevo. */
    fun toggleChannelLock(): Boolean {
        _channelLocked.value = !_channelLocked.value
        if (_channelLocked.value) {
            // Empieza una cuenta limpia de reintentos con el candado.
            failures = 0
            reconnectJob?.cancel()
        }
        return _channelLocked.value
    }

    fun isPlaying(): Boolean = _player.value.isPlaying

    /**
     * Pausa al entrar en Ajustes o subpantallas. No detiene, no libera y no
     * reconstruye el reproductor: al volver la miniatura sigue en pausa.
     */
    fun pauseForNavigation() {
        _player.value.pause()
    }

    fun seekTo(ms: Long) {
        val p = _player.value
        val target = if (p.duration > 0) ms.coerceIn(0L, p.duration) else ms.coerceAtLeast(0L)
        p.seekTo(target)
        // Refresca ya el estado: si el usuario pausa y arrastra, la barra no debe volver a la posición vieja.
        _status.value = _status.value.copy(
            position = target,
            duration = if (p.duration > 0) p.duration else _status.value.duration,
        )
    }

    fun setVolume(value: Float) {
        val v = value.coerceIn(0f, 1f)
        _player.value.volume = v
        _status.value = _status.value.copy(volume = v)
        settingsStore.update { it.copy(volume = v) }
    }

    fun changeVolume(delta: Float) = setVolume((_status.value.volume + delta).coerceIn(0f, 1f))

    /** Silencia la miniatura sin sobrescribir el volumen guardado del usuario. */
    fun muteForPreview() {
        _player.value.volume = 0f
        _status.value = _status.value.copy(volume = 0f)
    }

    fun restoreVolume() {
        val v = settingsStore.current.volume
        _player.value.volume = v
        _status.value = _status.value.copy(volume = v)
    }

    fun tracks(type: Int): List<TrackInfo> {
        val groups = _player.value.currentTracks.groups
        val result = mutableListOf<TrackInfo>()
        groups.forEachIndexed { gi, group ->
            if (group.type != type) return@forEachIndexed
            for (ti in 0 until group.length) {
                val format: Format = group.getTrackFormat(ti)
                // Idioma real: código de la pista o, si falta, su etiqueta textual.
                val lang = languageName(format.language).let { name ->
                    if (name == tr("Idioma no identificado")) {
                        languageName(format.label).takeIf { it != tr("Idioma no identificado") }
                            ?: format.label?.takeIf { it.isNotBlank() }.orEmpty()
                    } else name
                }
                val codec = codecName(format)
                val channels = if (type == C.TRACK_TYPE_AUDIO) channelLayout(format.channelCount) else ""
                val forced = format.selectionFlags and C.SELECTION_FLAG_FORCED != 0
                val label = buildList {
                    if (lang.isNotBlank()) add(lang)
                    if (codec.isNotBlank()) add(codec)
                    if (channels.isNotBlank()) add(channels)
                    if (forced) add(tr("Forzados"))
                    format.label?.takeIf { it.isNotBlank() && it != lang }?.let { add(it) }
                }.joinToString(" · ").ifBlank { "Pista ${ti + 1}" }
                val selected = group.isTrackSelected(ti)
                result += TrackInfo(
                    group = gi,
                    track = ti,
                    label = if (selected) "✓ $label" else label,
                    type = type,
                    selected = selected,
                    language = lang,
                    codec = codec,
                )
            }
        }
        return result
    }

    /** Limita la altura de vídeo por ajuste 1080p y por velocidad de red medida. */
    private fun capVideoHeight() {
        // Una calidad elegida a mano en el reproductor manda sobre el tope automático.
        if (manualQuality != null) return
        val s = settingsStore.current
        // "Calidad por defecto": tope de resolución (AUTO y 4K no limitan).
        val qualityCap = when (s.quality) { "SD" -> 576; "HD" -> 720; "FHD" -> 1080; else -> Int.MAX_VALUE }
        val limit = minOf(if (s.limit1080p) 1080 else Int.MAX_VALUE, networkMaxHeight, qualityCap)
        if (limit == Int.MAX_VALUE) return
        val groups = _player.value.currentTracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
        // Si ninguna variante supera el tope no hay nada que limitar: forzar una pista justo al
        // arrancar reinicia el decodificador (destello) y desactiva la adaptación automática.
        val anyAbove = groups.any { group ->
            (0 until group.length).any { i -> group.isTrackSupported(i) && group.getTrackFormat(i).height > limit }
        }
        if (!anyAbove) return
        val best = groups.flatMap { group -> (0 until group.length).map { group to it } }
            .filter { (group, index) -> group.isTrackSupported(index) && (group.getTrackFormat(index).height ?: Int.MAX_VALUE) <= limit }
            .maxByOrNull { (group, index) -> group.getTrackFormat(index).height ?: 0 }
            ?: return
        _player.value.trackSelectionParameters = _player.value.trackSelectionParameters
            .buildUpon()
            .setOverrideForType(TrackSelectionOverride(best.first.mediaTrackGroup, best.second))
            .build()
    }

    /** 8 Mbps -> 1080p, 4 Mbps -> 720p, sin cortar la reproducción. */
    fun applyNetworkCap(mbps: Float) {
        networkMaxHeight = when {
            mbps < 4f -> 720
            mbps < 8f -> 1080
            else -> Int.MAX_VALUE
        }
        cappedKey = ""
        capVideoHeight()
    }

    fun selectTrack(info: TrackInfo) {
        val group = _player.value.currentTracks.groups.getOrNull(info.group) ?: return
        _player.value.trackSelectionParameters = _player.value.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(info.type, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, info.track))
            .build()
    }

    fun disableSubtitles() {
        _player.value.trackSelectionParameters = _player.value.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
    }

    fun setSubtitleSize(size: Float) = settingsStore.update { it.copy(subtitleSize = size) }

    /** Reaplica la calidad por defecto al vídeo que está sonando, sin reiniciar el reproductor. */
    fun applyQuality() {
        manualQuality = null
        cappedKey = ""
        val p = _player.value
        // Quita el tope anterior y vuelve a calcular el nuevo.
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO).build()
        capVideoHeight()
    }

    /** Calidades que ofrece el stream actual (según las variantes de vídeo disponibles). */
    fun qualityOptions(): List<String> {
        val heights = _player.value.currentTracks.groups
            .filter { it.type == C.TRACK_TYPE_VIDEO }
            .flatMap { group -> (0 until group.length).map { group.getTrackFormat(it).height ?: 0 } }
            .filter { it > 0 }
            .distinct()
            .sortedDescending()
        return (listOf("AUTO") + heights.map { qualityLabel(it) }).distinct()
    }

    /**
     * Cambia de variante sin reiniciar: selecciona una pista del mismo grupo HLS/DASH.
     * La posición actual se conserva, por lo que sigue en el mismo minuto.
     */
    fun setQuality(label: String) {
        val p = _player.value
        val builder = p.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        if (label == "AUTO") {
            manualQuality = null
            applyQuality()
            updateMediaInfo()
            return
        }
        val target = when {
            label.contains("4K", true) -> 2160
            label.contains("1080", true) -> 1080
            label.contains("720", true) -> 720
            label.contains("480", true) -> 480
            label.contains("360", true) -> 360
            else -> label.filter { it.isDigit() }.toIntOrNull() ?: 0
        }
        val candidates = _player.value.currentTracks.groups
            .filter { it.type == C.TRACK_TYPE_VIDEO }
            .flatMap { group -> (0 until group.length).map { index -> Triple(group, index, group.getTrackFormat(index).height ?: 0) } }
            .filter { (group, index, _) -> group.isTrackSupported(index) }
        val chosen = candidates.filter { (_, _, h) -> target == 0 || h <= target }.maxByOrNull { (_, _, h) -> h }
            ?: candidates.minByOrNull { (_, _, h) -> if (target == 0) 0 else kotlin.math.abs(h - target) }
        if (chosen != null) {
            manualQuality = label
            builder.setOverrideForType(TrackSelectionOverride(chosen.first.mediaTrackGroup, chosen.second))
        }
        p.trackSelectionParameters = builder.build()
        updateMediaInfo()
    }

    private fun qualityLabel(height: Int): String = when {
        height <= 0 -> "Auto"
        height >= 2000 -> "4K"
        height >= 1000 -> "1080p"
        height >= 700 -> "720p"
        height >= 450 -> "480p"
        else -> "360p"
    }

    private fun updateMediaInfo() {
        val p = _player.value
        val format = p.currentTracks.groups
            .firstOrNull { it.type == C.TRACK_TYPE_VIDEO && it.isSelected }
            ?.let { group ->
                val index = (0 until group.length).firstOrNull { group.isTrackSelected(it) } ?: 0
                if (group.length > index) group.getTrackFormat(index) else null
            }
        val height = format?.height ?: 0
        val width = format?.width ?: 0
        val codec = format?.let { f -> f.codecs?.takeIf { it.isNotBlank() } ?: f.sampleMimeType.orEmpty() }.orEmpty()
        val bitrate = format?.bitrate?.takeIf { it > 0 }?.toLong() ?: 0L
        _mediaInfo.value = MediaInfo(width, height, codec, bitrate, qualityLabel(height))
    }

    fun applyAvSync(deltaMs: Int) {
        if (deltaMs == 0) return
        val p = _player.value
        settingsStore.update { it.copy(audioDelayMs = deltaMs) }
        if (current?.live == false && p.duration > 0) {
            p.seekTo((p.currentPosition + deltaMs).coerceIn(0, p.duration))
            repository.notify("Sincronización A/V ajustada ${deltaMs} ms")
        } else {
            repository.notify("Offset A/V guardado: ${deltaMs} ms (se aplicará al reconectar)")
        }
    }

    fun applySettings() {
        decoderLoggedKey = ""
        forceSwDecoder = false
        val item = current
        if (item == null) {
            // Aunque no haya vídeo sonando, el siguiente play debe usar un reproductor
            // creado con el decodificador y demás ajustes recién elegidos.
            _player.value.release()
            _player.value = buildPlayer()
            return
        }
        val pos = _player.value.currentPosition
        // Mismo contenido, mismo punto: se rearma el salto y se conserva la
        // posición tras reconstruir el reproductor por un ajuste.
        if (!item.live) resume.arm(pos)
        _player.value.release()
        _player.value = buildPlayer()
        prepare(item)
    }

    fun stop() {
        val item = current
        val p = _player.value
        if (item != null && !item.live && p.currentPosition > 0 && resume.canSaveProgress()) {
            onProgress?.invoke(item.key, p.currentPosition, p.duration)
        }
        resume.onPermanentFailure()
        playToken++
        watchdogJob?.cancel()
        reconnectJob?.cancel()
        probeJob?.cancel()
        _player.value.stop()
        // Sin elemento actual: al volver a abrir el mismo canal SIEMPRE se
        // vuelve a preparar (antes quedaba en negro porque la clave coincidía).
        current = null
        _status.value = PlayerStatus()
    }

    fun release() {
        playToken++
        watchdogJob?.cancel()
        reconnectJob?.cancel()
        probeJob?.cancel()
        _player.value.release()
    }

    fun subtitleFileFor(id: String): String = ""

    companion object {
        private const val MAX_RETRIES = 3
        /** Banderas del extractor TS para flujos IPTV reales (fotogramas clave no IDR, límites de unidad de acceso). */
        private const val IPTV_TS_FLAGS =
            DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS
        /** Segundos sin datos antes de probar otra configuración de stream (antes 20). */
        private const val NO_DATA_STEP_SECONDS = 12
        /** Reintentos del mismo canal cuando está bloqueado con el candado. */
        private const val MAX_LOCK_RETRIES = 10
        private const val RESUME_TIMEOUT_MS = 15_000L
        /** Mismo agente que el reproductor externo: máxima compatibilidad con servidores IPTV. */
        private const val DEFAULT_UA = "VLC/3.0.20 LibVLC/3.0.20"
        private const val BROWSER_UA = "Mozilla/5.0 (Linux; Android 12; TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36"
    }
}


/**
 * Fábrica de renderizadores con FFmpeg. Con "Audio passthrough" desactivado el audio se decodifica siempre
 * a PCM estéreo; activado, ExoPlayer consulta las capacidades HDMI del equipo y envía AC3/EAC3/DTS sin decodificar.
 */
private class NebulaRenderersFactory(
    context: Context,
    private val passthrough: Boolean,
) : NextRenderersFactory(context) {
    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean,
    ): AudioSink? {
        if (passthrough) return super.buildAudioSink(context, enableFloatOutput, enableAudioTrackPlaybackParams)
        return DefaultAudioSink.Builder(context)
            .setAudioCapabilities(AudioCapabilities.DEFAULT_AUDIO_CAPABILITIES)
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .build()
    }
}

private val SubtitleTimeLine = Regex(
    "([0-9]{2}):([0-9]{2}):([0-9]{2})[,.]([0-9]{3})\\s*-->\\s*([0-9]{2}):([0-9]{2}):([0-9]{2})[,.]([0-9]{3})",
)

/** Suma [offsetMs] a cada marca de tiempo de un SRT/VTT, sin bajar de 0. */
private fun shiftSubtitleTimes(text: String, offsetMs: Int): String {
    if (offsetMs == 0) return text
    fun shift(h: String, m: String, sec: String, ms: String): String {
        val total = (((h.toLong() * 60 + m.toLong()) * 60 + sec.toLong()) * 1000 + ms.toLong()) + offsetMs
        val clamped = total.coerceAtLeast(0L)
        val hh = clamped / 3_600_000
        val mm = (clamped / 60_000) % 60
        val ss = (clamped / 1000) % 60
        val mmm = clamped % 1000
        return "%02d:%02d:%02d,%03d".format(hh, mm, ss, mmm)
    }
    return SubtitleTimeLine.replace(text) { match ->
        val (h1, m1, s1, ms1, h2, m2, s2, ms2) = match.destructured
        "${shift(h1, m1, s1, ms1)} --> ${shift(h2, m2, s2, ms2)}"
    }
}
