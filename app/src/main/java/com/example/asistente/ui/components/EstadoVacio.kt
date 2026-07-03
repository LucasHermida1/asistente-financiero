package com.example.asistente.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.asistente.ui.theme.Marfil
import com.example.asistente.ui.theme.OroProfundo
import com.example.asistente.ui.theme.Plata

/**
 * Estado vacio con caracter: el mini-orbe apagado como sello de marca, un titulo, un mensaje y
 * un CTA opcional. Reemplaza los "Todavia no..." de texto plano.
 */
@Composable
fun EstadoVacio(
    icono: ImageVector,
    titulo: String,
    mensaje: String,
    modifier: Modifier = Modifier,
    ctaTexto: String? = null,
    onCta: (() -> Unit)? = null
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            MiniOrbe(tamano = 64.dp, activo = false, modifier = Modifier.alpha(0.45f))
            Icon(icono, contentDescription = null, tint = OroProfundo, modifier = Modifier.size(26.dp))
        }
        Text(titulo, style = MaterialTheme.typography.titleMedium, color = Marfil, textAlign = TextAlign.Center)
        Text(mensaje, style = MaterialTheme.typography.bodyMedium, color = Plata, textAlign = TextAlign.Center)
        if (ctaTexto != null && onCta != null) {
            FilledTonalButton(onClick = onCta) { Text(ctaTexto) }
        }
    }
}
