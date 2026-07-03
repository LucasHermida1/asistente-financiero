package com.example.asistente.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.asistente.data.Dinero
import com.example.asistente.data.Moneda
import com.example.asistente.data.TipoMovimiento
import com.example.asistente.data.dao.MovimientoVista
import com.example.asistente.ui.AsistenteViewModel
import com.example.asistente.ui.gajosDe
import com.example.asistente.ui.components.CampoBusqueda
import com.example.asistente.ui.components.CardSutil
import com.example.asistente.ui.components.ChipFiltro
import com.example.asistente.ui.components.DetalleMovimientoDialog
import com.example.asistente.ui.components.DonutGastos
import com.example.asistente.ui.components.EncabezadoPantalla
import com.example.asistente.ui.components.EstadoVacio
import com.example.asistente.ui.components.MovimientoFila
import com.example.asistente.ui.components.TituloSeccion
import com.example.asistente.ui.theme.Dimens
import com.example.asistente.ui.theme.Plata
import com.example.asistente.ui.theme.tabular
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

private enum class Periodo(val label: String) {
    TODO("Todo"), CICLO("Este ciclo"), MES("Este mes"), SEMANA("7 días")
}

@Composable
fun HistorialScreen(vm: AsistenteViewModel, modifier: Modifier = Modifier) {
    val movimientos by vm.historial.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()

    var sel by remember { mutableStateOf<MovimientoVista?>(null) }
    var q by remember { mutableStateOf("") }
    var periodo by remember { mutableStateOf(Periodo.TODO) }
    var catSel by remember { mutableStateOf<String?>(null) }

    val diaCobro = config?.diaCobro ?: 28
    val rango = remember(periodo, diaCobro) { rangoDe(periodo, diaCobro) }
    val cats = remember(movimientos) { movimientos.mapNotNull { it.categoria }.distinct().sorted() }
    val filtrados = remember(movimientos, q, catSel, rango) {
        val term = q.trim().lowercase()
        movimientos.filter { m ->
            (catSel == null || m.categoria == catSel) &&
                (rango == null || (!m.fechaHora.isBefore(rango.first) && m.fechaHora.isBefore(rango.second))) &&
                (term.isEmpty() ||
                    listOfNotNull(m.categoria, m.lugar, m.observaciones, m.cuenta).any { it.lowercase().contains(term) })
        }
    }
    val gastos = filtrados.filter { it.tipo == TipoMovimiento.EGRESO && it.moneda == Moneda.UYU }.sumOf { it.monto }
    val ingresos = filtrados.filter { it.tipo == TipoMovimiento.INGRESO && it.moneda == Moneda.UYU }.sumOf { it.monto }

    val gajos = remember(filtrados) { gajosDe(filtrados) }
    var mostrarResumen by rememberSaveable { mutableStateOf(true) }

    Box(modifier = modifier.fillMaxSize()) {
        // Estado totalmente vacío (no hay NINGÚN movimiento).
        if (movimientos.isEmpty()) {
            Box(Modifier.align(Alignment.Center)) {
                EstadoVacio(
                    icono = Icons.AutoMirrored.Rounded.ReceiptLong,
                    titulo = "Todavía no hay movimientos",
                    mensaje = "Acá vas a ver todo lo que registres, por voz o a mano."
                )
            }
            return@Box
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = Dimens.pantallaH),
            contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.entreCards)
        ) {
            item { EncabezadoPantalla("Movimientos", "Todo lo que registras, por voz o a mano.") }

            item { CampoBusqueda(q, { q = it }, "Buscar por categoría, lugar o nota…", Modifier.fillMaxWidth()) }

            // Filtro por período.
            item {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Periodo.values().forEach { p ->
                        ChipFiltro(seleccionado = periodo == p, onClick = { periodo = p }, texto = p.label)
                    }
                }
            }

            // Filtro por categoría.
            if (cats.isNotEmpty()) {
                item {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ChipFiltro(seleccionado = catSel == null, onClick = { catSel = null }, texto = "Todas")
                        cats.forEach { c ->
                            ChipFiltro(seleccionado = catSel == c, onClick = { catSel = if (catSel == c) null else c }, texto = c)
                        }
                    }
                }
            }

            // Resumen visual del filtro (barra bicolor gastos/ingresos).
            item { ResumenFiltrado(filtrados.size, gastos, ingresos) }

            // Donut de gastos por categoría (respeta los filtros; tocar un gajo filtra).
            if (gajos.isNotEmpty()) {
                item {
                    Column {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { mostrarResumen = !mostrarResumen }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TituloSeccion("Gastos por categoría")
                            Spacer(Modifier.weight(1f))
                            Icon(
                                if (mostrarResumen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = Plata
                            )
                        }
                        AnimatedVisibility(visible = mostrarResumen) {
                            Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
                                DonutGastos(
                                    gajos = gajos,
                                    totalCentavos = gajos.sumOf { it.montoCentavos },
                                    seleccionada = catSel,
                                    onGajo = { catSel = it }
                                )
                            }
                        }
                    }
                }
            }

            if (filtrados.isEmpty()) {
                item {
                    EstadoVacio(
                        icono = Icons.Rounded.SearchOff,
                        titulo = "Nada con ese filtro",
                        mensaje = "Prueba con otra categoría o período."
                    )
                }
            } else {
                items(filtrados, key = { it.id }) { m -> MovimientoFila(m, Modifier.animateItem(), onClick = { sel = m }) }
            }
        }

        sel?.let { m ->
            DetalleMovimientoDialog(
                m = m,
                onGuardar = { nota -> vm.editarObservacion(m.id, nota); sel = null },
                onEliminar = { vm.eliminarMovimiento(m.id); sel = null },
                onCerrar = { sel = null }
            )
        }
    }
}

