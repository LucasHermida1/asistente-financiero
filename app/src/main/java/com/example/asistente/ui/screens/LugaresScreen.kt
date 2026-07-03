package com.example.asistente.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.asistente.data.Dinero
import com.example.asistente.data.dao.LugarConStats
import com.example.asistente.data.dao.MovimientoVista
import com.example.asistente.ui.AsistenteViewModel
import com.example.asistente.ui.components.CardStandard
import com.example.asistente.ui.components.CardSutil
import com.example.asistente.ui.components.ChipEstado
import com.example.asistente.ui.components.DetalleMovimientoDialog
import com.example.asistente.ui.components.EncabezadoPantalla
import com.example.asistente.ui.components.EstadoVacio
import com.example.asistente.ui.components.FabAsistente
import com.example.asistente.ui.components.MovimientoFila
import com.example.asistente.ui.components.TituloSeccion
import com.example.asistente.ui.components.TonoChip
import com.example.asistente.ui.theme.Dimens
import com.example.asistente.ui.theme.Marfil
import com.example.asistente.ui.theme.Oro
import com.example.asistente.ui.theme.Plata
import com.example.asistente.ui.theme.colorCategoria
import com.example.asistente.ui.theme.tabular
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

@Composable
fun LugaresScreen(vm: AsistenteViewModel, modifier: Modifier = Modifier) {
    val lugares by vm.lugares.collectAsStateWithLifecycle()
    var sel by remember { mutableStateOf<LugarConStats?>(null) }
    var alta by remember { mutableStateOf(false) }

    // Drill-in al detalle de un lugar.
    val seleccionado = sel
    if (seleccionado != null) {
        BackHandler { sel = null }
        DetalleLugar(vm, seleccionado, onVolver = { sel = null }, modifier = modifier)
        return
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = Dimens.pantallaH),
            contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.entreCards)
        ) {
            item { EncabezadoPantalla("Lugares", "Tu mini-CRM: dónde vas y cuánto gastas.") }
            if (lugares.isEmpty()) {
                item {
                    EstadoVacio(
                        icono = Icons.Rounded.Place,
                        titulo = "Todavía no hay lugares",
                        mensaje = "Toca el + para sumar uno (un bar, una heladería…), o nómbralos al registrar un gasto por voz."
                    )
                }
            } else {
                items(lugares, key = { it.lugar.id }) { l -> LugarCard(l, Modifier.animateItem(), onClick = { sel = l }) }
            }
        }

        FabAsistente(
            icono = Icons.Rounded.Add,
            contentDescription = "Nuevo lugar",
            onClick = { alta = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        )
    }

    if (alta) {
        AltaLugarDialog(
            onCrear = { nombre, zona, cat, costo, notas ->
                vm.crearLugar(nombre, zona, cat, costo, notas)
                alta = false
            },
            onCerrar = { alta = false }
        )
    }
}

/* ---------------------------- Fila ---------------------------- */

