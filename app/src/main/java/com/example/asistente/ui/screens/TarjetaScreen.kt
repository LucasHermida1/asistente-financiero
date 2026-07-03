package com.example.asistente.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.asistente.data.CuotaCiclo
import com.example.asistente.data.DetalleCicloTarjeta
import com.example.asistente.data.Dinero
import com.example.asistente.data.FechasCicloTarjeta
import com.example.asistente.data.Moneda
import com.example.asistente.data.ResumenTarjeta
import com.example.asistente.data.dao.MovimientoVista
import com.example.asistente.ui.AsistenteViewModel
import com.example.asistente.ui.components.CampoBusqueda
import com.example.asistente.ui.components.CardSutil
import com.example.asistente.ui.components.ChipEstado
import com.example.asistente.ui.components.ChipFiltro
import com.example.asistente.ui.components.DetalleMovimientoDialog
import com.example.asistente.ui.components.DonutGastos
import com.example.asistente.ui.components.EncabezadoPantalla
import com.example.asistente.ui.components.EstadoVacio
import com.example.asistente.ui.components.MovimientoFila
import com.example.asistente.ui.components.TituloSeccion
import com.example.asistente.ui.components.TonoChip
import com.example.asistente.ui.components.bordePulido
import com.example.asistente.ui.components.rememberHaptico
import com.example.asistente.ui.theme.BronceOscuro
import com.example.asistente.ui.theme.CarbonAlto
import com.example.asistente.ui.theme.EstiloMontoHero
import com.example.asistente.ui.theme.Marfil
import com.example.asistente.ui.theme.Onyx
import com.example.asistente.ui.theme.Oro
import com.example.asistente.ui.theme.OroClaro
import com.example.asistente.ui.theme.OroProfundo
import com.example.asistente.ui.theme.Plata
import com.example.asistente.ui.theme.coloresMonetarios
import com.example.asistente.ui.theme.tabular
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

enum class SeccionTarjeta(val label: String) { CREDITO("Crédito"), DEBITO("Débito") }

@Composable
fun TarjetaScreen(vm: AsistenteViewModel, modifier: Modifier = Modifier) {
    val fechas by vm.fechasTarjeta.collectAsStateWithLifecycle()
    val ciclos by vm.ciclosTarjeta.collectAsStateWithLifecycle()
    val debito by vm.debito.collectAsStateWithLifecycle()

    val haptico = rememberHaptico()
    var seccion by remember { mutableStateOf(SeccionTarjeta.CREDITO) }
    var cicloSel by remember { mutableStateOf<YearMonth?>(null) }

    // Drill-in: si hay un ciclo elegido, mostramos su detalle (y el back vuelve a la lista).
    val ciclo = cicloSel
    if (ciclo != null) {
        BackHandler { cicloSel = null }
        DetalleCicloView(vm, ciclo, onVolver = { cicloSel = null }, modifier = modifier)
        return
    }

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Spacer(Modifier.height(4.dp))
        EncabezadoPantalla("Tarjetas")
        SegmentoTarjeta(seccion, onSel = { seccion = it })
        when (seccion) {
            SeccionTarjeta.CREDITO -> CreditoContenido(
                fechas = fechas,
                ciclos = ciclos,
                onCiclo = { cicloSel = it },
                onEditarFechas = { ciclo, cierre, venc -> vm.ajustarCicloTarjeta(ciclo, cierre, venc) },
                onPagar = { ciclo, moneda -> haptico.confirmar(); vm.pagarTarjeta(ciclo, moneda) }
            )
            SeccionTarjeta.DEBITO -> DebitoContenido(
                debito,
                onEditarNota = { id, nota -> vm.editarObservacion(id, nota) },
                onEliminarMov = { vm.eliminarMovimiento(it) }
            )
        }
    }
}

/* ---------------- Toggle Crédito / Débito (segmento on-theme) ---------------- */

