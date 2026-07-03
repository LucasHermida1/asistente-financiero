package com.example.asistente.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.asistente.data.Dinero
import com.example.asistente.data.MedioPago
import com.example.asistente.data.TipoMovimiento
import com.example.asistente.data.dao.MovimientoVista
import com.example.asistente.ui.theme.Marfil
import com.example.asistente.ui.theme.coloresMonetarios
import com.example.asistente.ui.theme.tabular
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Fila de un movimiento (compartida por Movimientos y por la sección Débito de
 * Tarjetas). Badge con el ícono de la categoría, título, cuenta·fecha y monto tabular.
 */
@Composable
fun MovimientoFila(m: MovimientoVista, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colores = coloresMonetarios()
    val esIngreso = m.tipo == TipoMovimiento.INGRESO
    val color = if (esIngreso) colores.ingreso else colores.egreso
    val signo = if (esIngreso) "+" else "−"
    val titulo = m.categoria ?: m.observaciones?.takeIf { it.isNotBlank() } ?: "Movimiento"
    val fecha = formatearFechaMovimiento(m)

    CardSutil(modifier = modifier, onClick = onClick) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BadgeCategoria(m.categoria, m.tipo)
            Column(Modifier.weight(1f)) {
                Text(
                    titulo,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Marfil,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    listOfNotNull(m.cuenta, fecha).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                "$signo ${Dinero.formatear(m.monto, m.moneda)}",
                style = MaterialTheme.typography.titleMedium.tabular,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}

/**
 * Ficha de un movimiento: monto, medio, cuenta, lugar, fecha y nota editable.
 * onGuardar recibe la nota nueva; onEliminar borra el movimiento (revierte el saldo);
 * onCerrar descarta. El borrado pide una confirmación en el mismo diálogo.
 */
@Composable
fun DetalleMovimientoDialog(
    m: MovimientoVista,
    onGuardar: (String) -> Unit,
    onEliminar: () -> Unit,
    onCerrar: () -> Unit
) {
    var nota by remember(m.id) { mutableStateOf(m.observaciones ?: "") }
    var confirmarBorrado by remember(m.id) { mutableStateOf(false) }
    val signo = if (m.tipo == TipoMovimiento.INGRESO) "+" else "−"

    if (confirmarBorrado) {
        AlertDialog(
            onDismissRequest = { confirmarBorrado = false },
            title = { Text("¿Eliminar este movimiento?") },
            text = {
                Text(
                    "Voy a borrar \"${m.categoria ?: m.observaciones ?: "movimiento"}\" de " +
                        "${Dinero.formatear(m.monto, m.moneda)} y a devolver el saldo. Esto no se puede deshacer."
                )
            },
            confirmButton = { TextButton(onClick = { onEliminar() }) { Text("Eliminar") } },
            dismissButton = { TextButton(onClick = { confirmarBorrado = false }) { Text("Volver") } }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text(m.categoria ?: "Movimiento") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DetalleFila("Monto", "$signo ${Dinero.formatear(m.monto, m.moneda)}")
                DetalleFila("Medio", if (m.medio == MedioPago.CREDITO) "Crédito" else "Débito")
                m.cuenta?.let { DetalleFila("Cuenta", it) }
                m.lugar?.let { DetalleFila("Lugar", it) }
                DetalleFila("Fecha", formatearFechaMovimiento(m))
                OutlinedTextField(
                    value = nota,
                    onValueChange = { nota = it },
                    label = { Text("Nota / observación") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
            }
        },
        confirmButton = { TextButton(onClick = { onGuardar(nota) }) { Text("Guardar") } },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = { confirmarBorrado = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Eliminar") }
                TextButton(onClick = onCerrar) { Text("Cerrar") }
            }
        }
    )
}

@Composable
private fun DetalleFila(etiqueta: String, valor: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(etiqueta, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(valor, fontWeight = FontWeight.SemiBold)
    }
}

/** Instant -> "dd/MM HH:mm" en la zona horaria local. */
fun formatearFechaMovimiento(m: MovimientoVista): String {
    val ldt = LocalDateTime.ofInstant(m.fechaHora, ZoneId.systemDefault())
    return "%02d/%02d %02d:%02d".format(ldt.dayOfMonth, ldt.monthValue, ldt.hour, ldt.minute)
}
