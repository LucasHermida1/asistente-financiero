package com.example.asistente.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import com.example.asistente.ui.theme.CarbonAlto
import com.example.asistente.ui.theme.Marfil
import com.example.asistente.ui.theme.NegroBrillo
import com.example.asistente.ui.theme.Onyx
import com.example.asistente.ui.theme.Oro
import com.example.asistente.ui.theme.OroClaro
import com.example.asistente.ui.theme.Plata

/** Degradé glossy negro (brillo arriba-izquierda -> negro): da relieve al logo y al mic. */
val GradienteMarca: Brush
    get() = Brush.linearGradient(listOf(NegroBrillo, Onyx))

/** Degradé del hero del dashboard: negro con un realce arriba, para dar profundidad. */
val GradienteHero: Brush
    get() = Brush.verticalGradient(listOf(Color(0xFF24242C), Onyx))

/**
 * Borde "pulido": una hairline con degradé (más clara arriba, casi nula abajo).
 * Simula el filo iluminado de una terminación lustrosa. Aplícalo a tarjetas.
 */
fun Modifier.bordePulido(
    shape: Shape,
    color: Color = Color.White,
    alphaTop: Float = 0.16f,
    alphaBottom: Float = 0.04f
): Modifier = this.border(
    width = 1.dp,
    brush = Brush.verticalGradient(listOf(color.copy(alpha = alphaTop), color.copy(alpha = alphaBottom))),
    shape = shape
)

/**
 * Marca/logo de Asistente: disco negro lustroso con aro dorado. El ÍCONO de adentro es
 * configurable, así la barra de arriba puede mostrar el ícono de la sección donde estás
 * (acompaña la navegación) manteniendo la misma "moneda" dorada.
 */
@Composable
fun MarcaAsistente(modifier: Modifier = Modifier, tamano: Dp = 44.dp, icono: ImageVector = Icons.Rounded.GraphicEq) {
    Box(
        modifier = modifier
            .size(tamano)
            .background(GradienteMarca, CircleShape)
            .border(1.dp, Oro, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icono,
            contentDescription = null,
            tint = Oro,
            modifier = Modifier.size(tamano * 0.5f)
        )
    }
}

/**
 * Encabezado de pantalla consistente: título en serif + un acento dorado debajo, y un
 * subtítulo opcional. Reemplaza los Text sueltos para que todas las pantallas arranquen igual.
 */
@Composable
fun EncabezadoPantalla(titulo: String, subtitulo: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.padding(bottom = 6.dp)) {
        Text(titulo, style = MaterialTheme.typography.headlineSmall, color = Marfil)
        Box(
            Modifier
                .padding(top = 5.dp)
                .height(3.dp)
                .width(38.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Brush.horizontalGradient(listOf(OroClaro, Oro)))
        )
        subtitulo?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = Plata,
                modifier = Modifier.padding(top = 7.dp)
            )
        }
    }
}

/** Título de sección, con un puntito dorado de acento para marcar jerarquía. */
@Composable
fun TituloSeccion(texto: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(start = 2.dp, top = 10.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(Modifier.size(5.dp).clip(CircleShape).background(Oro))
        Text(
            text = texto.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = Plata
        )
    }
}

/**
 * Chip de filtro refinado (pill): seleccionado = fondo y borde dorados suaves; en reposo =
 * carbón apenas marcado. Sin el borde gris "duro" del FilterChip por defecto. Buen tamaño
 * para el dedo (alto cómodo).
 */