@Composable
private fun SegmentoTarjeta(sel: SeccionTarjeta, onSel: (SeccionTarjeta) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CarbonAlto)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        SeccionTarjeta.values().forEach { s ->
            val activo = s == sel
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (activo) Oro else Color.Transparent)
                    .clickable { onSel(s) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    s.label,
                    color = if (activo) Onyx else Plata,
                    fontWeight = if (activo) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}

/* ---------------------------- CRÉDITO ---------------------------- */

@Composable
private fun ColumnScope.CreditoContenido(
    fechas: List<FechasCicloTarjeta>,
    ciclos: List<ResumenTarjeta>,
    onCiclo: (YearMonth) -> Unit,
    onEditarFechas: (YearMonth, LocalDate?, LocalDate?) -> Unit,
    onPagar: (YearMonth, Moneda) -> Unit
) {
    val actual = YearMonth.now()
    // El resumen "anterior" (mes pasado) se queda en la vista principal —puede estar sin pagar—,
    // junto al actual y los próximos. Los más viejos se guardan en el archivo plegable.
    val limitePrincipal = actual.minusMonths(1)
    val principales = ciclos.filter { it.ciclo >= limitePrincipal }.sortedBy { it.ciclo }
    val pasados = ciclos.filter { it.ciclo < limitePrincipal }.sortedByDescending { it.ciclo }
    var verPasados by remember { mutableStateOf(false) }

    // Ciclo "actual" para la tarjeta física: el de este mes, o el más reciente con datos.
    val rtActual = ciclos.firstOrNull { it.ciclo == actual } ?: ciclos.maxByOrNull { it.ciclo }

    LazyColumn(
        Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        rtActual?.let {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TituloSeccion("Resumen del ciclo actual")
                    TarjetaFisica(it)
                    Text(
                        "Es lo que llevas consumido con la tarjeta en este ciclo: lo que vas a pagar cuando cierre.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (fechas.isNotEmpty()) {
            item { ProximosCierresCard(fechas, onEditarFechas) }
        }
        item { TituloSeccion("Resúmenes por ciclo (pagas cada uno al cerrar)") }
        if (ciclos.isEmpty()) {
            item {
                EstadoVacio(
                    icono = Icons.Rounded.CreditCard,
                    titulo = "Sin consumos cargados",
                    mensaje = "Cuando compres en cuotas con la tarjeta, te lo proyecto acá ciclo por ciclo."
                )
            }
        } else {
            items(principales, key = { it.ciclo.toString() }) { rt ->
                CicloCard(
                    rt,
                    esActual = rt.ciclo == actual,
                    modifier = Modifier.animateItem(),
                    onClick = { onCiclo(rt.ciclo) },
                    onPagar = { moneda -> onPagar(rt.ciclo, moneda) }
                )
            }
            // Archivo: estados de cuenta ya viejos, fuera de la vista pero a un toque.
            if (pasados.isNotEmpty()) {
                item { BotonVerPasados(pasados.size, verPasados) { verPasados = !verPasados } }
                if (verPasados) {
                    items(pasados, key = { "old_${it.ciclo}" }) { rt ->
                        CicloCard(
                            rt,
                            esActual = false,
                            modifier = Modifier.animateItem(),
                            onClick = { onCiclo(rt.ciclo) },
                            onPagar = { moneda -> onPagar(rt.ciclo, moneda) }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Tarjeta de crédito skeuomórfica que representa el RESUMEN del ciclo [rt]: cuánto llevas
 * consumido en ese ciclo (lo que vas a deber cuando cierre). Rótulos explícitos para que se
 * entienda qué número es y de qué ciclo, sin quedar vacía.
 */
@Composable
private fun TarjetaFisica(rt: ResumenTarjeta) {
    val alDia = rt.pagadoUyu && (rt.totalUsdCentavos == 0L || rt.pagadoUsd)
    val cerrado = rt.cierre?.let { !LocalDate.now().isBefore(it) } ?: false
    val estadoTxt = when {
        alDia -> "Pagado"
        cerrado -> "A pagar"
        else -> "Acumulando"
    }
    val estadoTono = when {
        alDia -> TonoChip.VERDE
        cerrado -> TonoChip.ORO
        else -> TonoChip.NEUTRO
    }
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1.62f)
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF2A2A31), Color(0xFF17171B), Color(0xFF0E0E11)),
                    start = Offset(0f, 0f),
                    end = Offset(900f, 900f)
                )
            )
            .bordePulido(RoundedCornerShape(18.dp), alphaTop = 0.24f)
    ) {
        // Sheen radial arriba-izquierda.
        Box(
            Modifier.matchParentSize().background(
                Brush.radialGradient(
                    0f to Color.White.copy(alpha = 0.05f),
                    1f to Color.Transparent,
                    center = Offset(120f, 60f),
                    radius = 500f
                )
            )
        )
        Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.SpaceBetween) {
            // Encabezado: marca + tipo, y chip EMV.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column {
                    Text("ASISTENTE", style = MaterialTheme.typography.labelMedium, color = Oro, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                    Text("Resumen de crédito", style = MaterialTheme.typography.labelSmall, color = Plata)
                }
                Box(
                    Modifier
                        .size(width = 34.dp, height = 26.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Brush.horizontalGradient(listOf(OroProfundo, OroClaro, Oro)))
                ) {
                    Box(Modifier.fillMaxWidth().height(1.dp).align(Alignment.Center).background(BronceOscuro))
                    Box(Modifier.fillMaxWidth().height(1.dp).align(Alignment.BottomCenter).padding(bottom = 7.dp).background(BronceOscuro))
                }
            }
            // Monto del ciclo, con rótulo de qué es y de qué mes.
            Column {
                Text(
                    "TOTAL · ${mesAnio(rt.ciclo).uppercase()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Plata,
                    letterSpacing = 1.sp
                )
                Text(
                    Dinero.formatear(rt.totalUyuCentavos, Moneda.UYU),
                    style = EstiloMontoHero.copy(fontSize = 28.sp),
                    color = Marfil
                )
                if (rt.totalUsdCentavos > 0) {
                    Text(
                        "+ ${Dinero.formatear(rt.totalUsdCentavos, Moneda.USD)} en dólares",
                        style = MaterialTheme.typography.bodySmall.tabular,
                        color = OroClaro
                    )
                }
            }
            // Pie: fechas del ciclo + estado.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("CIERRE / VENCE", style = MaterialTheme.typography.labelSmall, color = Plata.copy(alpha = 0.7f), letterSpacing = 1.sp)
                    Text(
                        if (rt.cierre != null && rt.vencimiento != null) "${fechaDM(rt.cierre)}  ·  ${fechaDM(rt.vencimiento)}" else "a definir",
                        style = MaterialTheme.typography.labelMedium,
                        color = Marfil
                    )
                }
                ChipEstado(estadoTxt, estadoTono)
            }
        }
    }
}

