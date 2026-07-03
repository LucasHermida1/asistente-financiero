package com.example.asistente.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.asistente.data.Config
import com.example.asistente.data.Dinero
import com.example.asistente.data.ModelosIa
import com.example.asistente.data.Preferencias
import com.example.asistente.ui.AsistenteViewModel
import com.example.asistente.ui.components.ChipEstado
import com.example.asistente.ui.components.DialogoConfirmacion
import com.example.asistente.ui.components.EncabezadoPantalla
import com.example.asistente.ui.components.TonoChip
import com.example.asistente.ui.components.bordePulido
import com.example.asistente.ui.components.TituloSeccion
import com.example.asistente.ui.theme.Oro
import com.example.asistente.ui.theme.Plata

@Composable
fun AjustesScreen(vm: AsistenteViewModel, modifier: Modifier = Modifier) {
    val prefs by vm.preferencias.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        EncabezadoPantalla("Ajustes", "Cómo se comporta Asistente y tus parámetros.")

        SeccionIA(prefs) { vm.guardarPreferencias(it) }
        SeccionFinanzas(config) { vm.guardarConfig(it) }
        SeccionRecordatorios(vm)
        SeccionBackup(vm)
        SeccionModoDev(vm)
        SeccionReset(vm)

        // Nota sobre la API key (no editable acá: vive en local.properties).
        Card(modifier = Modifier.bordePulido(RoundedCornerShape(16.dp)), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("API key del servicio de IA", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Por seguridad, la clave de la API vive en local.properties " +
                        "(ANTHROPIC_API_KEY), no en la app. Si Asistente no responde, " +
                        "revisa que esté cargada ahí.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Datos de demo: recargar el escenario de prueba.
        Card(modifier = Modifier.bordePulido(RoundedCornerShape(16.dp)), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Datos de demo", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Recarga el escenario de prueba (al 25/06). Borra lo transaccional " +
                        "y vuelve a sembrar el ejemplo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(onClick = { vm.cargarDemo() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Recargar datos de demo")
                }
            }
        }
    }
}

/**
 * RECORDATORIOS (notificaciones diarias). Un switch para prender/apagar:
 *  - 22:00: "Registra los gastos del día".
 *  - 09:00: aviso si mañana vence alguna obligación.
 */
@Composable
private fun SeccionRecordatorios(vm: AsistenteViewModel) {
    val activos by vm.recordatorios.collectAsStateWithLifecycle()

    Card(modifier = Modifier.bordePulido(RoundedCornerShape(16.dp)), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Recordatorios", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "A las 22:00 te recuerdo registrar los gastos del día, y a las 09:00 te aviso si " +
                            "mañana vence alguna obligación.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = activos, onCheckedChange = { vm.setRecordatorios(it) })
            }
        }
    }
}

/**
 * BACKUP MANUAL DE PRODUCCIÓN. Un botón para respaldar (sobreescribe el backup anterior) y otro
 * para restaurar el último (reinicia la app). El de restaurar pide confirmación: pisa tu estado
 * actual. En modo dev se deshabilita: ahí la base viva es el sandbox, no tu producción real.
 */
