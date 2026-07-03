package com.example.asistente.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.asistente.ui.theme.NeutroContainer
import com.example.asistente.ui.theme.NeutroOn
import com.example.asistente.ui.theme.Oro
import com.example.asistente.ui.theme.OroContainer
import com.example.asistente.ui.theme.OroOn
import com.example.asistente.ui.theme.RojoContainer
import com.example.asistente.ui.theme.RojoOn
import com.example.asistente.ui.theme.VerdeContainer
import com.example.asistente.ui.theme.VerdeOn

/** Tono semantico del chip: ORO (destacado/estimado), VERDE (ok/pagado), ROJO (vencido), NEUTRO. */
enum class TonoChip { ORO, VERDE, ROJO, NEUTRO }

/**
 * Chip de estado unificado (pill). Reemplaza los tags grises planos de Vencimientos y los
 * estados sueltos de Tarjetas. Un solo estilo, cuatro tonos tonales.
 */
@Composable
fun ChipEstado(texto: String, tono: TonoChip, modifier: Modifier = Modifier) {
    val (fondo, frente, borde) = when (tono) {
        TonoChip.ORO -> Triple(OroContainer, OroOn, Oro.copy(alpha = 0.35f))
        TonoChip.VERDE -> Triple(VerdeContainer, VerdeOn, Color.Transparent)
        TonoChip.ROJO -> Triple(RojoContainer, RojoOn, Color.Transparent)
        TonoChip.NEUTRO -> Triple(NeutroContainer, NeutroOn, Color.White.copy(alpha = 0.07f))
    }
    androidx.compose.foundation.layout.Box(
        modifier
            .background(fondo, CircleShape)
            .border(1.dp, borde, CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(texto, style = MaterialTheme.typography.labelSmall, color = frente, maxLines = 1)
    }
}