/** Botón plegable "Ver estados de cuentas pasados (N)" — accesible pero sin molestar. */
@Composable
private fun BotonVerPasados(cantidad: Int, abierto: Boolean, onToggle: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().bordePulido(RoundedCornerShape(14.dp)).clickable { onToggle() },
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Rounded.History, contentDescription = null, tint = Oro)
            Text(
                if (abierto) "Ocultar estados de cuentas pasados"
                else "Ver estados de cuentas pasados ($cantidad)",
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = Marfil
            )
            Icon(
                if (abierto) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Tarjeta "Próximos cierres": el ciclo actual y los siguientes con sus fechas
 * (flexibles). Cada fila se puede editar a mano (date pickers); o Asistente las
 * setea por voz. Las "estimadas" se marcan distinto de las confirmadas por el usuario.
 */
@Composable
private fun ProximosCierresCard(
    fechas: List<FechasCicloTarjeta>,
    onEditar: (YearMonth, LocalDate?, LocalDate?) -> Unit
) {
    val actual = YearMonth.now()
    var editando by remember { mutableStateOf<FechasCicloTarjeta?>(null) }

    Card(Modifier.fillMaxWidth().bordePulido(RoundedCornerShape(16.dp)), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = Oro)
                Text("Próximos cierres", fontWeight = FontWeight.SemiBold)
            }
            Text(
                "Las fechas de la tarjeta cambian cada ciclo. Ajustalas acá, o decímelas y las pongo yo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            fechas.forEachIndexed { i, f ->
                if (i > 0) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                }
                FilaCierre(f, esActual = f.ciclo == actual, onEditar = { editando = f })
            }
        }
    }

    editando?.let { f ->
        EditarFechasDialog(
            ciclo = f.ciclo,
            cierreInicial = f.cierre,
            vencInicial = f.vencimiento,
            onGuardar = { c, v -> onEditar(f.ciclo, c, v); editando = null },
            onCerrar = { editando = null }
        )
    }
}

