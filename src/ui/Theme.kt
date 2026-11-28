package com.dingoiptv.tv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme
import com.dingoiptv.tv.R

/** Paleta "Desierto" de Dingo IPTV (ver brand/dingo/LEEME.md). */
object Desierto {
    val Fondo = Color(0xFF1E120A)
    val Superficie = Color(0xFF2A190F)
    val Cafe = Color(0xFF3B2416)
    val Elevado = Color(0xFF4A2E1C)
    val Ocre = Color(0xFFE8833A)
    val OcreOscuro = Color(0xFFC4621F)
    val Arena = Color(0xFFF6E7D2)
    val ArenaApagada = Color(0xFFCDB49A)
    val Dorado = Color(0xFFE6BE7E)
    val Arcilla = Color(0xFFE39C86)
    val Error = Color(0xFFF2A488)
}

private val Poppins = FontFamily(Font(R.font.poppins_semibold, FontWeight.SemiBold))

/** Tipografía pensada para leerse a 3 metros: nada por debajo de 16 sp. */
private val DingoTypography = Typography(
    displaySmall = TextStyle(fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 34.sp),
    headlineMedium = TextStyle(fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 30.sp),
    titleLarge = TextStyle(fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 24.sp),
    titleMedium = TextStyle(fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
    bodyLarge = TextStyle(fontSize = 20.sp),
    bodyMedium = TextStyle(fontSize = 18.sp),
    labelLarge = TextStyle(fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 18.sp),
)

@Composable
fun DingoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Desierto.Ocre,
            onPrimary = Desierto.Fondo,
            background = Desierto.Fondo,
            onBackground = Desierto.Arena,
            surface = Desierto.Superficie,
            onSurface = Desierto.Arena,
            surfaceVariant = Desierto.Cafe,
            onSurfaceVariant = Desierto.ArenaApagada,
            error = Desierto.Error,
        ),
        typography = DingoTypography,
    ) {
        // En TV el texto fuera de un Surface sale negro por defecto: aquí se fija el color de la marca.
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.tv.material3.LocalContentColor provides Desierto.Arena,
            content = content,
        )
    }
}

val CardShape = RoundedCornerShape(14.dp)

/** Foco siempre visible: borde ocre y un poco de escala. */
@Composable
fun dingoCardColors() = CardDefaults.colors(
    containerColor = Desierto.Cafe,
    contentColor = Desierto.Arena,
    focusedContainerColor = Desierto.Elevado,
    focusedContentColor = Desierto.Arena,
    pressedContainerColor = Desierto.OcreOscuro,
)

@Composable
fun dingoCardBorder() = CardDefaults.border(
    focusedBorder = Border(BorderStroke(3.dp, Desierto.Ocre), shape = CardShape),
)

@Composable
fun primaryButtonColors() = ButtonDefaults.colors(
    containerColor = Desierto.Ocre,
    contentColor = Desierto.Fondo,
    focusedContainerColor = Desierto.Arena,
    focusedContentColor = Desierto.Fondo,
    pressedContainerColor = Desierto.OcreOscuro,
    disabledContainerColor = Desierto.Cafe,
    disabledContentColor = Desierto.ArenaApagada,
)

@Composable
fun quietButtonColors() = ButtonDefaults.colors(
    containerColor = Desierto.Cafe,
    contentColor = Desierto.Arena,
    focusedContainerColor = Desierto.Arena,
    focusedContentColor = Desierto.Fondo,
    pressedContainerColor = Desierto.OcreOscuro,
)
