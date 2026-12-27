package com.jyan.nebulatv.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Paleta NEBULA TV: guía de cable original, fondo oscuro y foco azul. */
object Oled {
    val Black = Color(0xFF000000)
    val Background = Color(0xFF0E1013)
    val Card = Color(0xFF1C2027)
    val Surface = Card
    val SurfaceLight = Color(0xFF262C35)
    val Focus = Color(0xFF2E7DFF)
    val Neon = Focus
    val Violet = Color(0xFF7C6BFF)
    val Text = Color(0xFFFFFFFF)
    val White = Text
    val Muted = Color(0xFFA0A5AD)
    val Danger = Color(0xFFFF5470)
    val Glass = Color(0x14FFFFFF)
    /** Elemento seleccionado: gris medio con borde suave. El relleno blanco deslumbraba en TV. */
    val SelectFill = Color(0xFF454D5C)
    val SelectFillEnd = Color(0xFF3A4150)
    val SelectBorder = Color(0xFFAEB7C6)
    val Purple = Color(0xFF172033)
    val Indigo = Color(0xFF141A22)
    val Night = Background
    val Deep = Color(0xFF0A0C0F)
    val BackgroundBrush = Brush.linearGradient(listOf(Background, Deep, Indigo))
}

private val scheme = darkColorScheme(
    primary = Oled.Focus,
    secondary = Oled.Violet,
    background = Oled.Background,
    surface = Oled.Card,
    onPrimary = Oled.White,
    onBackground = Oled.Text,
    onSurface = Oled.Text,
    error = Oled.Danger,
)

private fun style(size: Int, weight: FontWeight = FontWeight.Normal, color: Color = Oled.Text) = TextStyle(
    fontFamily = FontFamily.Default,
    fontSize = size.sp,
    fontWeight = weight,
    color = color,
)

private val tvTypography = Typography(
    displayLarge = style(40, FontWeight.Bold),
    headlineLarge = style(30, FontWeight.Bold),
    headlineMedium = style(24, FontWeight.Bold),
    titleLarge = style(20, FontWeight.SemiBold),
    bodyLarge = style(18),
    bodyMedium = style(15, color = Oled.Muted),
    labelLarge = style(16, FontWeight.Medium),
)

val CardShape = RoundedCornerShape(14.dp)
val PillShape = RoundedCornerShape(40.dp)

@Composable
fun NebulaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = tvTypography, content = content)
}