@Composable
private fun FilaCierre(f: FechasCicloTarjeta, esActual: Boolean, onEditar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onEditar() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(mesAnio(f.ciclo), fontWeight = FontWeight.SemiBold)
                if (esActual) Text("Este ciclo", style = MaterialTheme.typography.labelSmall, color = Oro)
                if (!f.esOverride) {
                    Text("estimada", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(
                "Cierra ${fechaDM(f.cierre)}  ·  Vence ${fechaDM(f.vencimiento)}",
                style = MaterialTheme.typography.bodyMedium,
                color = Marfil
            )
        }
        IconButton(onClick = onEditar) {
            Icon(Icons.Rounded.Edit, contentDescription = "Editar fechas", tint = Oro)
        }
    }
}

@Composable
private fun CicloCard(
    rt: ResumenTarjeta,
    esActual: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onPagar: (Moneda) -> Unit
) {
    // "Cerrado" = ya pasó la fecha de cierre. Hasta entonces sigue acumulando y no se paga.
    val cerrado = rt.cierre?.let { !LocalDate.now().isBefore(it) } ?: true
    Card(
        modifier.fillMaxWidth().bordePulido(RoundedCornerShape(14.dp)).clickable { onClick() },
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(mesAnio(rt.ciclo), fontWeight = FontWeight.SemiBold)
                        if (esActual) Text("Este ciclo", style = MaterialTheme.typography.labelSmall, color = Oro)
                        if (!cerrado) Text("abierto", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (rt.cierre != null && rt.vencimiento != null) {
                        Text(
                            "Cierra ${fechaDM(rt.cierre)} · Vence ${fechaDM(rt.vencimiento)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp)
                )
            }
            // Dos montos, dos pagos: pesos y dólares por separado.
            if (rt.totalUyuCentavos > 0) {
                PagoTarjetaLinea(Moneda.UYU, rt.totalUyuCentavos, rt.pagadoUyu, cerrado, rt.cierre) { onPagar(Moneda.UYU) }
            }
            if (rt.totalUsdCentavos > 0) {
                PagoTarjetaLinea(Moneda.USD, rt.totalUsdCentavos, rt.pagadoUsd, cerrado, rt.cierre) { onPagar(Moneda.USD) }
            }
        }
    }
}

/** Una pata del resumen (pesos o dólares): muestra el monto y el control de pago. */
@Composable
private fun PagoTarjetaLinea(
    moneda: Moneda,
    total: Long,
    pagado: Boolean,
    cerrado: Boolean,
    cierre: LocalDate?,
    onPagar: () -> Unit
) {
    val colores = coloresMonetarios()
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "${if (moneda == Moneda.USD) "Dólares" else "Pesos"} · ${Dinero.formatear(total, moneda)}",
            style = MaterialTheme.typography.bodyMedium,
            color = if (moneda == Moneda.USD) OroClaro else Marfil,
            fontWeight = FontWeight.SemiBold
        )
        when {
            pagado -> Text("Pagado ✓", color = colores.ingreso, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            // Hasta que no cierra, no se puede pagar: avisamos cuándo cierra.
            !cerrado -> Text(
                "Cierra ${cierre?.let { fechaDM(it) } ?: "—"}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium
            )
            else -> TextButton(onClick = onPagar) { Text("Pagar") }
        }
    }
}

