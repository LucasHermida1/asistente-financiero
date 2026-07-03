package com.example.asistente.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.asistente.ui.theme.Motion
import com.example.asistente.ui.theme.Onyx
import com.example.asistente.ui.theme.Oro
import com.example.asistente.ui.theme.OroClaro
import com.example.asistente.ui.theme.Plata

data class ItemNav(val etiqueta: String, val icono: ImageVector)

/**
 * Barra de navegacion on-brand. Reemplaza la NavigationBar generica de M3: fondo onyx con
 * hairline superior, indicador dorado animado bajo el item activo, icono que crece con rebote,
 * y el item 0 (Home) usa el mini-orbe como marca en vez de un icono plano.
 */
@Composable
fun BarraNavegacionAsistente(
    items: List<ItemNav>,
    seleccionado: Int,
    onSeleccion: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptico = rememberHaptico()
    Surface(color = Onyx, modifier = modifier) {
        Column(Modifier.fillMaxWidth()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color.White.copy(alpha = 0.06f))
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(64.dp)
                    .selectableGroup(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { i, item ->
                    val activo = i == seleccionado
                    val escala by animateFloatAsState(
                        targetValue = if (activo) 1.12f else 1f,
                        animationSpec = Motion.SpringRebote,
                        label = "navscale"
                    )
                    val interaction = remember { MutableInteractionSource() }
                    Column(
                        Modifier
                            .weight(1f)
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                role = Role.Tab,
                                onClickLabel = item.etiqueta
                            ) {
                                if (!activo) haptico.tick()
                                onSeleccion(i)
                            }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (i == 0) {
                                MiniOrbe(tamano = 24.dp, activo = activo, modifier = Modifier.scale(escala))
                            } else {
                                Icon(
                                    item.icono,
                                    contentDescription = item.etiqueta,
                                    tint = if (activo) Oro else Plata.copy(alpha = 0.7f),
                                    modifier = Modifier
                                        .size(24.dp)
                                        .scale(escala)
                                )
                            }
                        }
                        Text(
                            item.etiqueta,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (activo) OroClaro else Plata.copy(alpha = 0.7f),
                            maxLines = 1
                        )
                        AnimatedVisibility(
                            visible = activo,
                            enter = fadeIn() + expandHorizontally(expandFrom = Alignment.CenterHorizontally),
                            exit = fadeOut() + shrinkHorizontally(shrinkTowards = Alignment.CenterHorizontally)
                        ) {
                            Box(
                                Modifier
                                    .size(width = 18.dp, height = 3.dp)
                                    .clip(RoundedCornerShape(1.5.dp))
                                    .background(Oro)
                            )
                        }
                    }
                }
            }
        }
    }
}
