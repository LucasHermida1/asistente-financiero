package com.example.asistente.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.asistente.data.Categoria
import com.example.asistente.data.Dinero
import com.example.asistente.data.EstadoInstancia
import com.example.asistente.data.Moneda
import com.example.asistente.data.TipoCategoria
import com.example.asistente.data.dao.VencimientoDetalle
import com.example.asistente.data.dao.VencimientoHistorial
import com.example.asistente.ui.AsistenteViewModel
import com.example.asistente.ui.rangoCiclo
import com.example.asistente.ui.components.BarraCiclo
import com.example.asistente.ui.components.CardSutil
import com.example.asistente.ui.components.ChipEstado
import com.example.asistente.ui.components.EncabezadoPantalla
import com.example.asistente.ui.components.EstadoVacio
import com.example.asistente.ui.components.FabAsistente
import com.example.asistente.ui.components.MarcadorCiclo
import com.example.asistente.ui.components.SelectorFecha
import com.example.asistente.ui.components.TituloSeccion
import com.example.asistente.ui.components.TonoChip
import com.example.asistente.ui.components.bordePulido
import com.example.asistente.ui.components.rememberHaptico
import com.example.asistente.ui.theme.CarbonAlto
import com.example.asistente.ui.theme.Dimens
import com.example.asistente.ui.theme.Marfil
import com.example.asistente.ui.theme.Oro
import com.example.asistente.ui.theme.OroClaro
import com.example.asistente.ui.theme.Plata
import com.example.asistente.ui.theme.coloresMonetarios
import com.example.asistente.ui.theme.tabular
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Composable
fun VencimientosScreen(vm: AsistenteViewModel, modifier: Modifier = Modifier) {
    val abiertos by vm.vencimientos.collectAsStateWithLifecycle()
    val pagados by vm.vencimientosPagados.collectAsStateWithLifecycle()
    val historial by vm.vencimientosHistorial.collectAsStateWithLifecycle()
    val catalogos by vm.catalogos.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()
    val haptico = rememberHaptico()

    var sel by remember { mutableStateOf<VencimientoDetalle?>(null) }
    var alta by remember { mutableStateOf(false) }
    var verHistorial by remember { mutableStateOf(false) }

    val hoy = LocalDate.now()
    val (cicloIni, cicloFin) = remember(config) { rangoCiclo(config?.diaCobro ?: 28, hoy) }
    val marcadores = remember(abiertos) {
        abiertos.map { MarcadorCiclo(it.fechaVencimiento, colorUrgencia(ChronoUnit.DAYS.between(hoy, it.fechaVencimiento))) }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = Dimens.pantallaH),
            contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.entreCards)
        ) {
            item { EncabezadoPantalla("Vencimientos", "Lo que tienes que pagar en el ciclo.") }

            // Progreso del ciclo con marcadores de cada vencimiento.
            item { BarraCiclo(cicloIni, cicloFin, hoy, marcadores, Modifier.padding(vertical = 4.dp)) }

            if (abiertos.isEmpty()) {
                item {
                    EstadoVacio(
                        icono = Icons.Rounded.CalendarMonth,
                        titulo = "Nada por pagar",
                        mensaje = "Toca el + para cargar una obligación, o dímela por voz."
                    )
                }
            } else {
                item { TituloSeccion("Por pagar") }
                items(abiertos, key = { it.instanciaId }) { v -> VencimientoFila(v, Modifier.animateItem(), onClick = { sel = v }) }
            }

            if (pagados.isNotEmpty()) {
                item { TituloSeccion("Pagadas este ciclo") }
                items(pagados, key = { it.instanciaId }) { v ->
                    VencimientoFila(v, Modifier.animateItem().graphicsLayer { alpha = 0.6f }, pagado = true, onClick = { sel = v })
                }
            }

            // Ciclos anteriores: accesible pero plegado, para no molestar la vista del ciclo actual.
            if (historial.isNotEmpty()) {
                item { ToggleCiclosAnteriores(historial.map { it.periodo }.distinct().size, verHistorial) { verHistorial = !verHistorial } }
                if (verHistorial) {
                    historial.groupBy { it.periodo }.forEach { (periodo, lista) ->
                        item(key = "hh_$periodo") { CabeceraCiclo(periodo, lista) }
                        items(lista, key = { "${periodo}_${it.concepto}_${it.fechaVencimiento}" }) { h -> FilaHistorial(h) }
                    }
                }
            }
        }

        FabAsistente(
            icono = Icons.Rounded.Add,
            contentDescription = "Nueva obligación",
            onClick = { alta = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        )
    }

    sel?.let { v ->
        FichaVencimiento(
            v = v,
            onFacturar = { c -> vm.facturar(v.instanciaId, c); sel = null },
            onPagar = { haptico.confirmar(); vm.pagarVencimiento(v.instanciaId); sel = null },
            onOmitir = { vm.omitirVencimiento(v.instanciaId); sel = null },
            onEditar = { monto, fecha -> vm.editarVencimiento(v.instanciaId, monto, fecha, null); sel = null },
            onDesmarcar = { vm.desmarcarPago(v.instanciaId); sel = null },
            onEliminar = { vm.eliminarVencimiento(v.instanciaId); sel = null },
            onCerrar = { sel = null }
        )
    }

    if (alta) {
        AltaObligacionDialog(
            categorias = catalogos.categorias,
            onCrear = { concepto, catId, moneda, monto, esVar, fecha, meses ->
                vm.crearObligacion(concepto, catId, moneda, monto, esVar, fecha, meses)
                alta = false
            },
            onCerrar = { alta = false }
        )
    }
}