@Composable
private fun LugarCard(l: LugarConStats, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val sub = listOfNotNull(l.lugar.zona, l.lugar.categoria).joinToString(" · ")
    val colorInicial = colorCategoria(l.lugar.categoria)
    CardSutil(modifier = modifier, onClick = onClick) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            // Disco con la inicial del lugar, teñido por su categoría.
            Box(
                Modifier.size(38.dp).background(colorInicial.copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    l.lugar.nombre.firstOrNull()?.uppercase() ?: "?",
                    style = MaterialTheme.typography.titleMedium,
                    color = colorInicial,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(Modifier.weight(1f)) {
                Text(l.lugar.nombre, style = MaterialTheme.typography.bodyLarge, color = Marfil, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    sub.ifEmpty { "Sin datos" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (l.visitas > 0) {
                    ChipEstado("${l.visitas} ${if (l.visitas == 1) "visita" else "visitas"}", TonoChip.ORO)
                    Text(
                        Dinero.formatear(l.totalGastado, l.lugar.moneda),
                        style = MaterialTheme.typography.titleMedium.tabular,
                        fontWeight = FontWeight.SemiBold,
                        color = Oro
                    )
                } else {
                    ChipEstado("Sin visitas", TonoChip.NEUTRO)
                }
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/* ---------------------------- Detalle (drill-in) ---------------------------- */

@Composable
private fun DetalleLugar(
    vm: AsistenteViewModel,
    lcs: LugarConStats,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier
) {
    val l = lcs.lugar
    val movs by produceState(initialValue = emptyList<MovimientoVista>(), l.id) {
        value = vm.movimientosDeLugar(l.id)
    }
    var notas by remember(l.id) { mutableStateOf(l.notas ?: "") }
    var movSel by remember { mutableStateOf<MovimientoVista?>(null) }

    Column(
        modifier = modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onVolver) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
            }
            Text(l.nombre, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }

        // Stats derivadas del ledger.
        CardStandard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                StatItem(Icons.Rounded.Repeat, "Visitas", "${lcs.visitas}", lcs.visitas > 0)
                StatItem(Icons.Rounded.Payments, "Gastado", Dinero.formatear(lcs.totalGastado, l.moneda), lcs.totalGastado > 0)
                StatItem(Icons.Rounded.Schedule, "Última", lcs.ultimaVisita?.let { fechaCorta(it) } ?: "—", lcs.ultimaVisita != null)
            }
        }

        // Datos del lugar.
        CardStandard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilaDato("Zona", l.zona ?: "—")
                FilaDato("Categoría", l.categoria ?: "—")
                FilaDato("Costo típico", l.costoTipico?.let { Dinero.formatear(it, l.moneda) } ?: "—")
            }
        }

        // Notas editables.
        OutlinedTextField(
            value = notas,
            onValueChange = { notas = it },
            label = { Text("Notas") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2
        )
        Button(onClick = { vm.editarLugar(l.copy(notas = notas.ifBlank { null })) }) {
            Text("Guardar nota")
        }

        TituloSeccion("Últimas visitas")
        if (movs.isEmpty()) {
            EstadoVacio(
                icono = Icons.AutoMirrored.Rounded.ReceiptLong,
                titulo = "Sin gastos todavía",
                mensaje = "Cuando registres un gasto acá, lo vas a ver en esta lista."
            )
        } else {
            movs.forEach { m -> MovimientoFila(m, onClick = { movSel = m }) }
        }
    }

    movSel?.let { m ->
        DetalleMovimientoDialog(
            m = m,
            onGuardar = { nota -> vm.editarObservacion(m.id, nota); movSel = null },
            onEliminar = { vm.eliminarMovimiento(m.id); movSel = null },
            onCerrar = { movSel = null }
        )
    }
}

@Composable
private fun StatItem(icono: androidx.compose.ui.graphics.vector.ImageVector, etiqueta: String, valor: String, activo: Boolean) {
    val tinte = if (activo) Oro else Plata.copy(alpha = 0.5f)
    val tinteValor = if (activo) Marfil else Plata.copy(alpha = 0.5f)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Icon(icono, contentDescription = null, tint = tinte, modifier = Modifier.size(18.dp))
        Text(valor, style = MaterialTheme.typography.titleMedium.tabular, fontWeight = FontWeight.Bold, color = tinteValor)
        Text(etiqueta, style = MaterialTheme.typography.labelSmall, color = Plata)
    }
}

@Composable
private fun FilaDato(etiqueta: String, valor: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(etiqueta, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(valor, fontWeight = FontWeight.SemiBold)
    }
}

/* ---------------------------- Alta ---------------------------- */

@Composable
private fun AltaLugarDialog(
    onCrear: (String, String?, String?, Long?, String?) -> Unit,
    onCerrar: () -> Unit
) {
    var nombre by remember { mutableStateOf("") }
    var zona by remember { mutableStateOf("") }
    var categoria by remember { mutableStateOf("") }
    var costoTxt by remember { mutableStateOf("") }
    var notas by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text("Nuevo lugar") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(nombre, { nombre = it }, label = { Text("Nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(zona, { zona = it }, label = { Text("Zona (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(categoria, { categoria = it }, label = { Text("Categoría (heladería, bar…)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = costoTxt,
                    onValueChange = { costoTxt = it.filter { c -> c.isDigit() || c == ',' || c == '.' } },
                    label = { Text("Costo típico (opcional)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(notas, { notas = it }, label = { Text("Notas (opcional)") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
            }
        },
        confirmButton = {
            TextButton(
                enabled = nombre.isNotBlank(),
                onClick = {
                    onCrear(
                        nombre.trim(),
                        zona.ifBlank { null },
                        categoria.ifBlank { null },
                        if (costoTxt.isBlank()) null else Dinero.textoACentavos(costoTxt),
                        notas.ifBlank { null }
                    )
                }
            ) { Text("Crear") }
        },
        dismissButton = { TextButton(onClick = onCerrar) { Text("Cancelar") } }
    )
}

/* ---------------------------- helpers ---------------------------- */

private fun fechaCorta(instant: Instant): String {
    val d = LocalDateTime.ofInstant(instant, ZoneId.systemDefault())
    return "%02d/%02d/%04d".format(d.dayOfMonth, d.monthValue, d.year)
}
