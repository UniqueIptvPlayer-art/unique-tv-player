package com.jyan.nebulatv.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jyan.nebulatv.R

/**
 * Icono dorado de UNIQUE TV PLAYER (el mismo que se instala en el dispositivo).
 * Es una imagen, no texto: se ve igual en cualquier idioma.
 */
@Composable
fun BrandLogo(size: Dp, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.logo_unique),
        contentDescription = "UNIQUE TV PLAYER",
        contentScale = ContentScale.Fit,
        modifier = modifier.size(size),
    )
}

/** Tamaño según la altura de pantalla: en pantallas bajas se reduce para no robar sitio al menú. */
@Composable
fun BrandLogoAuto(modifier: Modifier = Modifier) {
    val heightDp = LocalConfiguration.current.screenHeightDp
    val size = when {
        heightDp < 480 -> 52.dp
        heightDp < 600 -> 76.dp
        else -> 92.dp
    }
    BrandLogo(size, modifier)
}