/* ---------------------------- Fila ---------------------------- */

@Composable
private fun VencimientoFila(v: VencimientoDetalle, modifier: Modifier = Modifier, pagado: Boolean = false, onClick: () -> Unit) {
    val colores = coloresMonetarios()
    val dias = ChronoUnit.DAYS.between(LocalDate.now(), v.fechaVencimiento)
    val acento = if (pagado) colores.ingreso else colorUrgencia(dias)
    val alphaBarra = when {
        pagado -> 1f
        dias <= 3 -> 1f
        dias <= 7 -> 0.6f
        else -> 0.25f
    }
    val mes = v.fechaVencimiento.month.getDisplayName(
        java.time.format.TextStyle.SHORT, java.util.Locale("es", "UY")
    ).replace(".", "")
    // Chip de estado (urgencia) a la derecha.
    val (chipTxt, chipTono) = when {
        pagado -> "Pagada" to TonoChip.VERDE
        dias < 0 -> "Vencido" to TonoChip.ROJO
        dias == 0L -> "Vence hoy" to TonoChip.ORO
        dias <= 3 -> "Vence en $dias d" to TonoChip.ORO
        else -> null to TonoChip.NEUTRO
    }
    val (tipoTxt, tipoTono) = tipoChip(v)

    CardSutil(modifier = modifier, onClick = onClick) {
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            // Barra de acento (intensidad según urgencia).
            Box(
                Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(1.5.dp))
                    .background(acento.copy(alpha = alphaBarra))
            )
            // Bloque de fecha: día grande + mes.
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(CarbonAlto.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${v.fechaVencimiento.dayOfMonth}", style = MaterialTheme.typography.titleMedium.tabular, color = acento, fontWeight = FontWeight.Bold)
                    Text(mes, style = MaterialTheme.typography.labelSmall, color = acento.copy(alpha = 0.8f))
                }
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        v.concepto,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Marfil,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    ChipEstado(tipoTxt, tipoTono)
                }
                Text(
                    if (pagado) "Pagada · venció ${v.fechaVencimiento.dayOfMonth}/${v.fechaVencimiento.monthValue}"
                    else textoFecha(v.fechaVencimiento, dias),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    v.monto?.let { Dinero.formatear(it, v.moneda) } ?: "sin facturar",
                    style = MaterialTheme.typography.titleMedium.tabular,
                    fontWeight = FontWeight.SemiBold,
                    color = if (v.monto == null) MaterialTheme.colorScheme.onSurfaceVariant else acento
                )
                if (chipTxt != null) ChipEstado(chipTxt, chipTono)
            }
        }
    }
}

