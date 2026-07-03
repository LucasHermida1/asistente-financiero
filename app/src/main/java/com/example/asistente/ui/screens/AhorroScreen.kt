package com.example.asistente.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.asistente.data.Dinero
import com.example.asistente.data.Moneda
import com.example.asistente.ui.AsistenteViewModel
import com.example.asistente.ui.components.AnilloObjetivo
import com.example.asistente.ui.components.CardHero
import com.example.asistente.ui.components.ContadorAnimado
import com.example.asistente.ui.components.EncabezadoPantalla
import com.example.asistente.ui.components.EstadoVacio
import com.example.asistente.ui.components.MovimientoFila
import com.example.asistente.ui.components.TituloSeccion
import com.example.asistente.ui.components.rememberHaptico
import com.example.asistente.ui.theme.Dimens
import com.example.asistente.ui.theme.EstiloMontoHero
import com.example.asistente.ui.theme.Marfil
import com.example.asistente.ui.theme.OroClaro
import com.example.asistente.ui.theme.Plata
import com.example.asistente.ui.theme.tabular

/**
 * Pantalla AHORRO (Ahorro). Muestra el colchón en Ahorro, lo ahorrado en el ciclo vs el objetivo de
 * referencia, y deja depositar (operativa -> Ahorro) o retirar (Ahorro -> operativa). El historial son
 * los movimientos de la cuenta de ahorro. Todo reactivo: tras depositar/retirar se actualiza solo.
 */
@Composable
fun AhorroScreen(vm: AsistenteViewModel, modifier: Modifier = Modifier) {
    val estadoUi by vm.estado.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()
    val movs by vm.ahorroMovimientos.collectAsStateWithLifecycle()

    var dialog by remember { mutableStateOf<String?>(null) }   // null | "depositar" | "retirar"
    val haptico = rememberHaptico()

    val estado = estadoUi.estado
    val saldoAhorro = estado?.saldos
        ?.firstOrNull { it.nombre.contains("ahorro", true) }
        ?.saldoCentavos ?: 0L
    val esteCiclo = estado?.ahorroCicloCentavos ?: 0L
    val objetivo = config?.montoAhorroFijo ?: 0L

    Box(modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = Dimens.pantallaH).imePadding(),
            contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.entreCards)
        ) {
            item { EncabezadoPantalla("Ahorro", "Tu colchón en Ahorro.") }
            item { HeroAhorro(saldoAhorro, esteCiclo, objetivo) }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { dialog = "depositar" }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(" Depositar")
                    }
                    OutlinedButton(
                        onClick = { dialog = "retirar" },
                        enabled = saldoAhorro > 0,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.ArrowDownward, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(" Retirar")
                    }
                }
            }

            if (movs.isEmpty()) {
                item {
                    EstadoVacio(
                        icono = Icons.Rounded.Savings,
                        titulo = "Sin movimientos de ahorro",
                        mensaje = "Toca «Depositar» o dímelo por voz.",
                        ctaTexto = "Depositar",
                        onCta = { dialog = "depositar" }
                    )
                }
            } else {
                item { TituloSeccion("Movimientos de ahorro") }
                items(movs, key = { it.id }) { m -> MovimientoFila(m, onClick = {}) }
            }
        }
    }

    when (dialog) {
        "depositar" -> MontoAhorroDialog(
            titulo = "Depositar en ahorro",
            ayuda = "¿Cuánto mandas a Ahorro desde tu operativa?",
            onConfirmar = { haptico.confirmar(); vm.enviarAAhorro(it); dialog = null },
            onCerrar = { dialog = null }
        )
        "retirar" -> MontoAhorroDialog(
            titulo = "Retirar del ahorro",
            ayuda = "¿Cuánto sacas de Ahorro? Tienes ${Dinero.formatear(saldoAhorro, Moneda.UYU)}.",
            topeCentavos = saldoAhorro,
            onConfirmar = { haptico.confirmar(); vm.retirarDeAhorro(it); dialog = null },
            onCerrar = { dialog = null }
        )
    }
}

/** Hero del ahorro: saldo grande + anillo de objetivo (con estado "superado" si aplica). */
@Composable
private fun HeroAhorro(saldoAhorro: Long, esteCiclo: Long, objetivo: Long) {
    CardHero {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text("EN AHORRO", style = MaterialTheme.typography.labelMedium, color = Plata)
                ContadorAnimado(
                    centavos = saldoAhorro,
                    moneda = Moneda.UYU,
                    style = EstiloMontoHero.copy(fontSize = 28.sp),
                    color = OroClaro
                )
                Spacer(Modifier.size(8.dp))
                Text("Este ciclo", style = MaterialTheme.typography.labelSmall, color = Plata)
                Text(
                    Dinero.formatear(esteCiclo, Moneda.UYU),
                    style = MaterialTheme.typography.bodyMedium.tabular,
                    color = Marfil,
                    fontWeight = FontWeight.SemiBold
                )
            }
            AnilloObjetivo(ahorradoCentavos = esteCiclo, objetivoCentavos = objetivo, tamano = 132.dp)
        }
    }
}

/** Diálogo de monto para depositar/retirar. Valida > 0 y, si hay tope, que no lo supere. */
@Composable
private fun MontoAhorroDialog(
    titulo: String,
    ayuda: String,
    topeCentavos: Long? = null,
    onConfirmar: (Long) -> Unit,
    onCerrar: () -> Unit
) {
    var montoTxt by remember { mutableStateOf("") }
    val centavos = Dinero.textoACentavos(montoTxt)
    val valido = centavos != null && centavos > 0 && (topeCentavos == null || centavos <= topeCentavos)

    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text(titulo) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(ayuda)
                OutlinedTextField(
                    value = montoTxt,
                    onValueChange = { montoTxt = it.filter { c -> c.isDigit() || c == ',' || c == '.' } },
                    label = { Text("Monto (UYU)") },
                    prefix = { Text("$ ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(enabled = valido, onClick = { centavos?.let(onConfirmar) }) { Text("Confirmar") }
        },
        dismissButton = { TextButton(onClick = onCerrar) { Text("Cancelar") } }
    )
}
