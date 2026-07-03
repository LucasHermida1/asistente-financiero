package com.example.asistente.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import com.example.asistente.data.Dinero
import com.example.asistente.data.Moneda
import com.example.asistente.ui.theme.Marfil
import com.example.asistente.ui.theme.Motion
import com.example.asistente.ui.theme.tabular

/**
 * Monto que anima suavemente al cambiar (estilo "odometro"), interpolando en Long para no
 * perder precision. El Float solo escala la DIFERENCIA entre el valor anterior y el nuevo, asi
 * que nunca hay drift de centavos. Con cifras tabulares el ancho no baila.
 */
@Composable
fun ContadorAnimado(
    centavos: Long,
    moneda: Moneda,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleMedium.tabular,
    color: Color = Marfil
) {
    var anterior by remember { mutableStateOf(centavos) }
    val progreso = remember { Animatable(1f) }
    LaunchedEffect(centavos) {
        if (centavos != anterior) {
            progreso.snapTo(0f)
            progreso.animateTo(1f, tween(Motion.CONTADOR, easing = Motion.EasingSalida))
            anterior = centavos
        }
    }
    val mostrado = anterior + ((centavos - anterior) * progreso.value).toLong()
    Text(Dinero.formatear(mostrado, moneda), style = style, color = color, modifier = modifier)
}
