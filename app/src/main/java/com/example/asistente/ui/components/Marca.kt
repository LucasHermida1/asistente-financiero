package com.example.asistente.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.asistente.ui.theme.Bronce
import com.example.asistente.ui.theme.BronceOscuro
import com.example.asistente.ui.theme.Motion
import com.example.asistente.ui.theme.NegroBrillo
import com.example.asistente.ui.theme.Onyx
import com.example.asistente.ui.theme.Oro
import com.example.asistente.ui.theme.OroClaro
import com.example.asistente.ui.theme.presionable

/**
 * Mini-orbe: la esfera dorada del Orbe grande, como marca estatica reutilizable (avatar del
 * chat, icono de Home en la nav, adorno de los estados vacios). Reutiliza EXACTAMENTE los stops
 * del relleno del Orbe (AsistenteScreen), con la luz descentrada arriba-izquierda y el brillo
 * especular. Si [activo], respira suavemente; si no, queda estatico y un poco mas apagado.
 */
@Composable
fun MiniOrbe(tamano: Dp, activo: Boolean = false, modifier: Modifier = Modifier) {
    val trans = rememberInfiniteTransition(label = "miniorbe")
    val respira by trans.animateFloat(
        initialValue = 1f,
        targetValue = if (activo) 1.045f else 1f,
        animationSpec = infiniteRepeatable(tween(2600), RepeatMode.Reverse),
        label = "respira"
    )
    Canvas(modifier.size(tamano)) {
        val escala = if (activo) respira else 1f
        val r = (size.minDimension / 2f) * 0.94f * escala
        val c = center
        val luz = Offset(c.x - r * 0.34f, c.y - r * 0.4f)
        val alfa = if (activo) 1f else 0.82f

        // Halo tenue.
        drawCircle(
            brush = Brush.radialGradient(
                0f to Oro.copy(alpha = 0.16f * alfa),
                1f to Color.Transparent,
                center = c, radius = r * 1.5f
            ),
            radius = r * 1.5f, center = c
        )
        // Relleno 3D (mismos stops que el Orbe grande).
        val circulo = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c.x - r, c.y - r, c.x + r, c.y + r)) }
        drawPath(
            circulo,
            brush = Brush.radialGradient(
                0.0f to OroClaro.copy(alpha = alfa),
                0.28f to Oro.copy(alpha = alfa),
                0.60f to Bronce,
                0.86f to BronceOscuro,
                1.0f to NegroBrillo,
                center = luz, radius = r * 1.6f
            )
        )
        clipPath(circulo) {
            // Oclusion del borde -> curvatura.
            drawCircle(
                brush = Brush.radialGradient(
                    0.55f to Color.Transparent,
                    1.0f to Onyx.copy(alpha = 0.55f),
                    center = c, radius = r * 1.04f
                ),
                radius = r * 1.04f, center = c
            )
            // Brillo especular.
            drawCircle(
                brush = Brush.radialGradient(
                    0f to Color.White.copy(alpha = 0.50f * alfa),
                    0.55f to Color.White.copy(alpha = 0.06f),
                    1f to Color.Transparent,
                    center = luz, radius = r * 0.6f
                ),
                radius = r * 0.6f, center = luz
            )
        }
    }
}

/**
 * FAB de marca: la misma "moneda" del boton de microfono (degrade glossy + aro dorado). Reemplaza
 * el FAB purpura por defecto de M3 por algo on-brand. Con press-scale.
 */
@Composable
fun FabAsistente(
    icono: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tamano: Dp = 56.dp
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(tamano)
            .shadow(8.dp, CircleShape)
            .presionable(0.94f, interaction)
            .background(GradienteMarca, CircleShape)
            .border(1.5.dp, Oro, CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = ripple(bounded = false, color = Oro),
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(icono, contentDescription = contentDescription, tint = Oro, modifier = Modifier.size(tamano * 0.42f))
    }
}
