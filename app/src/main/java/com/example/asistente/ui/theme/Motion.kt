package com.example.asistente.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Tokens de movimiento de la app. Un vocabulario unico de duraciones, curvas y springs para
 * que todas las animaciones se sientan de la misma familia (la del Orbe: suaves, con vida).
 */
object Motion {
    // Duraciones (ms)
    const val RAPIDO = 150     // micro-feedback (press, alpha)
    const val MEDIO = 260      // expandir/colapsar, cambios de contenido
    const val LENTO = 400      // entradas de pantalla
    const val CONTADOR = 600   // ContadorAnimado
    const val DATAVIZ = 900    // sweep de donut/anillo/sparkline

    // Easings (estilo M3 "emphasized")
    val EasingSalida = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)   // decelerate: entradas
    val EasingEntrada = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)  // accelerate: salidas

    // Springs
    val SpringPress = spring<Float>(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow)
    val SpringSuave = spring<Float>(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow)
    val SpringRebote = spring<Float>(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow)

    // Stagger de listas
    const val STAGGER_MS = 40  // delay por indice
    const val STAGGER_MAX = 6  // se capea: index.coerceAtMost(STAGGER_MAX) * STAGGER_MS
}

/**
 * Press-scale: encoge la vista levemente mientras esta presionada, con un spring suave.
 * Le da tactilidad a cards y botones sin ripple ruidoso. El clickable() sigue yendo aparte.
 */
fun Modifier.presionable(escala: Float = 0.98f, interactionSource: MutableInteractionSource? = null): Modifier =
    composed {
        val source = interactionSource ?: remember { MutableInteractionSource() }
        val presionado by source.collectIsPressedAsState()
        val scale = remember { Animatable(1f) }
        LaunchedEffect(presionado) {
            scale.animateTo(if (presionado) escala else 1f, Motion.SpringPress)
        }
        this.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }
    }

/**
 * Aparicion escalonada de un item de lista: entra con fade + un pequeño empuje desde abajo,
 * con delay proporcional al indice (capeado). Solo la primera composicion (no re-anima al
 * scrollear porque el estado del Animatable persiste con remember).
 */
fun Modifier.aparicion(index: Int): Modifier = composed {
    val progreso = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        val delay = (index.coerceAtMost(Motion.STAGGER_MAX) * Motion.STAGGER_MS)
        progreso.animateTo(
            1f,
            tween(durationMillis = Motion.LENTO, delayMillis = delay, easing = Motion.EasingSalida)
        )
    }
    this.graphicsLayer {
        alpha = progreso.value
        translationY = (1f - progreso.value) * 24f  // ~12dp de empuje (en px aprox a densidad media)
    }
}