@Composable
fun ChipFiltro(
    seleccionado: Boolean,
    onClick: () -> Unit,
    texto: String,
    modifier: Modifier = Modifier
) {
    val fondo = if (seleccionado) Oro.copy(alpha = 0.16f) else CarbonAlto.copy(alpha = 0.55f)
    val frente = if (seleccionado) OroClaro else Plata
    val borde = if (seleccionado) Oro.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.07f)
    Box(
        modifier
            .clip(CircleShape)
            .background(fondo)
            .border(1.dp, borde, CircleShape)
            .clickable(role = Role.Button, onClickLabel = texto) { onClick() }
            .padding(horizontal = 15.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            texto,
            style = MaterialTheme.typography.labelLarge,
            color = frente,
            fontWeight = if (seleccionado) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

/**
 * Campo de búsqueda refinado: redondeado, con lupa, borde sutil (el foco lo marca el oro) y
 * botón de limpiar. Unifica todas las búsquedas (movimientos, débito, lugares).
 */
@Composable
fun CampoBusqueda(
    valor: String,
    onCambio: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = valor,
        onValueChange = onCambio,
        modifier = modifier,
        placeholder = { Text(placeholder, style = MaterialTheme.typography.bodyMedium) },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = Plata) },
        trailingIcon = if (valor.isNotEmpty()) {
            { IconButton(onClick = { onCambio("") }) { Icon(Icons.Rounded.Close, contentDescription = "Limpiar", tint = Plata) } }
        } else null,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Oro,
            unfocusedBorderColor = Color.White.copy(alpha = 0.10f),
            focusedContainerColor = CarbonAlto.copy(alpha = 0.5f),
            unfocusedContainerColor = CarbonAlto.copy(alpha = 0.5f)
        )
    )
}

/** Diálogo de confirmación on-brand. 'destructivo' tiñe el botón de acción en rojo. */
@Composable
fun DialogoConfirmacion(
    titulo: String,
    mensaje: String,
    textoConfirmar: String = "Confirmar",
    textoCancelar: String = "Cancelar",
    destructivo: Boolean = false,
    onConfirmar: () -> Unit,
    onCancelar: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancelar,
        shape = RoundedCornerShape(22.dp),
        title = { Text(titulo, style = MaterialTheme.typography.titleLarge, color = Marfil) },
        text = {
            Text(
                mensaje,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            if (destructivo) {
                TextButton(
                    onClick = onConfirmar,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text(textoConfirmar, fontWeight = FontWeight.SemiBold) }
            } else {
                Button(onClick = onConfirmar) { Text(textoConfirmar) }
            }
        },
        dismissButton = { TextButton(onClick = onCancelar) { Text(textoCancelar) } }
    )
}

private val FMT_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy")

/**
 * Selector de FECHA EXACTA (día/mes/año), no un número 1–31. Se ve como un campo con ícono de
 * calendario y, al tocarlo, abre el DatePicker de Material3. Resuelve poder fechar algo en otro
 * mes (p. ej. la luz que vence el 01/07 estando a 28/06).
 *
 * El DatePicker trabaja en millis UTC: convertimos en UTC en ambos sentidos para que no haya
 * corrimientos de un día por zona horaria.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectorFecha(
    fecha: LocalDate,
    onFecha: (LocalDate) -> Unit,
    etiqueta: String = "Fecha",
    modifier: Modifier = Modifier
) {
    var abierto by remember { mutableStateOf(false) }

    Box(modifier) {
        OutlinedTextField(
            value = fecha.format(FMT_FECHA),
            onValueChange = {},
            readOnly = true,
            label = { Text(etiqueta) },
            singleLine = true,
            trailingIcon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = Plata) },
            modifier = Modifier.fillMaxWidth()
        )
        // El TextField readOnly no dispara click: una capa transparente encima captura el tap.
        Box(
            Modifier
                .matchParentSize()
                .clip(RoundedCornerShape(4.dp))
                .clickable(role = Role.Button, onClickLabel = etiqueta) { abierto = true }
        )
    }

    if (abierto) {
        val estado = rememberDatePickerState(
            initialSelectedDateMillis = fecha.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { abierto = false },
            confirmButton = {
                TextButton(onClick = {
                    estado.selectedDateMillis?.let {
                        onFecha(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    abierto = false
                }) { Text("Listo") }
            },
            dismissButton = { TextButton(onClick = { abierto = false }) { Text("Cancelar") } }
        ) {
            DatePicker(state = estado)
        }
    }
}
