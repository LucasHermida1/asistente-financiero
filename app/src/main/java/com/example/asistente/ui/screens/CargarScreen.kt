package com.example.asistente.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.asistente.data.Dinero
import com.example.asistente.data.MedioPago
import com.example.asistente.data.TipoCategoria
import com.example.asistente.ui.AsistenteViewModel
import com.example.asistente.ui.components.CardStandard
import com.example.asistente.ui.components.ChipFiltro
import com.example.asistente.ui.components.EncabezadoPantalla
import com.example.asistente.ui.components.TituloSeccion
import com.example.asistente.ui.components.rememberHaptico
import com.example.asistente.ui.theme.EstiloMontoHero

private enum class Modo(val etiqueta: String) { GASTO("Gasto"), INGRESO("Ingreso"), AJUSTE("Ajuste") }

@Composable
fun CargarScreen(vm: AsistenteViewModel, modifier: Modifier = Modifier) {
    val cat by vm.catalogos.collectAsStateWithLifecycle()

    val haptico = rememberHaptico()
    var modo by remember { mutableStateOf(Modo.GASTO) }
    var montoTxt by remember { mutableStateOf("") }
    var cuentaId by remember { mutableStateOf<Long?>(null) }
    var categoriaId by remember { mutableStateOf<Long?>(null) }
    var credito by remember { mutableStateOf(false) }
    var obs by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    // Default de cuenta cuando cargan los catálogos (en efecto, no en la composición).
    LaunchedEffect(cat.cuentas) {
        if (cuentaId == null && cat.cuentas.isNotEmpty()) cuentaId = cat.cuentas.first().id
    }

    val categoriasFiltradas = remember(cat.categorias, modo) {
        when (modo) {
            Modo.INGRESO -> cat.categorias.filter { it.tipo == TipoCategoria.INGRESO }
            else -> cat.categorias.filter { it.tipo == TipoCategoria.GASTO }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        EncabezadoPantalla("Cargar a mano", "Registra un gasto, ingreso o ajuste sin voz.")
        Text(
            "Para cuando no quieres hablarle a Asistente.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Card 1: ¿Qué es? (modo)
        CardStandard {
            TituloSeccion("¿Qué es?")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Modo.entries.forEach { m ->
                    ChipFiltro(
                        seleccionado = modo == m,
                        onClick = { modo = m; categoriaId = null; error = null },
                        texto = m.etiqueta
                    )
                }
            }
        }

        // Card 2: Detalles (monto, cuenta, categoría, medio)
        CardStandard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TituloSeccion(if (modo == Modo.AJUSTE) "Saldo actual" else "Monto")
                OutlinedTextField(
                    value = montoTxt,
                    onValueChange = { montoTxt = it; error = null },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("0,00") },
                    prefix = { Text("$ ") },
                    textStyle = EstiloMontoHero.copy(fontSize = 24.sp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = error != null,
                    singleLine = true
                )

                TituloSeccion("Cuenta")
                Selector(
                    opciones = cat.cuentas.map { it.id to it.nombre },
                    seleccionadoId = cuentaId,
                    onSeleccion = { cuentaId = it }
                )

                if (modo != Modo.AJUSTE) {
                    TituloSeccion("Categoría")
                    Selector(
                        opciones = categoriasFiltradas.map { it.id to it.nombre },
                        seleccionadoId = categoriaId,
                        onSeleccion = { categoriaId = it }
                    )
                }

                if (modo == Modo.GASTO) {
                    TituloSeccion("Medio de pago")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChipFiltro(seleccionado = !credito, onClick = { credito = false }, texto = "Débito")
                        ChipFiltro(seleccionado = credito, onClick = { credito = true }, texto = "Crédito")
                    }
                }
            }
        }

        if (modo != Modo.AJUSTE) {
            CardStandard {
                TituloSeccion("Nota (opcional)")
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = obs,
                    onValueChange = { obs = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Ej: super del finde") },
                    singleLine = true
                )
            }
        }

        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Button(
            onClick = {
                val centavos = Dinero.textoACentavos(montoTxt)
                val cuenta = cuentaId
                when {
                    centavos == null || centavos <= 0 -> { error = "Pon un monto válido."; haptico.rechazar() }
                    cuenta == null -> { error = "Elige una cuenta."; haptico.rechazar() }
                    else -> {
                        when (modo) {
                            Modo.GASTO -> vm.cargarGasto(
                                cuenta, centavos, categoriaId,
                                if (credito) MedioPago.CREDITO else MedioPago.DEBITO, obs
                            )
                            Modo.INGRESO -> vm.cargarIngreso(cuenta, centavos, categoriaId, obs)
                            Modo.AJUSTE -> vm.ajustarSaldo(cuenta, centavos)
                        }
                        montoTxt = ""; obs = ""; error = null
                        haptico.confirmar()
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Icon(Icons.Rounded.Check, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Guardar ${modo.etiqueta.lowercase()}")
        }
    }
}

/** Selector desplegable genérico (id Long + etiqueta). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Selector(
    opciones: List<Pair<Long, String>>,
    seleccionadoId: Long?,
    onSeleccion: (Long) -> Unit
) {
    var abierto by remember { mutableStateOf(false) }
    val etiqueta = opciones.firstOrNull { it.first == seleccionadoId }?.second ?: "Elige…"

    ExposedDropdownMenuBox(expanded = abierto, onExpandedChange = { abierto = !abierto }) {
        OutlinedTextField(
            value = etiqueta,
            onValueChange = {},
            readOnly = true,
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = abierto) }
        )
        ExposedDropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            opciones.forEach { (id, nombre) ->
                DropdownMenuItem(
                    text = { Text(nombre) },
                    onClick = { onSeleccion(id); abierto = false }
                )
            }
        }
    }
}