@Composable
private fun SeccionBackup(vm: AsistenteViewModel) {
    val backup by vm.backup.collectAsStateWithLifecycle()
    val enDev by vm.modoDev.collectAsStateWithLifecycle()
    var confirmarRestore by remember { mutableStateOf(false) }

    Card(modifier = Modifier.bordePulido(RoundedCornerShape(16.dp)), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Backup de producción", style = MaterialTheme.typography.titleSmall)
            Text(
                if (enDev)
                    "Estás en modo dev: el backup de producción está deshabilitado para no respaldar " +
                        "datos de prueba. Salí a producción y vas a poder respaldar."
                else
                    "Guarda una copia de tu estado real. Cada backup sobreescribe al anterior: siempre " +
                        "queda \"el último\". Restaurar vuelve exactamente a ese punto (reinicia la app).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                if (backup.existe) "Último backup: ${fechaLinda(backup.timestampMillis)}"
                else "Todavía no hiciste ningún backup.",
                style = MaterialTheme.typography.bodySmall,
                color = if (backup.existe) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )

            Button(
                onClick = { vm.respaldarProduccion() },
                enabled = !enDev,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (backup.existe) "Sobreescribir backup ahora" else "Hacer backup ahora") }

            OutlinedButton(
                onClick = { confirmarRestore = true },
                enabled = !enDev && backup.existe,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Restaurar último backup") }
        }
    }

    if (confirmarRestore) {
        DialogoConfirmacion(
            titulo = "¿Restaurar el último backup?",
            mensaje = "Voy a reemplazar tu estado actual por el backup del ${fechaLinda(backup.timestampMillis)}. " +
                "Lo que hiciste después de ese backup se pierde. La app se reinicia para hacerlo de forma segura.",
            textoConfirmar = "Restaurar y reiniciar",
            textoCancelar = "Cancelar",
            destructivo = true,
            onConfirmar = { vm.restaurarUltimoBackup() },   // reinicia la app
            onCancelar = { confirmarRestore = false }
        )
    }
}

/** Epoch millis -> "28/06/2026 18:15" en la zona del equipo. */
private fun fechaLinda(millis: Long): String =
    if (millis <= 0L) "—"
    else java.time.Instant.ofEpochMilli(millis)
        .atZone(java.time.ZoneId.systemDefault())
        .format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))

/**
 * MODO DEV ↔ PRODUCTIVO. Un switch con confirmación en ambos sentidos:
 *  - Encender: respaldo tu estado real y entras a un sandbox (sin reinicio).
 *  - Apagar: descarta lo de dev y restaura tu estado real (reinicia la app).
 */
@Composable
private fun SeccionModoDev(vm: AsistenteViewModel) {
    val enDev by vm.modoDev.collectAsStateWithLifecycle()
    var confirmar by remember { mutableStateOf(false) }

    Card(
        modifier = if (enDev)
            Modifier.bordePulido(
                RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primary,
                alphaTop = 0.95f, alphaBottom = 0.55f
            )
        else Modifier.bordePulido(RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        if (enDev) "Modo desarrollo · ACTIVO" else "Modo desarrollo",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (enDev) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        if (enDev)
                            "Estás en un sandbox aislado. Al salir, vuelve tu estado real y se descarta TODO lo de acá."
                        else
                            "Prueba libre sin ensuciar tu data real: respaldo tu estado y trabajas sobre una copia.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = enDev, onCheckedChange = { confirmar = true })
            }
        }
    }

    if (confirmar) {
        if (enDev) {
            DialogoConfirmacion(
                titulo = "¿Salir de modo desarrollo?",
                mensaje = "Se DESCARTA todo lo que hiciste en dev (movimientos, vencimientos, charla) y vuelve " +
                    "tu estado productivo exacto. La app se reinicia para hacerlo de forma segura.",
                textoConfirmar = "Salir y restaurar",
                textoCancelar = "Seguir en dev",
                destructivo = true,
                onConfirmar = { vm.salirModoDev() },   // reinicia la app
                onCancelar = { confirmar = false }
            )
        } else {
            DialogoConfirmacion(
                titulo = "¿Entrar a modo desarrollo?",
                mensaje = "Respaldo tu estado productivo y entras a un sandbox. Prueba lo que quieras: cuando salgas, " +
                    "vuelve todo tal cual está ahora. Nada de dev queda en tu estado real.",
                textoConfirmar = "Entrar a dev",
                textoCancelar = "Cancelar",
                onConfirmar = { vm.entrarModoDev(); confirmar = false },
                onCancelar = { confirmar = false }
            )
        }
    }
}

