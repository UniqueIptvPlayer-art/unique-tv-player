package com.jyan.nebulatv.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jyan.nebulatv.AppContainer
import com.jyan.nebulatv.ui.AppNav
import com.jyan.nebulatv.ui.Screen
import com.jyan.nebulatv.ui.components.BigButton
import com.jyan.nebulatv.ui.components.BigKeyboardDialog
import com.jyan.nebulatv.ui.components.KeyboardTarget
import com.jyan.nebulatv.ui.components.TvTextField
import com.jyan.nebulatv.ui.components.rememberKeyboard
import com.jyan.nebulatv.ui.theme.Oled
import com.jyan.nebulatv.util.tr
import com.jyan.nebulatv.util.trf

/** Página donde se compra o se activa la licencia. Cámbiala cuando exista la tienda. */
private const val BUY_URL = "https://uniquetvplayer.gumroad.com/l/vhwmga"

/**
 * Pantalla de licencia: estado de la prueba, precio, compra y activación de un
 * código Pro (pegado, escrito con el teclado de TV o cargado desde un archivo USB).
 */
@Composable
fun ProScreen(nav: AppNav, container: AppContainer, closable: Boolean = true, reason: String = "") {
    val entitlement by container.entitlement.state.collectAsState()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val keyboard = rememberKeyboard()
    var code by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var showCode by remember { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull().orEmpty()
            message = when {
                text.isBlank() -> tr("No se pudo leer el archivo")
                container.entitlement.activate(text) -> tr("¡Licencia Pro activada!")
                else -> tr("Licencia no válida")
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Oled.Background)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("UNIQUE TV PLAYER", color = Oled.Neon, fontSize = 38.sp, fontWeight = FontWeight.Bold)
            Text("PRO", color = Oled.Text, fontSize = 56.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                when {
                    entitlement.pro -> tr("Pro activo")
                    entitlement.trialActive -> trf("Prueba: quedan {0} h", entitlement.hoursLeft)
                    else -> tr("Tu prueba de 48 horas ha terminado")
                },
                color = if (entitlement.expired) Oled.Danger else Oled.Text,
                fontSize = 24.sp,
            )
            if (reason.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(reason, color = Oled.Muted, fontSize = 18.sp)
            }
            Spacer(Modifier.height(18.dp))

            if (!entitlement.pro) {
                Text(tr("19,99 € · pago único, para siempre"), color = Oled.Neon, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(
                    tr("Pro desbloquea perfiles, grabaciones y multivista. La reproducción sigue disponible en modo básico."),
                    color = Oled.Muted,
                    fontSize = 17.sp,
                )
                Spacer(Modifier.height(18.dp))
                Row {
                    BigButton(tr("Comprar Pro"), { openUrl(context, BUY_URL) }, Modifier.width(260.dp), primary = true)
                    Spacer(Modifier.width(12.dp))
                    BigButton(tr("Ya tengo licencia"), { showCode = !showCode }, Modifier.width(260.dp))
                }
                if (showCode) {
                    Spacer(Modifier.height(18.dp))
                    TvTextField(tr("Código de licencia"), code, { code = it }, keyboard, Modifier.fillMaxWidth(0.85f))
                    Spacer(Modifier.height(10.dp))
                    Row {
                        BigButton(tr("Pegar"), {
                            clipboard.getText()?.text?.let { code = it.trim() }
                        }, Modifier.width(180.dp))
                        Spacer(Modifier.width(10.dp))
                        BigButton(tr("Teclado"), {
                            keyboard.target = KeyboardTarget(tr("Código de licencia"), code) { code = it }
                        }, Modifier.width(180.dp))
                        Spacer(Modifier.width(10.dp))
                        BigButton(tr("Activar"), {
                            message = if (container.entitlement.activate(code)) {
                                tr("¡Licencia Pro activada!")
                            } else {
                                tr("Licencia no válida")
                            }
                        }, Modifier.width(180.dp), primary = true)
                    }
                    Spacer(Modifier.height(10.dp))
                    BigButton(tr("Cargar licencia desde archivo (USB)"), {
                        importLauncher.launch(arrayOf("text/plain", "*/*"))
                    }, Modifier.fillMaxWidth(0.85f))
                }
            }

            if (message.isNotBlank()) {
                Spacer(Modifier.height(14.dp))
                Text(message, color = Oled.Text, fontSize = 19.sp)
            }
            if (closable) {
                Spacer(Modifier.height(22.dp))
                BigButton(tr("Volver"), { nav.go(Screen.LIVE) }, Modifier.width(260.dp), primary = entitlement.pro)
            }
        }
    }
    BigKeyboardDialog(keyboard, title = tr("Teclado de TV"))
}

private fun openUrl(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}