/* ---------------- Detalle de un ciclo (drill-in) ---------------- */

@Composable
private fun DetalleCicloView(
    vm: AsistenteViewModel,
    ciclo: YearMonth,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier
) {
    val detalle by produceState<DetalleCicloTarjeta?>(initialValue = null, ciclo) {
        value = vm.detalleCiclo(ciclo)
    }
    // Override local para reflejar al instante la edición sin re-consultar la DB.
    var fechasLocal by remember(ciclo) { mutableStateOf<Pair<LocalDate, LocalDate>?>(null) }
    var editando by remember(ciclo) { mutableStateOf(false) }
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onVolver) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
            }
            Text(mesAnio(ciclo), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }

        val d = detalle
        if (d == null) {
            Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Oro)
            }
            return@Column
        }

        // Fechas + total del ciclo. Las fechas son flexibles: se pueden editar acá.
        val cierreMostrado = fechasLocal?.first ?: d.cierre
        val vencMostrado = fechasLocal?.second ?: d.vencimiento
        Card(Modifier.fillMaxWidth().bordePulido(RoundedCornerShape(16.dp)), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Cierra", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(fechaCorta(cierreMostrado), fontWeight = FontWeight.SemiBold)
                    }
                    Column {
                        Text("Vence", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(fechaCorta(vencMostrado), fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = { editando = true }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Editar fechas", tint = Oro)
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Total del ciclo", fontWeight = FontWeight.SemiBold)
                    Column(horizontalAlignment = Alignment.End) {
                        if (d.totalUyuCentavos > 0) {
                            Text(Dinero.formatear(d.totalUyuCentavos, Moneda.UYU), fontWeight = FontWeight.Bold, color = Marfil)
                        }
                        if (d.totalUsdCentavos > 0) {
                            Text(Dinero.formatear(d.totalUsdCentavos, Moneda.USD), color = OroClaro)
                        }
                    }
                }
            }
        }

        // Donut del ciclo: cómo se reparte el resumen en pesos por concepto.
        val gajosCiclo = remember(d.items) { gajosDeCuotas(d.items) }
        if (gajosCiclo.isNotEmpty()) {
            var catSel by remember(ciclo) { mutableStateOf<String?>(null) }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                DonutGastos(
                    gajos = gajosCiclo,
                    totalCentavos = gajosCiclo.sumOf { it.montoCentavos },
                    seleccionada = catSel,
                    onGajo = { catSel = it },
                    tamano = 152.dp
                )
            }
        }

        TituloSeccion("Qué compone este resumen")
        d.items.forEach { c -> CuotaFila(c) }

        if (editando) {
            EditarFechasDialog(
                ciclo = ciclo,
                cierreInicial = cierreMostrado,
                vencInicial = vencMostrado,
                onGuardar = { c, v ->
                    fechasLocal = c to v
                    vm.ajustarCicloTarjeta(ciclo, c, v)
                    editando = false
                },
                onCerrar = { editando = false }
            )
        }
    }
}

@Composable
private fun CuotaFila(c: CuotaCiclo) {
    CardSutil {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(c.concepto, style = MaterialTheme.typography.titleSmall, color = Marfil, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (c.esUnico) "Pago único" else "Cuota ${c.cuotaActual} de ${c.cuotas}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (c.esUnico) MaterialTheme.colorScheme.onSurfaceVariant else Oro
                )
            }
            Text(
                Dinero.formatear(c.montoCuotaCentavos, c.moneda),
                style = MaterialTheme.typography.titleMedium.tabular,
                fontWeight = FontWeight.Bold,
                color = if (c.moneda == Moneda.USD) OroClaro else Marfil
            )
        }
    }
}

