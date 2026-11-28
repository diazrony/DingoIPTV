package com.dingoiptv.tv.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/*
 * Botones y tarjetas propios: responden al toque (celular) y al control remoto (TV) con el mismo
 * código. Los de androidx.tv solo atienden al foco del control remoto y no al dedo.
 */

/** Pantalla pequeña: un celular, en vertical o acostado. TV y tablet usan el diseño amplio. */
@Composable
fun isCompact(): Boolean {
    val configuration = LocalConfiguration.current
    return configuration.screenWidthDp < 600 || configuration.screenHeightDp < 480
}

class DingoColors(
    val container: Color,
    val content: Color,
    val focusedContainer: Color = container,
    val focusedContent: Color = content,
    val pressedContainer: Color = focusedContainer,
    val disabledContainer: Color = container,
    val disabledContent: Color = content,
)

class Border(val width: Dp, val color: Color)

/** Mismos nombres que los de TV para que las pantallas no cambien. */
object CardDefaults {
    fun shape(shape: Shape) = shape
    fun scale(focusedScale: Float) = focusedScale
    fun colors(
        containerColor: Color,
        contentColor: Color = Desierto.Arena,
        focusedContainerColor: Color = containerColor,
        focusedContentColor: Color = contentColor,
        pressedContainerColor: Color = focusedContainerColor,
    ) = DingoColors(containerColor, contentColor, focusedContainerColor, focusedContentColor, pressedContainerColor)
}

@Composable
private fun ContentColors(color: Color, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        androidx.tv.material3.LocalContentColor provides color,
        androidx.compose.material3.LocalContentColor provides color,
        content = content,
    )
}

@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: DingoColors = quietButtonColors(),
    content: @Composable RowScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val pressed by source.collectIsPressedAsState()
    val container = when {
        !enabled -> colors.disabledContainer
        pressed -> colors.pressedContainer
        focused -> colors.focusedContainer
        else -> colors.container
    }
    val text = when {
        !enabled -> colors.disabledContent
        focused || pressed -> colors.focusedContent
        else -> colors.content
    }
    Surface(
        onClick = onClick, enabled = enabled, interactionSource = source,
        shape = RoundedCornerShape(50), color = container, contentColor = text,
        border = if (focused) BorderStroke(3.dp, Desierto.Ocre) else null,
        modifier = modifier.defaultMinSize(minHeight = 48.dp),
    ) {
        ContentColors(text) {
            Row(
                Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}

@Composable
fun Card(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = CardShape,
    colors: DingoColors = dingoCardColors(),
    border: Border? = dingoCardBorder(),
    scale: Float = 1f,
    content: @Composable ColumnScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val pressed by source.collectIsPressedAsState()
    val size by animateFloatAsState(if (focused) scale else 1f, label = "escala")
    val container = when {
        pressed -> colors.pressedContainer
        focused -> colors.focusedContainer
        else -> colors.container
    }
    Surface(
        onClick = onClick, interactionSource = source, shape = shape, color = container, contentColor = colors.content,
        border = if (focused && border != null) BorderStroke(border.width, border.color) else null,
        modifier = modifier.scale(size),
    ) {
        ContentColors(if (focused) colors.focusedContent else colors.content) {
            Column(content = content)
        }
    }
}

/** Botón redondo con un icono: 48 dp, cómodo para el dedo y con foco visible para el control remoto. */
@Composable
fun IconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    colors: DingoColors = quietButtonColors(),
    active: Boolean = false,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val pressed by source.collectIsPressedAsState()
    val container = when {
        pressed -> colors.pressedContainer
        focused -> colors.focusedContainer
        else -> colors.container
    }
    val tint = if (focused || pressed) colors.focusedContent else if (active) Desierto.Ocre else colors.content
    Surface(
        onClick = onClick, interactionSource = source, shape = androidx.compose.foundation.shape.CircleShape,
        color = container, contentColor = tint,
        border = if (focused) BorderStroke(3.dp, Desierto.Ocre) else null,
        modifier = modifier.androidx_semantics(description).defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
    ) {
        androidx.compose.foundation.layout.Box(Modifier.padding(12.dp), contentAlignment = Alignment.Center) {
            Glyph(icon, tint = tint)
        }
    }
}

private fun Modifier.androidx_semantics(description: String): Modifier =
    this.then(Modifier.semantics { contentDescription = description })
