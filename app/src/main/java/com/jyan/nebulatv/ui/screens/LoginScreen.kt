package com.jyan.nebulatv.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jyan.nebulatv.AppContainer
import com.jyan.nebulatv.data.CredentialAssignment
import com.jyan.nebulatv.data.CredentialDraft
import com.jyan.nebulatv.data.CredentialDropRouter
import com.jyan.nebulatv.data.CredentialField
import com.jyan.nebulatv.data.DropBox
import com.jyan.nebulatv.data.M3uUrl
import com.jyan.nebulatv.data.ProviderSpeedResult
import com.jyan.nebulatv.data.ProviderSpeedTest
import com.jyan.nebulatv.data.model.AccountType
import com.jyan.nebulatv.data.model.Playlist
import com.jyan.nebulatv.ui.AppNav
import com.jyan.nebulatv.ui.components.BigButton
import com.jyan.nebulatv.ui.components.BigKeyboardDialog
import com.jyan.nebulatv.ui.components.HorizontalTabs
import com.jyan.nebulatv.ui.components.TvTextField
import com.jyan.nebulatv.ui.components.rememberKeyboard
import com.jyan.nebulatv.ui.mouse.tvNeonHover
import com.jyan.nebulatv.ui.theme.Oled
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun LoginScreen(nav: AppNav, container: AppContainer) {
    val context = LocalContext.current
    val playlists by container.repository.playlists.collectAsState()
    val activeIds by container.repository.activeIds.collectAsState()
    val settings by container.settings.flow.collectAsState()
    val clipboard = LocalClipboardManager.current
    val keyboard = rememberKeyboard()
    var type by remember {
        mutableStateOf(
            when (nav.loginPreset) {
                "M3U_URL" -> AccountType.M3U_URL
                "M3U_FILE" -> AccountType.M3U_FILE
                "STALKER" -> AccountType.STALKER
                else -> AccountType.XTREAM
            },
        )
    }
    var editingId by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var server by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var m3uUrl by remember { mutableStateOf("") }
    var localPath by remember { mutableStateOf("") }
    var epgUrl by remember { mutableStateOf("") }
    var portalUrl by remember { mutableStateOf("") }
    var mac by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var pinTarget by remember { mutableStateOf<Playlist?>(null) }
    var pinInput by remember { mutableStateOf("") }
    var testResult by remember { mutableStateOf("") }
    var providerSpeed by remember { mutableStateOf<ProviderSpeedResult?>(null) }
    var speedBusy by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var scopeTarget by remember { mutableStateOf<Playlist?>(null) }
    var showPassword by remember { mutableStateOf(false) }
    var credentialNotice by remember { mutableStateOf("") }
    LaunchedEffect(credentialNotice) {
        if (credentialNotice.isNotBlank()) {
            delay(2500)
            credentialNotice = ""
        }
    }

    // Pega o arrastra credenciales en la casilla indicada. Un bloque con varios
    // componentes se reparte entre servidor/usuario/contraseña; un dato suelto
    // se escribe solo en la casilla de destino. La lógica vive en
    // CredentialDraft (JVM, testeable) y esta pantalla solo aplica el resultado.
    fun assign(assignment: CredentialAssignment) {
        if (!assignment.changed) {
            credentialNotice = "✓ Sin cambios: el valor ya estaba"
            return
        }
        assignment.values[CredentialField.SERVER]?.let { server = it }
        assignment.values[CredentialField.USER]?.let { username = it }
        assignment.values[CredentialField.PASSWORD]?.let { password = it }
        credentialNotice = if (assignment.block) "✓ Credenciales Xtream aplicadas" else "✓ Pegado"
    }

    // Nunca se pisa una conexión Xtream ya completa sin confirmación.
    var pendingAssignment by remember { mutableStateOf<CredentialAssignment?>(null) }
    fun requestAssignment(assignment: CredentialAssignment) {
        val working = server.isNotBlank() && username.isNotBlank() && password.isNotBlank()
        if (working && assignment.changed) pendingAssignment = assignment else assign(assignment)
    }

    fun applyCredentials(raw: String, target: CredentialField) {
        // Fuera de Xtream no hay credenciales que repartir: el texto pegado o
        // arrastrado se escribe tal cual en el campo correspondiente (antes se
        // perdía porque solo existía el manejador de Xtream).
        if (type != AccountType.XTREAM) {
            val value = raw.trim()
            if (value.isBlank()) return
            when (target) {
                CredentialField.SERVER -> when (type) {
                    AccountType.M3U_URL -> m3uUrl = value
                    AccountType.M3U_FILE -> localPath = value
                    else -> portalUrl = value
                }
                CredentialField.USER -> if (type == AccountType.STALKER) mac = value else username = value
                CredentialField.PASSWORD -> if (type == AccountType.STALKER) token = value else password = value
            }
            credentialNotice = "✓ Pegado"
            return
        }
        val draft = CredentialDraft(server, username, password)
        requestAssignment(draft.applyDrop(raw, target))
    }

    // La raíz de la actividad intercepta el arrastre nativo antes de que lo
    // consuma el campo de texto; aquí se le dice qué hacer con el texto soltado.
    DisposableEffect(Unit) {
        CredentialDropRouter.attach { text, field -> applyCredentials(text, field) }
        onDispose {
            CredentialDropRouter.detach()
            CredentialDropRouter.clearFields()
        }
    }

    fun Modifier.credentialInput(field: CredentialField): Modifier = this
        .onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown && event.isCtrlPressed && event.key == Key.V) {
                val text = clipboard.getText()?.text
                if (text.isNullOrBlank()) false else { applyCredentials(text, field); true }
            } else {
                false
            }
        }
        .onGloballyPositioned { coords ->
            // Coordenadas de la raíz Compose: coinciden con las del DragEvent
            // nativo que intercepta DropInterceptLayout en la actividad.
            val rect = coords.boundsInRoot()
            CredentialDropRouter.register(
                field,
                DropBox(rect.left, rect.top, rect.right, rect.bottom),
            )
        }
        .dragAndDropTarget(
            shouldStartDragAndDrop = { event ->
                val clip = event.toAndroidDragEvent().clipData
                clip != null && (0 until clip.itemCount).any { clip.getItemAt(it).text != null }
            },
            target = object : DragAndDropTarget {
                override fun onDrop(event: DragAndDropEvent): Boolean {
                    val clip = event.toAndroidDragEvent().clipData ?: return false
                    val text = (0 until clip.itemCount)
                        .mapNotNull { clip.getItemAt(it).text?.toString() }
                        .joinToString("\n")
                    if (text.isBlank()) return false
                    applyCredentials(text, field)
                    return true
                }
            },
        )
    var updateInterval by remember { mutableStateOf("24H") }
    val pinKeyboard = rememberKeyboard()


    // El formulario nunca se rellena con credenciales anteriores. Se borra además la copia
    // que versiones antiguas guardaban en los ajustes (cada lista conserva las suyas).
    LaunchedEffect(settings.lastServer, settings.lastUsername, settings.lastPassword) {
        if (settings.lastServer.isNotEmpty() || settings.lastUsername.isNotEmpty() || settings.lastPassword.isNotEmpty()) {
            container.settings.update { it.copy(lastServer = "", lastUsername = "", lastPassword = "") }
        }
    }

    fun loadFor(p: Playlist?) {
        editingId = p?.id
        name = p?.name.orEmpty()
        type = p?.type ?: type
        server = p?.server.orEmpty()
        username = p?.username.orEmpty()
        password = p?.password.orEmpty()
        m3uUrl = p?.m3uUrl.orEmpty()
        localPath = p?.localPath.orEmpty()
        epgUrl = p?.epgUrl.orEmpty()
        portalUrl = p?.portalUrl.orEmpty()
        mac = p?.mac.orEmpty()
        token = p?.token.orEmpty()
        updateInterval = p?.updateInterval ?: "24H"
        pin = p?.let { if (it.locked) "****" else "" }.orEmpty()
        showPassword = false
        credentialNotice = ""
        testResult = ""
        providerSpeed = null
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {}
            localPath = uri.toString()
            if (name.isBlank()) name = uri.lastPathSegment ?: "M3U local"
            type = AccountType.M3U_FILE
        }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { container.repository.exportTo(uri) }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { container.repository.importFrom(uri) }
    }

    fun persist(): Playlist {
        fun key(value: String) = value.trim().trimEnd('/').lowercase()
        // Un enlace get.php de un panel se guarda como Xtream Codes: su M3U puede pesar
        // cientos de MB (20+ minutos) y la API de Xtream carga rápido.
        val panel = if (type == AccountType.M3U_URL) M3uUrl.xtreamAccount(m3uUrl) else null
        val finalType = if (panel != null) AccountType.XTREAM else type
        // Evita guardar dos veces la misma cuenta: Xtream por servidor+usuario, M3U por URL, MAG por portal+MAC.
        val duplicate = if (editingId == null) playlists.firstOrNull { p ->
            when (type) {
                AccountType.XTREAM -> p.type == AccountType.XTREAM &&
                    key(p.server) == key(server) && key(p.username) == key(username)
                AccountType.M3U_URL -> p.type == AccountType.M3U_URL &&
                    m3uUrl.isNotBlank() && key(p.m3uUrl) == key(M3uUrl.normalize(m3uUrl))
                AccountType.M3U_FILE -> p.type == AccountType.M3U_FILE &&
                    localPath.isNotBlank() && p.localPath == localPath
                AccountType.STALKER -> p.type == AccountType.STALKER &&
                    key(p.portalUrl) == key(portalUrl) && key(p.mac) == key(mac)
            }
        } else null
        val effectiveId = editingId ?: duplicate?.id ?: UUID.randomUUID().toString()
        val base = playlists.firstOrNull { it.id == effectiveId }
        val playlist = Playlist(
            id = effectiveId,
            name = name.ifBlank { base?.name ?: "Lista ${playlists.size + 1}" },
            type = finalType,
            server = when {
                panel != null -> panel.server
                type == AccountType.XTREAM -> server.trim()
                else -> ""
            },
            username = when {
                panel != null -> panel.username
                type == AccountType.XTREAM -> username.trim()
                else -> ""
            },
            password = when {
                panel != null -> panel.password
                type == AccountType.XTREAM -> password.trim()
                else -> ""
            },
            m3uUrl = if (type == AccountType.M3U_URL && panel == null) M3uUrl.normalize(m3uUrl) else "",
            localPath = if (type == AccountType.M3U_FILE) localPath else "",
            epgUrl = epgUrl.trim(),
            portalUrl = if (type == AccountType.STALKER) portalUrl.trim() else "",
            mac = if (type == AccountType.STALKER) mac.trim() else "",
            token = if (type == AccountType.STALKER) token.trim() else "",
            locked = base?.locked == true,
            enabled = base?.enabled ?: true,
            channels = base?.channels ?: emptyList(),
            movies = base?.movies ?: emptyList(),
            series = base?.series ?: emptyList(),
            categories = base?.categories ?: emptyList(),
            updateInterval = updateInterval,
            lastUpdated = base?.lastUpdated ?: 0L,
            blockedBlocks = base?.blockedBlocks ?: emptyList(),
            dataVersion = base?.dataVersion ?: 0,
            expiresAt = base?.expiresAt,
        )
        if (base == null) container.repository.addPlaylist(playlist) else container.repository.updatePlaylist(playlist)
        loadFor(null)
        container.repository.notify(
            when {
                panel != null -> "Enlace de panel detectado: guardado como Xtream Codes (carga rápida)"
                duplicate != null -> "Lista existente actualizada, sin duplicados: ${playlist.name}"
                else -> "Lista guardada: ${playlist.name}"
            },
        )
        return playlist
    }

    fun buildTest(): Playlist {
        // Misma regla que al guardar: un panel get.php se prueba por Xtream (rápido).
        val panel = if (type == AccountType.M3U_URL) M3uUrl.xtreamAccount(m3uUrl) else null
        return Playlist(
            id = editingId ?: "test", name = name,
            type = if (panel != null) AccountType.XTREAM else type,
            server = panel?.server ?: server, username = panel?.username ?: username,
            password = panel?.password ?: password,
            m3uUrl = if (panel == null) M3uUrl.normalize(m3uUrl) else "",
            localPath = localPath, epgUrl = epgUrl,
            portalUrl = portalUrl, mac = mac, token = token,
        )
    }

    fun runTest() {
        busy = true
        testResult = "Probando conexión…"
        val test = buildTest()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            val result = container.catalog.test(test)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                busy = false
                testResult = result
                container.repository.notify(result)
            }
        }
    }

    fun cycleUpdate(playlist: Playlist) {
        // El worker periódico respeta estos intervalos (AHORA/6H/12H/24H) y NUNCA.
        val next = when (playlist.updateInterval) {
            "AHORA" -> "6H"
            "6H" -> "12H"
            "12H" -> "24H"
            "24H" -> "NUNCA"
            else -> "AHORA"
        }
        container.repository.updatePlaylist(playlist.copy(updateInterval = next))
        container.repository.notify("${playlist.name}: actualización $next")
    }

    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()
    val scrollScope = rememberCoroutineScope()
    val screenFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(120); runCatching { screenFocus.requestFocus() } }
    DisposableEffect(screenFocus) {
        nav.contentFocus = screenFocus
        onDispose { if (nav.contentFocus === screenFocus) nav.contentFocus = null }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .focusRequester(screenFocus)
            .focusGroup()
            // En vista previa: las casillas de texto se quedaban con ▲/▼ y el foco no salía.
            .onPreviewKeyEvent { event ->
                val direction = when (event.key) {
                    Key.DirectionUp -> FocusDirection.Up
                    Key.DirectionDown -> FocusDirection.Down
                    else -> return@onPreviewKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown && !focusManager.moveFocus(direction)) {
                    val step = if (direction == FocusDirection.Down) 300f else -300f
                    scrollScope.launch { listState.animateScrollBy(step) }
                }
                true
            },
    ) {
        item {
            Text("LISTAS Y CUENTAS", color = Oled.Neon, fontSize = 38.sp)
            Text("Añade Xtream Codes, M3U (URL o USB) o portal MAC/Stalker", color = Oled.Muted, fontSize = 18.sp)
            Spacer(Modifier.height(18.dp))
        }
        item {
            HorizontalTabs(Modifier.fillMaxWidth().height(86.dp)) {
                items(AccountType.entries) { value ->
                    BigButton(
                        text = when (value) {
                            AccountType.XTREAM -> "XTREAM"
                            AccountType.M3U_URL -> "M3U URL"
                            AccountType.M3U_FILE -> "M3U USB"
                            AccountType.STALKER -> "MAC / MAG"
                        },
                        onClick = { type = value },
                        primary = type == value,
                        modifier = Modifier.width(200.dp),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        item {
            TvTextField("Nombre de la lista", name, { name = it }, keyboard, Modifier.fillMaxWidth(0.75f))
            Spacer(Modifier.height(10.dp))
            when (type) {
                AccountType.XTREAM -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TvTextField(
                            "Servidor (http://proveedor:8080)", server, { server = it }, keyboard,
                            Modifier.weight(1f).credentialInput(CredentialField.SERVER),
                        )
                        Spacer(Modifier.width(10.dp))
                        BigButton("Pegar", { clipboard.getText()?.text?.let { applyCredentials(it, CredentialField.SERVER) } }, Modifier.width(170.dp), fontSize = 16)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TvTextField(
                            "Usuario", username, { username = it }, keyboard,
                            Modifier.weight(1f).credentialInput(CredentialField.USER),
                        )
                        Spacer(Modifier.width(10.dp))
                        BigButton("Pegar", { clipboard.getText()?.text?.let { applyCredentials(it, CredentialField.USER) } }, Modifier.width(170.dp), fontSize = 16)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TvTextField(
                            "Contraseña", password, { password = it }, keyboard,
                            Modifier.weight(1f).credentialInput(CredentialField.PASSWORD),
                            password = !showPassword,
                        )
                        Spacer(Modifier.width(10.dp))
                        BigButton(if (showPassword) "Ocultar" else "Ver", { showPassword = !showPassword }, Modifier.width(120.dp), fontSize = 15)
                        Spacer(Modifier.width(8.dp))
                        BigButton("Pegar", { clipboard.getText()?.text?.let { applyCredentials(it, CredentialField.PASSWORD) } }, Modifier.width(140.dp), fontSize = 16)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BigButton("Pegar bloque de credenciales", {
                            val text = clipboard.getText()?.text
                            if (text.isNullOrBlank()) credentialNotice = "Portapapeles vacío"
                            else applyCredentials(text, CredentialField.SERVER)
                        }, Modifier.width(360.dp), fontSize = 16)
                        if (credentialNotice.isNotBlank()) {
                            Spacer(Modifier.width(14.dp))
                            Text(credentialNotice, color = Oled.Focus, fontSize = 16.sp)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Acepta Ctrl+V, el menú Pegar y arrastrar texto sobre cada casilla. " +
                            "Un bloque completo (URL, usuario y contraseña) se reparte solo en sus campos.",
                        color = Oled.Muted, fontSize = 15.sp,
                    )
                }
                AccountType.M3U_URL -> {
                    TvTextField(
                        "URL del M3U", m3uUrl, { m3uUrl = it }, keyboard,
                        Modifier.fillMaxWidth(0.75f).credentialInput(CredentialField.SERVER),
                    )
                }
                AccountType.M3U_FILE -> {
                    BigButton("Seleccionar archivo M3U del USB", { filePicker.launch(arrayOf("*/*")) }, Modifier.width(560.dp))
                    Text(
                        localPath.ifBlank { "Ningún archivo seleccionado" },
                        color = Oled.Muted, fontSize = 16.sp,
                        modifier = Modifier.padding(top = 10.dp).credentialInput(CredentialField.SERVER),
                    )
                }
                AccountType.STALKER -> {
                    TvTextField(
                        "URL del portal", portalUrl, { portalUrl = it }, keyboard,
                        Modifier.fillMaxWidth(0.75f).credentialInput(CredentialField.SERVER),
                    )
                    Spacer(Modifier.height(10.dp))
                    Row {
                        TvTextField(
                            "MAC", mac, { mac = it }, keyboard,
                            Modifier.weight(1f).credentialInput(CredentialField.USER),
                        )
                        Spacer(Modifier.width(12.dp))
                        TvTextField(
                            "Token", token, { token = it }, keyboard,
                            Modifier.weight(1f).credentialInput(CredentialField.PASSWORD),
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            TvTextField("URL EPG externa (opcional)", epgUrl, { epgUrl = it }, keyboard, Modifier.fillMaxWidth(0.75f))
            Spacer(Modifier.height(10.dp))
            Text("Actualización automática de esta lista", color = Oled.Muted, fontSize = 16.sp)
            Spacer(Modifier.height(6.dp))
            Row {
                listOf("AHORA", "24H", "NUNCA").forEach { interval ->
                    BigButton(
                        interval,
                        { updateInterval = interval },
                        Modifier.width(160.dp),
                        primary = updateInterval == interval,
                        fontSize = 15,
                    )
                    Spacer(Modifier.width(8.dp))
                }
            }
            Text(
                "AHORA = en cada arranque · 24H = una vez al día · NUNCA = solo manual",
                color = Oled.Muted,
                fontSize = 14.sp,
            )
            Spacer(Modifier.height(16.dp))
            Row {
                BigButton("Guardar y cargar", {
                    val complete = when (type) {
                        AccountType.XTREAM -> server.isNotBlank() && username.isNotBlank() && password.isNotBlank()
                        AccountType.M3U_URL -> m3uUrl.isNotBlank()
                        AccountType.M3U_FILE -> localPath.isNotBlank()
                        AccountType.STALKER -> portalUrl.isNotBlank() && mac.isNotBlank()
                    }
                    if (complete) scopeTarget = persist()
                    else container.repository.notify("Faltan datos para guardar la lista")
                }, Modifier.width(230.dp), primary = true)
                Spacer(Modifier.width(12.dp))
                BigButton(if (busy) "Probando…" else "Probar conexión", { if (!busy) runTest() }, Modifier.width(260.dp))
                Spacer(Modifier.width(12.dp))
                // Velocidad del servidor que se está editando/guardando en este formulario.
                BigButton(if (speedBusy) "Midiendo…" else "Probar velocidad", {
                    if (!speedBusy) {
                        speedBusy = true
                        val test = buildTest()
                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                            val result = ProviderSpeedTest.measure(test)
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                speedBusy = false
                                providerSpeed = result
                                container.repository.notify("${result.rating.label} · ${result.detail()}")
                            }
                        }
                    }
                }, Modifier.width(240.dp))
                Spacer(Modifier.width(12.dp))
                BigButton("Nueva", { loadFor(null) }, Modifier.width(160.dp))
            }
            Spacer(Modifier.height(8.dp))
            if (testResult.isNotBlank()) {
                val failed = testResult in setOf("Error de conexión", "Usuario incorrecto", "Servidor no responde")
                Text(testResult, color = if (failed) Oled.Danger else Oled.Focus, fontSize = 18.sp)
                if (failed) {
                    Spacer(Modifier.height(8.dp))
                    BigButton("REINTENTAR", { runTest() }, Modifier.width(220.dp), primary = true)
                }
            }
            providerSpeed?.let { result ->
                Spacer(Modifier.height(6.dp))
                Text(
                    "${result.rating.label} · ${result.detail()}",
                    color = if (result.ok) Oled.Focus else Oled.Danger,
                    fontSize = 15.sp,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row {
                // Abre el selector del dispositivo (SAF): el usuario elige dónde
                // guardar el archivo o qué archivo cargar.
                BigButton("Exportar lista", { exportLauncher.launch("Unique_Iptv_Player_backup.json") }, Modifier.width(220.dp))
                Spacer(Modifier.width(12.dp))
                BigButton("Importar lista", { importLauncher.launch(arrayOf("application/json", "*/*")) }, Modifier.width(220.dp))
                Spacer(Modifier.width(12.dp))
                BigButton("Actualizar todo", {
                    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { container.catalog.refreshAll() }
                }, Modifier.width(240.dp))
            }
            Spacer(Modifier.height(24.dp))
        }
        item { Text("LISTAS GUARDADAS (${playlists.size})", color = Oled.Text, fontSize = 26.sp) }
        items(playlists, key = { it.id }) { playlist ->
            val catalogVersion by container.repository.catalogVersion.collectAsState()
            val counts by androidx.compose.runtime.produceState(initialValue = com.jyan.nebulatv.data.db.CatalogCounts(0,0,0), playlist.id, catalogVersion) {
                value = container.repository.countsForList(playlist.id)
            }
            val expires = playlist.expiresAt?.takeIf { it > 0L }?.let {
                java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.getDefault()).format(java.util.Date(it))
            } ?: "No disponible"
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .tvNeonHover(focusable = false)
                    .background(Oled.Surface, RoundedCornerShape(16.dp))
                    .padding(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${playlist.name}  [${playlist.type}]  ${counts.live} canales · ${counts.movies} películas · ${counts.series} series · Caduca: $expires",
                        color = if (playlist.locked) Oled.Danger else Oled.Text,
                        fontSize = 19.sp,
                        modifier = Modifier.weight(1f),
                    )
                    BigButton(if (playlist.id in activeIds) "ACTIVA" else "ACTIVAR", { container.repository.toggleActive(playlist.id) }, Modifier.width(120.dp), fontSize = 14)
                    Spacer(Modifier.width(6.dp))
                    BigButton("Auto: ${playlist.updateInterval}", { cycleUpdate(playlist) }, Modifier.width(150.dp), fontSize = 14)
                    Spacer(Modifier.width(6.dp))
                    BigButton("Editar", { if (playlist.locked) pinTarget = playlist else loadFor(playlist) }, Modifier.width(110.dp), fontSize = 14)
                    Spacer(Modifier.width(6.dp))
                    BigButton("Actualizar lista", {
                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { container.catalog.reloadFromScratch(playlist) }
                    }, Modifier.width(170.dp), fontSize = 14)
                    Spacer(Modifier.width(6.dp))
                    BigButton("Borrar", { container.repository.deletePlaylist(playlist.id) }, Modifier.width(110.dp), fontSize = 14)
                }
            }
        }
        item {
            Spacer(Modifier.height(20.dp))
            Text("El PIN global (opcional) se configura en Ajustes → Control parental. Nunca se muestra en texto claro.", color = Oled.Muted, fontSize = 15.sp)
            Spacer(Modifier.height(30.dp))
        }
    }
    BigKeyboardDialog(keyboard)
    pinTarget?.let { target ->
        androidx.compose.ui.window.Dialog(onDismissRequest = { pinTarget = null }) {
            Column(Modifier.background(Oled.Surface, RoundedCornerShape(20.dp)).padding(24.dp)) {
                Text("Introduce PIN para desbloquear", color = Oled.Text, fontSize = 22.sp)
                TvTextField("PIN", pinInput, { pinInput = it }, pinKeyboard, Modifier.width(300.dp), password = true)
                Spacer(Modifier.height(12.dp))
                Row {
                    BigButton("Aceptar", {
                        if (com.jyan.nebulatv.util.hashPin(pinInput) == settings.pin) {
                            container.repository.updatePlaylist(target.copy(locked = false))
                            loadFor(target)
                            pinTarget = null
                            pinInput = ""
                        } else container.repository.notify("PIN incorrecto")
                    }, Modifier.width(200.dp), primary = true)
                    Spacer(Modifier.width(10.dp))
                    BigButton("Cancelar", { pinTarget = null }, Modifier.width(200.dp))
                }
            }
        }
        BigKeyboardDialog(pinKeyboard)
    }
    scopeTarget?.let { target ->
        com.jyan.nebulatv.ui.components.CatalogScopeDialog(
            playlists = listOf(target),
            initialPlaylistId = target.id,
            title = "Descargar ${target.name}",
            onDismiss = { scopeTarget = null },
            onConfirm = { playlist, scope ->
                scopeTarget = null
                busy = true
                testResult = "Descargando ${playlist.name}…"
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    container.catalog.refresh(playlist, scope)
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        busy = false
                        testResult = "Carga terminada — abre EN VIVO para ver los canales"
                    }
                }
            },
        )
    }
    pendingAssignment?.let { pending ->
        androidx.compose.ui.window.Dialog(onDismissRequest = { pendingAssignment = null }) {
            Column(
                Modifier
                    .width(560.dp)
                    .background(Oled.Surface, RoundedCornerShape(20.dp))
                    .padding(24.dp),
            ) {
                Text("¿Reemplazar credenciales?", color = Oled.Text, fontSize = 24.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Ya hay una conexión Xtream configurada. Se cambiarán solo los campos indicados; " +
                        "la lista guardada no se modifica hasta que pulses Guardar.",
                    color = Oled.Muted,
                    fontSize = 16.sp,
                )
                Spacer(Modifier.height(8.dp))
                pending.values.forEach { (field, value) ->
                    val shown = if (field == CredentialField.PASSWORD) "•".repeat(value.length.coerceAtMost(12)) else value
                    Text(
                        "${field.name.lowercase().replaceFirstChar { it.uppercase() }}: $shown",
                        color = Oled.Text,
                        fontSize = 16.sp,
                    )
                }
                Spacer(Modifier.height(16.dp))
                Row {
                    BigButton("Reemplazar", {
                        assign(pending)
                        pendingAssignment = null
                    }, Modifier.width(220.dp), primary = true)
                    Spacer(Modifier.width(10.dp))
                    BigButton("Cancelar", { pendingAssignment = null }, Modifier.width(220.dp))
                }
            }
        }
    }
}

@Composable
fun ListTabs(container: AppContainer, modifier: Modifier = Modifier) {
    val playlists by container.repository.playlists.collectAsState()
    val activeIds by container.repository.activeIds.collectAsState()
    val active = playlists.filter { it.id in activeIds }
    if (active.isEmpty()) return
    HorizontalTabs(modifier.fillMaxWidth().height(78.dp).padding(horizontal = 12.dp)) {
        items(active, key = { it.id }) { playlist ->
            Box(
                Modifier
                    .fillMaxHeight()
                    .tvNeonHover(focusable = false, radius = 30.dp)
                    .clickable { container.repository.notify("Lista activa: ${playlist.name}") }
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(playlist.name, color = Oled.Neon, fontSize = 18.sp, maxLines = 1)
            }
        }
    }
}
