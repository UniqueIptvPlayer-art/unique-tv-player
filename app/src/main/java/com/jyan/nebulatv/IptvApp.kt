package com.jyan.nebulatv

import android.app.Application
import android.content.Context
import android.view.KeyEvent
import com.jyan.nebulatv.data.AppRepository
import com.jyan.nebulatv.data.CatalogService
import com.jyan.nebulatv.data.JsonStore
import com.jyan.nebulatv.data.SettingsStore
import com.jyan.nebulatv.data.db.CatalogDbStore
import com.jyan.nebulatv.player.NebulaPlayerManager
import com.jyan.nebulatv.player.RecordingManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    val app: Context = context.applicationContext
    val store = JsonStore(app)
    val settings = SettingsStore(app)
    val catalogDb = CatalogDbStore(app)
    val repository = AppRepository(app, store, settings, catalogDb)
    val catalog = CatalogService(app, repository, settings)
    val metadata = com.jyan.nebulatv.data.VodMetadataService(repository, settings)
    val player = NebulaPlayerManager(app, repository, settings)
    val recording = RecordingManager(app, repository, settings)
    val videoHost = com.jyan.nebulatv.ui.components.VideoHost()
    val snapshots = com.jyan.nebulatv.data.UiSnapshotStore(app)
    val entitlement = com.jyan.nebulatv.entitlement.EntitlementManager(app)

    init {
        repository.onVisibilityChanged = { snapshots.clear() }
    }
}

class NebulaApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        CrashReporter.install(this)
        CrashReporter.mark("Application.onCreate start")
        super.onCreate()
        try {
            container = AppContainer(this)
            com.jyan.nebulatv.service.EpgWorker.schedule(this)
            com.jyan.nebulatv.service.CatalogWorker.schedule(this)
            // Room y la lista guardada se abren YA, en segundo plano, mientras Android crea la
            // actividad y la interfaz (antes empezaban después del primer fotograma). loadAll() es
            // idempotente: la llamada de AppRoot espera a esta o no hace nada si ya terminó.
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                runCatching { container.repository.loadAll() }
            }
            CrashReporter.mark("AppContainer OK")
        } catch (t: Throwable) {
            CrashReporter.mark("AppContainer FAILED: ${t.javaClass.name}: ${t.message}")
            throw t
        }
    }
}

val Context.appContainer: AppContainer
    get() = (applicationContext as NebulaApp).container

/** Puente de teclas físicas del mando a distancia hacia la capa Compose. */
object RemoteKeys {
    var onPlayPause: (() -> Unit)? = null
    var onNext: (() -> Unit)? = null
    var onPrevious: (() -> Unit)? = null
    var onForward: (() -> Unit)? = null
    var onRewind: (() -> Unit)? = null
    var onMenu: (() -> Unit)? = null
    var onPlayerMenu: (() -> Unit)? = null
    /** Solo en pantalla completa: Atrás actúa al PULSAR, sin esperar a soltar. */
    var onBack: (() -> Unit)? = null
    private var backConsumed = false

    fun clearPlayerKeys() {
        onPlayPause = null
        onNext = null
        onPrevious = null
        onForward = null
        onRewind = null
    }

    /** true cuando la actividad debe consumir el evento y no pasarlo a Compose. */
    fun dispatch(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_ESCAPE) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                val handler = onBack ?: return false
                backConsumed = true
                if (event.repeatCount == 0) handler()
                return true
            }
            // El «soltar» de la misma pulsación no debe volver a ejecutar Atrás.
            val consumed = backConsumed
            backConsumed = false
            return consumed
        }
        if (event.action != KeyEvent.ACTION_DOWN) return false
        val handled: Boolean = when (event.keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_PLAY,
            KeyEvent.KEYCODE_MEDIA_PAUSE -> run { onPlayPause?.invoke(); onPlayPause != null }

            KeyEvent.KEYCODE_MEDIA_NEXT,
            KeyEvent.KEYCODE_CHANNEL_UP -> run { onNext?.invoke(); onNext != null }

            KeyEvent.KEYCODE_MEDIA_PREVIOUS,
            KeyEvent.KEYCODE_CHANNEL_DOWN -> run { onPrevious?.invoke(); onPrevious != null }

            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> run { onForward?.invoke(); onForward != null }

            KeyEvent.KEYCODE_MEDIA_REWIND -> run { onRewind?.invoke(); onRewind != null }

            KeyEvent.KEYCODE_MENU,
            KeyEvent.KEYCODE_INFO -> run { onMenu?.invoke(); onMenu != null }

            else -> false
        }
        return handled
    }
}
