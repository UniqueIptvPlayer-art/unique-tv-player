package com.jyan.nebulatv

import android.app.PictureInPictureParams
import android.content.ClipData
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.DragEvent
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.jyan.nebulatv.util.uiScaleFactor
import com.jyan.nebulatv.data.CredentialDropRouter
import com.jyan.nebulatv.ui.AppRoot
import com.jyan.nebulatv.ui.theme.NebulaTheme
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Raíz de contenido que intercepta el arrastre ANTES que los campos de texto.
 *
 * Android entrega ACTION_DROP al hijo más profundo que aceptó el arrastre; un
 * OutlinedTextField lo consumiría y el texto acabaría en la casilla equivocada
 * o se perdería. Aquí, si el punto cae sobre una casilla Xtream registrada, se
 * captura el contenido del clip y se asigna al campo real; si no, el evento
 * sigue su curso normal (pegar texto en cualquier otro campo).
 */
private class DropInterceptLayout(context: Context) : FrameLayout(context) {
    override fun dispatchDragEvent(event: DragEvent): Boolean {
        when (event.action) {
            DragEvent.ACTION_DROP -> {
                val text = textOf(event)
                if (text.isNotBlank()) {
                    // 1) Si cae sobre una casilla registrada (coords de ventana), se asigna directo.
                    if (CredentialDropRouter.handleDrop(event.x, event.y, text)) return true
                    // 2) Fallback seguro: si hay un único destino razonable o se suelta fuera,
                    // se entrega al manejador activo (LoginScreen) para reparto/confirmación.
                    if (CredentialDropRouter.handleLooseDrop(text)) return true
                }
            }
            DragEvent.ACTION_DRAG_STARTED -> {
                // Aceptar texto arrastrado desde otra app (clipData puede ser null en STARTED en algunos casos).
                val desc = event.clipDescription
                val canText = desc?.hasMimeType("text/plain") == true ||
                    desc?.hasMimeType("text/*") == true ||
                    hasText(event.clipData)
                if (canText) {
                    super.dispatchDragEvent(event)
                    return true
                }
            }
            else -> Unit
        }
        return super.dispatchDragEvent(event)
    }

    private fun hasText(clip: ClipData?): Boolean =
        clip != null && (0 until clip.itemCount).any { i ->
            val item = clip.getItemAt(i)
            item.text != null || item.uri != null
        }

    private fun textOf(event: DragEvent): String {
        val clip = event.clipData ?: return ""
        return (0 until clip.itemCount)
            .mapNotNull { i ->
                val item = clip.getItemAt(i)
                item.text?.toString()
                    ?: item.uri?.toString()
            }
            .joinToString("\n")
    }
}

class MainActivity : ComponentActivity() {
    /** true solo cuando el usuario pidió el PiP del sistema; la miniatura internas no cuenta. */
    private var systemPipRequested = false
    private var inSystemPip = false

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.jyan.nebulatv.util.UiLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        CrashReporter.mark("MainActivity.onCreate start")
        super.onCreate(savedInstanceState)
        // El cursor lo controla el sistema (Ajustes de la Smart Box); la app solo observa eventos.
        CrashReporter.mark("MainActivity before setContent")
        // Raíz propia: intercepta el arrastre de credenciales antes que los
        // campos de texto. El resto de la jerarquía Compose no cambia.
        val compose = ComposeView(this).apply {
            setContent {
                // Escala global: adapta toda la interfaz al tamaño real del equipo
                // (y limita la «letra enorme» del sistema para que nada se recorte).
                val settings by appContainer.settings.flow.collectAsState()
                val baseDensity = LocalDensity.current
                val screenWidthDp = LocalConfiguration.current.screenWidthDp
                val scale = uiScaleFactor(settings.uiScale, screenWidthDp)
                CompositionLocalProvider(
                    LocalDensity provides Density(
                        density = baseDensity.density * scale,
                        fontScale = baseDensity.fontScale.coerceAtMost(1f),
                    ),
                ) {
                    NebulaTheme {
                        AppRoot(openLastOnLaunch = intent?.getBooleanExtra("open_last", false) == true)
                    }
                }
            }
        }
        val params = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        setContentView(DropInterceptLayout(this).apply { addView(compose, params) }, params)
        CrashReporter.mark("MainActivity after setContent")
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // Algunos mandos de fábrica mandan OK como botón de gamepad.
        val normalized = if (event.keyCode == KeyEvent.KEYCODE_BUTTON_A || event.keyCode == KeyEvent.KEYCODE_BUTTON_SELECT) {
            KeyEvent(
                event.downTime, event.eventTime, event.action, KeyEvent.KEYCODE_DPAD_CENTER, event.repeatCount,
                event.metaState, event.deviceId, event.scanCode, event.flags, event.source,
            )
        } else event
        if (RemoteKeys.dispatch(normalized)) return true
        return super.dispatchKeyEvent(normalized)
    }

    override fun onPause() {
        super.onPause()
        // Si la app pasa a segundo plano (home, cambio de app, cerrar) se corta el
        // audio inmediatamente. La única excepción es el PiP de sistema solicitado
        // explícitamente, que debe seguir reproduciendo.
        if (!inSystemPip && !systemPipRequested && !isChangingConfigurations) {
            runCatching { appContainer.player.stop() }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!inSystemPip && !systemPipRequested) {
            runCatching { appContainer.player.stop() }
        }
        // Al minimizar/cerrar, espera brevemente a que Room termine de escribir.
        runCatching {
            runBlocking {
                withTimeoutOrNull(5_000L) { appContainer.repository.flush() }
            }
        }
    }

    override fun onDestroy() {
        if (!inSystemPip) {
            // Si la actividad se recrea (no se está cerrando), basta con parar:
            // el único ExoPlayer del proceso debe seguir siendo reutilizable.
            if (isFinishing) runCatching { appContainer.player.release() }
            else runCatching { appContainer.player.stop() }
        }
        super.onDestroy()
    }

    fun enterPip(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        systemPipRequested = true
        val ok = try {
            enterPictureInPictureMode(PictureInPictureParams.Builder().build())
        } catch (_: Exception) {
            false
        }
        if (!ok) systemPipRequested = false
        return ok
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inSystemPip = isInPictureInPictureMode
        systemPipRequested = false
        // Al cerrar el PiP, onStop/onDestroy cortan el audio. Al volver a pantalla
        // completa no se toca el reproductor: el vídeo debe continuar.
    }
}
