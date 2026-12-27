package com.jyan.nebulatv.ui.screens

import android.content.Context
import android.view.LayoutInflater
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.jyan.nebulatv.AppContainer
import com.jyan.nebulatv.data.model.Channel
import com.jyan.nebulatv.ui.AppNav
import com.jyan.nebulatv.ui.components.BigButton
import com.jyan.nebulatv.ui.mouse.tvNeonHover
import com.jyan.nebulatv.ui.theme.Oled

@Composable
fun MultiViewScreen(nav: AppNav, container: AppContainer) {
    val context = LocalContext.current
    var count by remember { mutableStateOf(2) }
    var selected by remember { mutableStateOf(0) }
    val catalogVersion by container.repository.catalogVersion.collectAsState()
    val channels by produceState(emptyList<Channel>(), catalogVersion, count) {
        value = container.repository.previewChannels(count)
    }
    val players = remember(count) { List(count) { ExoPlayer.Builder(context).build() } }

    DisposableEffect(players) {
        onDispose { players.forEach { it.release() } }
    }
    LaunchedEffect(players, channels) {
        players.forEachIndexed { index, player ->
            val channel = channels.getOrNull(index)
            if (channel == null) {
                player.stop()
                return@forEachIndexed
            }
            player.setMediaItem(MediaItem.fromUri(channel.streamUrl))
            player.prepare()
            player.playWhenReady = true
            player.volume = if (index == selected) 1f else 0f
        }
    }

    Column(Modifier.fillMaxSize().background(Oled.Black).padding(16.dp)) {
        Row {
            Text("MULTI-PANTALLA", color = Oled.Text, fontSize = 30.sp, modifier = Modifier.weight(1f))
            BigButton("2 canales", { count = 2; selected = 0 }, Modifier.width(200.dp), primary = count == 2)
            Spacer(Modifier.width(8.dp))
            BigButton("4 canales", { count = 4; selected = 0 }, Modifier.width(200.dp), primary = count == 4)
            Spacer(Modifier.width(8.dp))
            BigButton("Salir", { nav.back() }, Modifier.width(160.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text("Click en un cuadrante para activar su audio", color = Oled.Muted, fontSize = 17.sp)
        Spacer(Modifier.height(10.dp))
        if (channels.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No hay canales disponibles", color = Oled.Muted, fontSize = 22.sp)
            }
        } else {
            Column(Modifier.weight(1f)) {
                for (row in 0 until if (count == 4) 2 else 1) {
                    Row(Modifier.weight(1f)) {
                        for (col in 0 until 2) {
                            val index = row * 2 + col
                            if (index >= count) break
                            Box(
                                Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .padding(4.dp)
                                    .tvNeonHover(focusable = false)
                                    .background(if (index == selected) Oled.Indigo else Oled.Surface)
                                    .clickable {
                                        selected = index
                                        players.forEachIndexed { i, p -> p.volume = if (i == index) 1f else 0f }
                                    },
                            ) {
                                AndroidView(
                                    factory = { ctx: Context ->
                                        PlayerView(ctx).apply {
                                            player = players[index]
                                            useController = false
                                            setResizeMode(androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT)
                                            layoutParams = FrameLayout.LayoutParams(
                                                FrameLayout.LayoutParams.MATCH_PARENT,
                                                FrameLayout.LayoutParams.MATCH_PARENT,
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Text(
                                    channels[index].name,
                                    color = if (index == selected) Oled.Neon else Oled.Text,
                                    fontSize = 16.sp,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .background(Oled.Black.copy(alpha = 0.65f))
                                        .padding(8.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
