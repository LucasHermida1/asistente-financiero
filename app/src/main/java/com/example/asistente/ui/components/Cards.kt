package com.example.asistente.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.asistente.ui.theme.Carbon
import com.example.asistente.ui.theme.CarbonAlto
import com.example.asistente.ui.theme.Dimens
import com.example.asistente.ui.theme.Formas
import com.example.asistente.ui.theme.Oro
import com.example.asistente.ui.theme.presionable

/**
 * Jerarquia de superficies. Antes TODA la app usaba una sola card gris; ahora hay tres niveles
 * para dar profundidad y guiar la vista: HERO (la estrella de la pantalla), STANDARD (bloques
 * normales) y SUTIL (filas e items secundarios).
 */

/** HERO: gradiente + glow dorado radial arriba-izquierda + borde pulido fuerte. Maximo una por pantalla. */
@Composable
fun CardHero(
    modifier: Modifier = Modifier,
    glow: Color = Oro,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(Formas.hero)
            .background(GradienteHero)
            .bordePulido(Formas.hero, alphaTop = 0.22f)
    ) {
        // Glow dorado descentrado que le da vida al hero.
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.radialGradient(
                        0f to glow.copy(alpha = 0.10f),
                        1f to Color.Transparent,
                        center = Offset(140f, 0f),
                        radius = 620f
                    )
                )
        )
        Column(Modifier.padding(Dimens.heroPadding), content = content)
    }
}

/** ESTANDAR: Carbon plano + borde pulido default. Si [onClick] != null: clickable + press-scale. */
@Composable
fun CardStandard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val base = modifier
        .fillMaxWidth()
        .then(if (onClick != null) Modifier.presionable(0.98f, interaction) else Modifier)
        .clip(Formas.card)
        .background(Carbon)
        .bordePulido(Formas.card)
        .then(
            if (onClick != null) Modifier.clickable(
                interactionSource = interaction,
                indication = ripple(),
                role = Role.Button,
                onClick = onClick
            ) else Modifier
        )
    Column(base.padding(Dimens.cardPadding), content = content)
}

/** SUTIL: para filas e items secundarios. CarbonAlto tenue, borde blanco muy leve. */
@Composable
fun CardSutil(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val base = modifier
        .fillMaxWidth()
        .then(if (onClick != null) Modifier.presionable(0.98f, interaction) else Modifier)
        .clip(Formas.fila)
        .background(CarbonAlto.copy(alpha = 0.45f))
        .border(1.dp, Color.White.copy(alpha = 0.06f), Formas.fila)
        .then(
            if (onClick != null) Modifier.clickable(
                interactionSource = interaction,
                indication = ripple(),
                role = Role.Button,
                onClick = onClick
            ) else Modifier
        )
    Column(base.padding(Dimens.filaPadding), content = content)
}