/** Color de urgencia según días restantes: vencido/hoy rojo, ≤3 oro claro, ≤7 oro, resto dinero. */
private fun colorUrgencia(dias: Long): androidx.compose.ui.graphics.Color = when {
    dias < 0 -> com.example.asistente.ui.theme.MonetariosEsmoquin.egreso
    dias == 0L -> OroClaro
    dias <= 3 -> OroClaro
    dias <= 7 -> Oro
    else -> Plata
}

/** Chip de tipo de obligación: Fija (neutro), Variable (oro), Ocasional (oro). */
private fun tipoChip(v: VencimientoDetalle): Pair<String, TonoChip> = when {
    v.obligacionId == null -> "Ocasional" to TonoChip.ORO
    v.esVariable -> "Variable" to TonoChip.ORO
    else -> "Fija" to TonoChip.NEUTRO
}

/* ---------------------------- Ficha (tap) ---------------------------- */

@Composable
private fun FichaVencimiento(
    v: VencimientoDetalle,
    onFacturar: (Long) -> Unit,
    onPagar: () -> Unit,
    onOmitir: () -> Unit,
    onEditar: (Long?, LocalDate?) -> Unit,
    onDesmarcar: () -> Unit,
    onEliminar: () -> Unit,
    onCerrar: () -> Unit
) {
    var modo by remember(v.instanciaId) { mutableStateOf("ver") }
    var montoTxt by remember(v.instanciaId) { mutableStateOf("") }
    var fechaEdit by remember(v.instanciaId) { mutableStateOf(v.fechaVencimiento) }
    val dias = ChronoUnit.DAYS.between(LocalDate.now(), v.fechaVencimiento)

    when (modo) {
        "facturar" -> AlertDialog(
            onDismissRequest = onCerrar,
            title = { Text("Cargar facturado") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("¿Cuánto vino ${v.concepto}?")
                    OutlinedTextField(
                        value = montoTxt,
                        onValueChange = { montoTxt = it.filter { c -> c.isDigit() || c == ',' || c == '.' } },
                        label = { Text("Monto (${monedaTexto(v.moneda)})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = Dinero.textoACentavos(montoTxt)?.let { it > 0 } == true,
                    onClick = { Dinero.textoACentavos(montoTxt)?.let { onFacturar(it) } }
                ) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { modo = "ver" }) { Text("Volver") } }
        )

        "pagar" -> AlertDialog(
            onDismissRequest = onCerrar,
            title = { Text("Confirmar pago") },
            text = {
                Text(
                    "¿Registro el pago de ${v.monto?.let { Dinero.formatear(it, v.moneda) }} de " +
                        "${v.concepto} desde tu operativa ${monedaTexto(v.moneda)}?"
                )
            },
            confirmButton = { TextButton(onClick = onPagar) { Text("Pagar") } },
            dismissButton = { TextButton(onClick = { modo = "ver" }) { Text("Volver") } }
        )

        "editar" -> AlertDialog(
            onDismissRequest = onCerrar,
            title = { Text("Editar ${v.concepto}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = montoTxt,
                        onValueChange = { montoTxt = it.filter { c -> c.isDigit() || c == ',' || c == '.' } },
                        label = { Text("Monto (${monedaTexto(v.moneda)}) — vacío = sin cambio") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    SelectorFecha(
                        fecha = fechaEdit,
                        onFecha = { fechaEdit = it },
                        etiqueta = "Fecha de vencimiento"
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val monto = montoTxt.takeIf { it.isNotBlank() }?.let { Dinero.textoACentavos(it) }
                    onEditar(monto, fechaEdit)
                }) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { modo = "ver" }) { Text("Volver") } }
        )

        "eliminar" -> AlertDialog(
            onDismissRequest = { modo = "ver" },
            title = { Text("¿Eliminar este vencimiento?") },
            text = {
                Text(
                    "Voy a borrar \"${v.concepto}\"" +
                        (if (v.estado == EstadoInstancia.PAGADA) " y también el pago (te devuelvo el saldo)." else ".")
                )
            },
            confirmButton = { TextButton(onClick = onEliminar) { Text("Eliminar") } },
            dismissButton = { TextButton(onClick = { modo = "ver" }) { Text("Volver") } }
        )

        else -> AlertDialog(
            onDismissRequest = onCerrar,
            title = { Text(v.concepto) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilaDato("Tipo", tipoTexto(v))
                    FilaDato("Vence", textoFecha(v.fechaVencimiento, dias))
                    FilaDato("Estado", estadoTexto(v.estado))
                    FilaDato("Monto", v.monto?.let { Dinero.formatear(it, v.moneda) } ?: "Sin facturar")
                    v.categoria?.let { FilaDato("Categoría", it) }
                }
            },
            confirmButton = {
                when {
                    // Ya pagada: en vez de re-pagar, se puede DESMARCAR el pago.
                    v.estado == EstadoInstancia.PAGADA ->
                        TextButton(onClick = onDesmarcar) { Text("Desmarcar pago") }
                    v.monto == null ->
                        TextButton(onClick = { modo = "facturar" }) { Text("Cargar facturado") }
                    else ->
                        TextButton(onClick = { modo = "pagar" }) { Text("Marcar pagada") }
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    TextButton(onClick = { montoTxt = ""; modo = "editar" }) { Text("Editar") }
                    if (v.estado != EstadoInstancia.PAGADA) {
                        TextButton(onClick = onOmitir) { Text("Omitir") }
                    }
                    TextButton(
                        onClick = { modo = "eliminar" },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) { Text("Eliminar") }
                }
            }
        )
    }
}

