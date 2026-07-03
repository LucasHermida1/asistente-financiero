package com.example.asistente.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.asistente.ui.theme.CarbonAlto
import com.example.asistente.ui.theme.Formas

/**
 * Barrido "shimmer" para placeholders de carga: una banda clara que recorre la superficie.
 * Se aplica sobre un fondo ya pintado (dibuja encima con SrcAtop, respetando el clip).
 */
fun Modifier.shimmer(): Modifier = composed {
    val trans = rememberInfiniteTransition(label = "shimmer")
    val x by trans.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
        label = "x"
    )
    drawWithContent {
        drawContent()
        val ancho = size.width
        val despl = ancho * (x * 2f - 0.5f)
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.03f),
                    Color.White.copy(alpha = 0.09f),
                    Color.White.copy(alpha = 0.03f)
                ),
                start = Offset(despl, 0f),
                end = Offset(despl + ancho * 0.6f, size.height)
            ),
            blendMode = androidx.compose.ui.graphics.BlendMode.SrcAtop
        )
    }
}

/** Caja placeholder para listas mientras carga el primer flow. */
@Composable
fun SkeletonFila(alto: Dp = 56.dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(alto)
            .clip(Formas.fila)
            .background(CarbonAlto.copy(alpha = 0.5f))
            .shimmer()
    )
}