/** Agrupa las cuotas UYU del ciclo en gajos de donut (por concepto, top 6 + "Otros"). */
private fun gajosDeCuotas(items: List<CuotaCiclo>): List<com.example.asistente.ui.components.GajoDonut> {
    val paleta = com.example.asistente.ui.theme.ColoresCategoria.values.toList()
    val porConcepto = items.filter { it.moneda == Moneda.UYU }
        .groupBy { it.concepto }
        .mapValues { e -> e.value.sumOf { it.montoCuotaCentavos } }
        .entries.sortedByDescending { it.value }
    val top = porConcepto.take(6)
    val resto = porConcepto.drop(6)
    val gajos = top.mapIndexed { i, e ->
        com.example.asistente.ui.components.GajoDonut(e.key, e.value, paleta[i % paleta.size])
    }.toMutableList()
    if (resto.isNotEmpty()) {
        gajos.add(com.example.asistente.ui.components.GajoDonut("Otros", resto.sumOf { it.value }, Plata))
    }
    return gajos.filter { it.montoCentavos > 0 }
}

/* ---------------------------- DÉBITO ---------------------------- */

private enum class PeriodoDeb(val label: String) { TODO("Todo"), MES("Este mes"), D30("30 días"), D7("7 días") }

/** Ventana [desde, hasta) para el filtro de fechas de débito. null = sin filtro (Todo). */
private fun rangoDeb(p: PeriodoDeb): Pair<Instant, Instant>? {
    val zona = ZoneId.systemDefault()
    val hoy = LocalDate.now()
    val ahora = Instant.now().plusSeconds(1)
    return when (p) {
        PeriodoDeb.TODO -> null
        PeriodoDeb.MES -> {
            val ini = hoy.withDayOfMonth(1)
            ini.atStartOfDay(zona).toInstant() to ini.plusMonths(1).atStartOfDay(zona).toInstant()
        }
        PeriodoDeb.D30 -> Instant.now().minus(30, ChronoUnit.DAYS) to ahora
        PeriodoDeb.D7 -> Instant.now().minus(7, ChronoUnit.DAYS) to ahora
    }
}