/**
 * Reset para arrancar productivo. Dos opciones, ambas con confirmación:
 *  - Nuevo ciclo: borra todo lo cargado pero deja sembrados tus vencimientos fijos.
 *  - Borrar todo: app totalmente vacía.
 */
@Composable
private fun SeccionReset(vm: AsistenteViewModel) {
    var confirmar by remember { mutableStateOf<String?>(null) }   // null | "ciclo" | "todo"

    Card(
        modifier = Modifier.bordePulido(RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.error, alphaTop = 0.25f, alphaBottom = 0.10f),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Arrancar productivo", style = MaterialTheme.typography.titleSmall)
            Text(
                "Cuando termines de validar, deja la app limpia para empezar a usarla de verdad. " +
                    "Los saldos arrancan en 0: se los dices a Asistente por voz (\"hoy tengo X\").",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = { confirmar = "ciclo" },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Resetear para el nuevo ciclo (deja tus fijos)") }
            OutlinedButton(
                onClick = { confirmar = "todo" },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Borrar TODO (app vacía)") }
        }
    }

    when (confirmar) {
        "ciclo" -> AlertDialog(
            onDismissRequest = { confirmar = null },
            title = { Text("¿Resetear para el nuevo ciclo?") },
            text = {
                Text(
                    "Voy a borrar todos los movimientos, gastos, saldos y datos de prueba, y dejar " +
                        "sembrados tus vencimientos fijos (alquiler, internet, gimnasio, etc.) con sus " +
                        "vencimientos de este ciclo. No se puede deshacer."
                )
            },
            confirmButton = { TextButton(onClick = { vm.resetParaNuevoCiclo(); confirmar = null }) { Text("Resetear") } },
            dismissButton = { TextButton(onClick = { confirmar = null }) { Text("Cancelar") } }
        )
        "todo" -> AlertDialog(
            onDismissRequest = { confirmar = null },
            title = { Text("¿Borrar TODO?") },
            text = { Text("La app queda totalmente vacía: sin gastos, sin vencimientos, sin saldos ni lugares. No se puede deshacer.") },
            confirmButton = { TextButton(onClick = { vm.resetTotal(); confirmar = null }) { Text("Borrar todo") } },
            dismissButton = { TextButton(onClick = { confirmar = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun SeccionIA(prefs: Preferencias?, onGuardar: (Preferencias) -> Unit) {
    var modelo by remember { mutableStateOf(ModelosIa.OPUS) }
    var instr by remember { mutableStateOf("") }
    var maxTok by remember { mutableStateOf(1024f) }

    LaunchedEffect(prefs) {
        prefs?.let {
            modelo = it.modeloIa
            instr = it.instruccionesExtra
            maxTok = it.maxTokens.toFloat()
        }
    }

    Card(modifier = Modifier.bordePulido(RoundedCornerShape(16.dp)), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Cómo se comporta Asistente (IA)", style = MaterialTheme.typography.titleMedium)

            TituloSeccion("Modelo")
            SelectorModelo(seleccionado = modelo, onSeleccion = { modelo = it })

            TituloSeccion("Personalidad / instrucciones extra")
            OutlinedTextField(
                value = instr,
                onValueChange = { instr = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Ej: háblame más formal y adviérteme si me paso del piso.") },
                minLines = 3
            )

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TituloSeccion("Largo máximo de respuesta")
                ChipEstado("${maxTok.toInt()} tokens", TonoChip.ORO)
            }
            // Piso 1024: por debajo, una respuesta con varias acciones se corta. Tope 4096.
            Slider(
                value = maxTok,
                onValueChange = { maxTok = (it / 256f).toInt() * 256f },
                valueRange = 1024f..4096f,
                colors = SliderDefaults.colors(
                    thumbColor = Oro,
                    activeTrackColor = Oro,
                    inactiveTrackColor = Plata.copy(alpha = 0.2f)
                )
            )

            Button(
                onClick = {
                    onGuardar(
                        Preferencias(
                            id = 1,
                            modeloIa = modelo,
                            instruccionesExtra = instr.trim(),
                            maxTokens = maxTok.toInt()
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Guardar preferencias de IA") }
        }
    }
}

@Composable
private fun SeccionFinanzas(config: Config?, onGuardar: (Config) -> Unit) {
    var diaCobro by remember { mutableStateOf("28") }
    var ahorro by remember { mutableStateOf("0,00") }
    var margen by remember { mutableStateOf("2.000,00") }
    var tc by remember { mutableStateOf("40,00") }
    var cierre by remember { mutableStateOf("1") }
    var venc by remember { mutableStateOf("15") }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(config) {
        config?.let {
            diaCobro = it.diaCobro.toString()
            ahorro = Dinero.centavosATexto(it.montoAhorroFijo)
            margen = Dinero.centavosATexto(it.margenIntocableCentavos)
            tc = Dinero.centavosATexto(it.tipoCambioDefault)   // x100 -> "40,00"
            cierre = it.tarjetaDiaCierre.toString()
            venc = it.tarjetaDiaVencimiento.toString()
        }
    }

    Card(modifier = Modifier.bordePulido(RoundedCornerShape(16.dp)), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Parámetros financieros", style = MaterialTheme.typography.titleMedium)

            CampoNumero("Día de cobro (1-31)", diaCobro) { diaCobro = it }
            CampoNumero("Objetivo de ahorro (referencia, opcional)", ahorro, prefijo = "$ ") { ahorro = it }
            CampoNumero("Margen intocable (colchón de disponible)", margen, prefijo = "$ ") { margen = it }
            CampoNumero("Tipo de cambio (UYU por USD)", tc) { tc = it }
            CampoNumero("Día de cierre de la tarjeta", cierre) { cierre = it }
            CampoNumero("Día de vencimiento de la tarjeta", venc) { venc = it }

            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = {
                    val dCobro = diaCobro.toIntOrNull()?.coerceIn(1, 31)
                    val ahorroCent = Dinero.textoACentavos(ahorro)
                    val margenCent = Dinero.textoACentavos(margen)
                    val tcCent = Dinero.textoACentavos(tc)   // "40,00" -> 4000
                    val dCierre = cierre.toIntOrNull()?.coerceIn(1, 31)
                    val dVenc = venc.toIntOrNull()?.coerceIn(1, 31)
                    if (dCobro == null || ahorroCent == null || margenCent == null || tcCent == null || dCierre == null || dVenc == null) {
                        error = "Revisa los valores, hay alguno inválido."
                    } else {
                        error = null
                        onGuardar(
                            Config(
                                id = 1,
                                diaCobro = dCobro,
                                montoAhorroFijo = ahorroCent,
                                tarjetaDiaCierre = dCierre,
                                tarjetaDiaVencimiento = dVenc,
                                tipoCambioDefault = tcCent,
                                margenIntocableCentavos = margenCent
                            )
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Guardar configuración") }
        }
    }
}

@Composable
private fun CampoNumero(
    etiqueta: String,
    valor: String,
    prefijo: String? = null,
    onCambio: (String) -> Unit
) {
    OutlinedTextField(
        value = valor,
        onValueChange = onCambio,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(etiqueta) },
        prefix = if (prefijo != null) { { Text(prefijo) } } else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectorModelo(seleccionado: String, onSeleccion: (String) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = abierto, onExpandedChange = { abierto = !abierto }) {
        OutlinedTextField(
            value = ModelosIa.etiqueta(seleccionado),
            onValueChange = {},
            readOnly = true,
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = abierto) }
        )
        ExposedDropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            ModelosIa.opciones.forEach { (id, etiqueta) ->
                DropdownMenuItem(
                    text = { Text(etiqueta) },
                    onClick = { onSeleccion(id); abierto = false }
                )
            }
        }
    }
}
