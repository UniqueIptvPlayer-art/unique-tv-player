package com.jyan.nebulatv.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.jyan.nebulatv.AppContainer
import com.jyan.nebulatv.data.model.Profile
import com.jyan.nebulatv.ui.AppNav
import com.jyan.nebulatv.ui.components.BigButton
import com.jyan.nebulatv.ui.components.BigKeyboardDialog
import com.jyan.nebulatv.ui.components.TvTextField
import com.jyan.nebulatv.ui.components.rememberKeyboard
import com.jyan.nebulatv.ui.mouse.tvNeonHover
import com.jyan.nebulatv.ui.theme.Oled
import com.jyan.nebulatv.util.hashPin
import java.util.UUID

@Composable
fun ProfilesScreen(nav: AppNav, container: AppContainer) {
    val profiles by container.repository.profiles.collectAsState()
    val settings by container.settings.flow.collectAsState()
    val keyboard = rememberKeyboard()
    var newName by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var kids by remember { mutableStateOf(false) }
    var pinTarget by remember { mutableStateOf<Profile?>(null) }
    var pinInput by remember { mutableStateOf("") }
    val pinKeyboard = rememberKeyboard()

    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text("PERFILES Y CONTROL PARENTAL", color = Oled.Text, fontSize = 34.sp)
        Text("Cada perfil tiene sus propios favoritos y PIN", color = Oled.Muted, fontSize = 17.sp)
        Spacer(Modifier.height(16.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(profiles, key = { it.id }) { profile ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .tvNeonHover()
                        .background(Oled.Surface, RoundedCornerShape(16.dp))
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(profile.name, color = if (profile.id == settings.activeProfileId) Oled.Neon else Oled.Text, fontSize = 21.sp)
                        Text(
                            "${if (profile.kids) "Infantil · " else ""}${profile.favorites.size} favoritos · ${profile.blockedCategories.size} categorías bloqueadas · ${if (profile.pin.isBlank()) "sin PIN" else "con PIN"}",
                            color = Oled.Muted, fontSize = 15.sp,
                        )
                    }
                    BigButton("Usar", {
                        if (profile.pin.isBlank()) {
                            container.repository.setActiveProfile(profile.id)
                            container.repository.notify("Perfil activo: ${profile.name}")
                        } else pinTarget = profile
                    }, Modifier.width(150.dp), primary = profile.id == settings.activeProfileId)
                    Spacer(Modifier.width(8.dp))
                    BigButton("Bloquear cat.", {
                        container.repository.updateProfile(
                            profile.copy(blockedCategories = if (profile.blockedCategories.isEmpty()) listOf("Adultos", "XXX", "18+") else emptyList())
                        )
                    }, Modifier.width(210.dp))
                }
                Spacer(Modifier.height(10.dp))
            }
            item {
                Spacer(Modifier.height(20.dp))
                Text("NUEVO PERFIL", color = Oled.Neon, fontSize = 22.sp)
                TvTextField("Nombre", newName, { newName = it }, keyboard, Modifier.width(420.dp))
                Spacer(Modifier.height(8.dp))
                TvTextField("PIN (4 dígitos, opcional)", newPin, { newPin = it }, keyboard, Modifier.width(420.dp), password = true)
                Spacer(Modifier.height(8.dp))
                BigButton(if (kids) "Perfil infantil: SÍ" else "Perfil infantil: NO", { kids = !kids }, Modifier.width(340.dp), primary = kids)
                Spacer(Modifier.height(8.dp))
                BigButton("Crear perfil", {
                    if (newName.isNotBlank()) {
                        container.repository.updateProfile(
                            Profile(
                                id = UUID.randomUUID().toString(),
                                name = newName,
                                pin = hashPin(newPin),
                                kids = kids,
                                blockedCategories = if (kids) listOf("Adultos", "XXX", "18+") else emptyList(),
                            )
                        )
                        newName = ""
                        newPin = ""
                        kids = false
                    }
                }, Modifier.width(260.dp), primary = true)
                Spacer(Modifier.height(20.dp))
            }
        }
    }
    BigKeyboardDialog(keyboard)
    pinTarget?.let { target ->
        Dialog(onDismissRequest = { pinTarget = null }) {
            Column(Modifier.background(Oled.Surface, RoundedCornerShape(20.dp)).padding(24.dp)) {
                Text("PIN de ${target.name}", color = Oled.Text, fontSize = 22.sp)
                TvTextField("PIN", pinInput, { pinInput = it }, pinKeyboard, Modifier.width(320.dp), password = true)
                Spacer(Modifier.height(12.dp))
                Row {
                    BigButton("Entrar", {
                        if (hashPin(pinInput) == target.pin) {
                            container.repository.setActiveProfile(target.id)
                            pinTarget = null
                            pinInput = ""
                        } else container.repository.notify("PIN incorrecto")
                    }, Modifier.width(180.dp), primary = true)
                    Spacer(Modifier.width(8.dp))
                    BigButton("Cancelar", { pinTarget = null }, Modifier.width(180.dp))
                }
            }
        }
        BigKeyboardDialog(pinKeyboard)
    }
}