@Composable
private fun ColumnScope.DebitoContenido(
    debito: List<MovimientoVista>,
    onEditarNota: (Long, String) -> Unit,
    onEliminarMov: (Long) -> Unit
) {
    var q by remember { mutableStateOf("") }
    var catSel by remember { mutableStateOf<String?>(null) }
    var periodo by remember { mutableStateOf(PeriodoDeb.TODO) }
    var sel by remember { mutableStateOf<MovimientoVista?>(null) }

    val cats = remember(debito) { debito.mapNotNull { it.categoria }.distinct().sorted() }
    val rango = remember(periodo) { rangoDeb(periodo) }
    val filtrados = remember(debito, q, catSel, rango) {
        val term = q.trim().lowercase()
        debito.filter { m ->
            (catSel == null || m.categoria == catSel) &&
                (rango == null || (!m.fechaHora.isBefore(rango.first) && m.fechaHora.isBefore(rango.second))) &&
                (term.isEmpty() ||
                    listOfNotNull(m.categoria, m.lugar, m.observaciones, m.cuenta).any { it.lowercase().contains(term) })
        }
    }
    val totalUyu = filtrados.filter { it.moneda == Moneda.UYU }.sumOf { it.monto }
    val totalUsd = filtrados.filter { it.moneda == Moneda.USD }.sumOf { it.monto }

    Box(Modifier.weight(1f).fillMaxWidth()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item { CampoBusqueda(q, { q = it }, "Buscar por categoría, lugar o nota…", Modifier.fillMaxWidth()) }
            // Filtro por período (fechas) — antes faltaba en débito.
            item {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PeriodoDeb.values().forEach { p ->
                        ChipFiltro(seleccionado = periodo == p, onClick = { periodo = p }, texto = p.label)
                    }
                }
            }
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
            item {
                val txt = buildString {
                    append("Total filtrado: ").append(Dinero.formatear(totalUyu, Moneda.UYU))
                    if (totalUsd > 0) { append("  ·  "); append(Dinero.formatear(totalUsd, Moneda.USD)) }
                }
                Text(
                    txt,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (filtrados.isEmpty()) {
                item {
                    Text(
                        "Nada por acá con ese filtro.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            } else {
                items(filtrados, key = { it.id }) { m -> MovimientoFila(m, Modifier.animateItem(), onClick = { sel = m }) }
            }
        }

        sel?.let { m ->
            DetalleMovimientoDialog(
                m,
                onGuardar = { nota -> onEditarNota(m.id, nota); sel = null },
                onEliminar = { onEliminarMov(m.id); sel = null },
                onCerrar = { sel = null }
            )
        }
    }
}

/* ---------------- Editor de fechas del ciclo (date pickers) ---------------- */

/**
 * Diálogo para fijar a mano el cierre y el vencimiento de un ciclo. Dos campos:
 * cada uno abre un DatePicker de Material 3. Trabajamos las fechas en UTC para que
 * el día elegido no se corra por zona horaria.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditarFechasDialog(
    ciclo: YearMonth,
    cierreInicial: LocalDate,
    vencInicial: LocalDate,
    onGuardar: (LocalDate, LocalDate) -> Unit,
    onCerrar: () -> Unit
) {
    var cierre by remember { mutableStateOf(cierreInicial) }
    var venc by remember { mutableStateOf(vencInicial) }
    var eligiendo by remember { mutableStateOf(0) }   // 0 = ninguno, 1 = cierre, 2 = vencimiento

    if (eligiendo != 0) {
        val base = if (eligiendo == 1) cierre else venc
        val state = rememberDatePickerState(
            initialSelectedDateMillis = base.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { eligiendo = 0 },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        val d = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                        if (eligiendo == 1) cierre = d else venc = d
                    }
                    eligiendo = 0
                }) { Text("Elegir") }
            },
            dismissButton = { TextButton(onClick = { eligiendo = 0 }) { Text("Cancelar") } }
        ) { DatePicker(state = state) }
        return
    }

    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text("Fechas de ${mesAnio(ciclo)}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Cuándo cierra y vence la tarjeta este ciclo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CampoFecha("Cierra", cierre) { eligiendo = 1 }
                CampoFecha("Vence", venc) { eligiendo = 2 }
            }
        },
        confirmButton = { TextButton(onClick = { onGuardar(cierre, venc) }) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onCerrar) { Text("Cancelar") } }
    )
}

@Composable
private fun CampoFecha(etiqueta: String, fecha: LocalDate, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(etiqueta, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(fechaCorta(fecha), fontWeight = FontWeight.SemiBold, color = Marfil)
        }
    }
}

/* ---------------------------- helpers ---------------------------- */

private val MESES = arrayOf(
    "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
    "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"
)

private fun mesAnio(ym: YearMonth): String = "${MESES[ym.monthValue - 1]} ${ym.year}"

private fun fechaCorta(d: LocalDate): String =
    "%02d/%02d/%04d".format(d.dayOfMonth, d.monthValue, d.year)

private val MESES_CORTOS = arrayOf(
    "ene", "feb", "mar", "abr", "may", "jun",
    "jul", "ago", "sep", "oct", "nov", "dic"
)

/** Fecha compacta "2 jun" para los cierres/vencimientos. */
private fun fechaDM(d: LocalDate): String = "${d.dayOfMonth} ${MESES_CORTOS[d.monthValue - 1]}"