@Composable
private fun FilaDato(etiqueta: String, valor: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(etiqueta, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(valor, fontWeight = FontWeight.SemiBold)
    }
}

/* ---------------------------- Alta manual ---------------------------- */

@Composable
private fun AltaObligacionDialog(
    categorias: List<Categoria>,
    onCrear: (String, Long, Moneda, Long?, Boolean, LocalDate, Int?) -> Unit,
    onCerrar: () -> Unit
) {
    var concepto by remember { mutableStateOf("") }
    var catSel by remember { mutableStateOf<Categoria?>(null) }
    var moneda by remember { mutableStateOf(Moneda.UYU) }
    var esVariable by remember { mutableStateOf(false) }
    var montoTxt by remember { mutableStateOf("") }
    var fechaVenc by remember { mutableStateOf(LocalDate.now()) }
    var cadaN by remember { mutableStateOf(false) }
    var mesesTxt by remember { mutableStateOf("2") }

    val gasto = remember(categorias) { categorias.filter { it.tipo == TipoCategoria.GASTO } }
    val montoOk = esVariable || (Dinero.textoACentavos(montoTxt)?.let { it > 0 } == true)
    val valido = concepto.isNotBlank() && catSel != null && montoOk

    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text("Nueva obligación") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = concepto,
                    onValueChange = { concepto = it },
                    label = { Text("Concepto") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                DropdownCategoria(gasto, catSel) { catSel = it }

                Text("Moneda", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(moneda == Moneda.UYU, { moneda = Moneda.UYU }, { Text("Pesos") })
                    FilterChip(moneda == Moneda.USD, { moneda = Moneda.USD }, { Text("Dólares") })
                }

                Text("Tipo", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!esVariable, { esVariable = false }, { Text("Monto fijo") })
                    FilterChip(esVariable, { esVariable = true }, { Text("Variable") })
                }
                if (!esVariable) {
                    OutlinedTextField(
                        value = montoTxt,
                        onValueChange = { montoTxt = it.filter { c -> c.isDigit() || c == ',' || c == '.' } },
                        label = { Text("Monto (${monedaTexto(moneda)})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                SelectorFecha(
                    fecha = fechaVenc,
                    onFecha = { fechaVenc = it },
                    etiqueta = "Fecha del primer vencimiento"
                )

                Text("Repetición", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!cadaN, { cadaN = false }, { Text("Mensual") })
                    FilterChip(cadaN, { cadaN = true }, { Text("Cada N meses") })
                }
                if (cadaN) {
                    OutlinedTextField(
                        value = mesesTxt,
                        onValueChange = { mesesTxt = it.filter { c -> c.isDigit() }.take(2) },
                        label = { Text("Cada cuántos meses") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valido,
                onClick = {
                    onCrear(
                        concepto.trim(),
                        catSel!!.id,
                        moneda,
                        if (esVariable) null else Dinero.textoACentavos(montoTxt),
                        esVariable,
                        fechaVenc,
                        if (cadaN) mesesTxt.toIntOrNull()?.coerceAtLeast(2) else null
                    )
                }
            ) { Text("Crear") }
        },
        dismissButton = { TextButton(onClick = onCerrar) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DropdownCategoria(opciones: List<Categoria>, sel: Categoria?, onSel: (Categoria) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = abierto, onExpandedChange = { abierto = it }) {
        OutlinedTextField(
            value = sel?.nombre ?: "",
            onValueChange = {},
            readOnly = true,
            label = { Text("Categoría") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = abierto) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
        )
        ExposedDropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            opciones.forEach { c ->
                DropdownMenuItem(text = { Text(c.nombre) }, onClick = { onSel(c); abierto = false })
            }
        }
    }
}

/* ---------------------------- Ciclos anteriores (historial) ---------------------------- */

/** Toggle plegable "Ver ciclos anteriores (N meses)". */
@Composable
private fun ToggleCiclosAnteriores(meses: Int, abierto: Boolean, onToggle: () -> Unit) {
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
                if (abierto) "Ocultar ciclos anteriores"
                else "Ver ciclos anteriores ($meses ${if (meses == 1) "mes" else "meses"})",
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Icon(
                if (abierto) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Cabecera de un ciclo pasado: "Junio 2026 · total pagado / pendiente". */
@Composable
private fun CabeceraCiclo(periodo: String, lista: List<VencimientoHistorial>) {
    val pagadas = lista.count { it.estado == EstadoInstancia.PAGADA }
    Row(
        Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(mesAnioDePeriodo(periodo), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Oro)
        Text(
            "$pagadas/${lista.size} pagadas",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Una fila compacta del historial: concepto, estado y monto (solo lectura). */
@Composable
private fun FilaHistorial(h: VencimientoHistorial) {
    val colores = coloresMonetarios()
    val pagada = h.estado == EstadoInstancia.PAGADA
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            if (pagada) Icons.Rounded.CheckCircle else Icons.Rounded.CalendarMonth,
            contentDescription = null,
            tint = if (pagada) colores.ingreso else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Column(Modifier.weight(1f)) {
            Text(h.concepto, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                estadoTexto(h.estado).replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.labelSmall,
                color = if (pagada) colores.ingreso else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            h.monto?.let { Dinero.formatear(it, h.moneda) } ?: "—",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private val MESES_VENC = arrayOf(
    "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
    "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"
)

/** "2026-06" -> "Junio 2026". Si no parsea, devuelve el periodo crudo. */
private fun mesAnioDePeriodo(periodo: String): String = runCatching {
    val ym = java.time.YearMonth.parse(periodo)
    "${MESES_VENC[ym.monthValue - 1]} ${ym.year}"
}.getOrDefault(periodo)

/* ---------------------------- helpers ---------------------------- */

private fun monedaTexto(m: Moneda): String = if (m == Moneda.USD) "USD" else "UYU"

private fun tipoTexto(v: VencimientoDetalle): String = when {
    v.obligacionId == null -> "Ocasional"
    v.esVariable -> "Variable"
    else -> "Fija"
}

private fun textoFecha(fecha: LocalDate, dias: Long): String = when {
    dias < 0 -> "Venció hace ${-dias} día(s)"
    dias == 0L -> "Vence HOY"
    dias == 1L -> "Vence mañana"
    else -> "Vence ${fecha.dayOfMonth}/${fecha.monthValue} (en $dias días)"
}

private fun estadoTexto(estado: EstadoInstancia): String = when (estado) {
    EstadoInstancia.PENDIENTE -> "pendiente"
    EstadoInstancia.FACTURADA -> "facturada"
    EstadoInstancia.PAGADA -> "pagada"
    EstadoInstancia.OMITIDA -> "omitida"
}