/** Resumen del filtro: cantidad, barra bicolor gastos/ingresos y los dos totales. */
@Composable
private fun ResumenFiltrado(cantidad: Int, gastos: Long, ingresos: Long) {
    val colores = com.example.asistente.ui.theme.coloresMonetarios()
    val total = (gastos + ingresos).coerceAtLeast(1L)
    val fracGastos by androidx.compose.animation.core.animateFloatAsState(
        gastos.toFloat() / total, androidx.compose.animation.core.tween(260), label = "barra"
    )
    CardSutil {
        Text(
            "$cantidad ${if (cantidad == 1) "movimiento" else "movimientos"}",
            style = MaterialTheme.typography.labelMedium,
            color = Plata
        )
        Spacer(Modifier.size(8.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
        ) {
            if (gastos > 0) Box(Modifier.weight(fracGastos.coerceAtLeast(0.001f)).fillMaxHeight().background(colores.egreso.copy(alpha = 0.8f)))
            if (ingresos > 0) Box(Modifier.weight((1f - fracGastos).coerceAtLeast(0.001f)).fillMaxHeight().background(colores.ingreso.copy(alpha = 0.8f)))
        }
        Spacer(Modifier.size(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Column {
                Text("Gastos", style = MaterialTheme.typography.labelSmall, color = Plata)
                Text(Dinero.formatear(gastos, Moneda.UYU), style = MaterialTheme.typography.titleSmall.tabular, color = colores.egreso)
            }
            Column {
                Text("Ingresos", style = MaterialTheme.typography.labelSmall, color = Plata)
                Text(Dinero.formatear(ingresos, Moneda.UYU), style = MaterialTheme.typography.titleSmall.tabular, color = colores.ingreso)
            }
        }
    }
}

/** Ventana [desde, hasta) según el período elegido. null = sin filtro (Todo). */
private fun rangoDe(periodo: Periodo, diaCobro: Int): Pair<Instant, Instant>? {
    val zona = ZoneId.systemDefault()
    val hoy = LocalDate.now()
    return when (periodo) {
        Periodo.TODO -> null
        Periodo.SEMANA -> {
            val ahora = Instant.now()
            ahora.minus(7, ChronoUnit.DAYS) to ahora.plusSeconds(1)
        }
        Periodo.MES -> {
            val ini = hoy.withDayOfMonth(1)
            ini.atStartOfDay(zona).toInstant() to ini.plusMonths(1).atStartOfDay(zona).toInstant()
        }
        Periodo.CICLO -> {
            // Ciclo 28→28 (o el día de cobro): desde el último día de cobro hasta el próximo.
            val d = minOf(diaCobro, hoy.lengthOfMonth())
            val ini = if (hoy.dayOfMonth >= d) hoy.withDayOfMonth(d)
            else hoy.minusMonths(1).let { it.withDayOfMonth(minOf(diaCobro, it.lengthOfMonth())) }
            ini.atStartOfDay(zona).toInstant() to ini.plusMonths(1).atStartOfDay(zona).toInstant()
        }
    }
}
