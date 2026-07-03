package com.example.asistente.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.asistente.data.Cuenta
import com.example.asistente.data.Dinero
import com.example.asistente.data.EstadoFinanciero
import com.example.asistente.data.Moneda
import com.example.asistente.data.SaldoVista
import com.example.asistente.data.TipoCuenta
import com.example.asistente.data.dao.MovimientoVista
import com.example.asistente.ui.Autor
import com.example.asistente.ui.AsistenteViewModel
import com.example.asistente.ui.Mensaje
import com.example.asistente.ui.serieSaldo
import com.example.asistente.ui.components.CardHero
import com.example.asistente.ui.components.ChipEstado
import com.example.asistente.ui.components.ContadorAnimado
import com.example.asistente.ui.components.GradienteHero
import com.example.asistente.ui.components.GradienteMarca
import com.example.asistente.ui.components.MiniOrbe
import com.example.asistente.ui.components.SparklineSaldo
import com.example.asistente.ui.components.TonoChip
import com.example.asistente.ui.components.bordePulido
import com.example.asistente.ui.components.rememberHaptico
import com.example.asistente.ui.components.shimmer
import com.example.asistente.ui.theme.Bronce
import com.example.asistente.ui.theme.BronceOscuro
import com.example.asistente.ui.theme.CarbonAlto
import com.example.asistente.ui.theme.ColoresMonetarios
import com.example.asistente.ui.theme.EstiloMontoHero
import com.example.asistente.ui.theme.Marfil
import com.example.asistente.ui.theme.NegroBrillo
import com.example.asistente.ui.theme.Onyx
import com.example.asistente.ui.theme.Oro
import com.example.asistente.ui.theme.OroClaro
import com.example.asistente.ui.theme.OroContainer
import com.example.asistente.ui.theme.OroPalido
import com.example.asistente.ui.theme.Plata
import com.example.asistente.ui.theme.colorCategoria
import com.example.asistente.ui.theme.coloresMonetarios
import com.example.asistente.ui.theme.tabular
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AsistenteScreen(vm: AsistenteViewModel, modifier: Modifier = Modifier) {
    val chat by vm.chat.collectAsStateWithLifecycle()
    val modoConv by vm.modoConversacion.collectAsStateWithLifecycle()
    val estadoUi by vm.estado.collectAsStateWithLifecycle()
    val nivel by vm.nivelVoz.collectAsStateWithLifecycle()
    val nivelEntrada by vm.nivelEntrada.collectAsStateWithLifecycle()
    val pendiente by vm.pendiente.collectAsStateWithLifecycle()
    val dictado by vm.dictado.collectAsStateWithLifecycle()
    val historial by vm.historial.collectAsStateWithLifecycle()
    val catalogos by vm.catalogos.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val permisoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { concedido -> if (concedido) vm.empezarAEscuchar() }

    // Launcher aparte para el micrófono del CHAT (dictado, no IA).
    val permisoDictadoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { concedido -> if (concedido) vm.alternarDictado() }

    fun tienePermiso() = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED

    // Arranque "crudo" (bootstrap del modo conversación): pide permiso y escucha.
    fun pedirYEscuchar() {
        if (tienePermiso()) vm.empezarAEscuchar() else permisoLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    // Tap del orbe (modo conversación = IA): toggle con máquina de estados.
    fun escucharToggle() {
        if (tienePermiso()) vm.alternarEscucha() else permisoLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    // Tap del micrófono del chat (DICTADO: transcribe al campo, no llama a la IA).
    fun dictarToggle() {
        if (tienePermiso()) vm.alternarDictado() else permisoDictadoLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    // Al entrar en modo conversación, arranca a escuchar (pide permiso si hace falta).
    LaunchedEffect(modoConv) { if (modoConv) pedirYEscuchar() }

    // Modo conversación = pantalla inmersiva con el orbe (sale del chat).
    if (modoConv) {
        ConversacionView(
            escuchando = chat.escuchando,
            procesando = chat.procesando,
            hablando = chat.hablando,
            parcial = chat.parcial,
            nivel = nivel,
            nivelEntrada = nivelEntrada,
            onTocar = { escucharToggle() },
            onSalir = { vm.alternarConversacion() },
            modifier = modifier
        )
        return
    }

    // ¿El teclado está abierto? (lee el inset del IME, fiable gracias a edge-to-edge).
    // Lo usamos para colapsar el banner y darle todo el aire al chat y al campo de texto.
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    val tecladoAbierto by remember(imeInsets, density) {
        derivedStateOf { imeInsets.getBottom(density) > 0 }
    }

    Column(modifier = modifier.fillMaxSize()) {

        // Hero "Disponible" (con el botón de conversación integrado): la estrella en reposo,
        // pero se repliega al escribir para dar aire al chat y al campo de texto.
        AnimatedVisibility(visible = !tecladoAbierto) {
            if (estadoUi.cargando && estadoUi.estado == null) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .height(150.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .shimmer()
                )
            } else {
                HeroPlataLibre(
                    estado = estadoUi.estado,
                    historial = historial,
                    cuentas = catalogos.cuentas,
                    onConversacion = { vm.alternarConversacion() }
                )
            }
        }

        // Lista de mensajes, auto-scroll al último (también al aparecer el indicador "pensando").
        val listState = rememberLazyListState()
        LaunchedEffect(chat.mensajes.size, chat.procesando) {
            if (chat.mensajes.isNotEmpty()) listState.animateScrollToItem(chat.mensajes.size)
        }
        // Al abrir el teclado, pegamos el chat abajo para no perder de vista lo último.
        LaunchedEffect(tecladoAbierto) {
            if (tecladoAbierto && chat.mensajes.isNotEmpty()) listState.animateScrollToItem(chat.mensajes.size)
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            itemsIndexed(chat.mensajes) { i, msg ->
                val sig = chat.mensajes.getOrNull(i + 1)
                val cierraGrupo = sig == null || sig.autor != msg.autor
                Burbuja(msg, cierraGrupo, Modifier.animateItem())
            }
            if (chat.procesando) {
                item { IndicadorPensando() }
            }
        }

        // Acción sensible esperando confirmación: tarjeta con botones, in-thread.
        pendiente?.let { p ->
            PendienteCard(
                descripcion = p.descripcion,
                onConfirmar = { vm.confirmarPendiente() },
                onDescartar = { vm.descartarPendiente() }
            )
        }

        Composer(
            escuchando = chat.escuchando,
            procesando = chat.procesando,
            parcial = chat.parcial,
            dictado = dictado,
            onDictadoConsumido = { vm.limpiarDictado() },
            onMic = { dictarToggle() },
            onEnviar = { vm.procesarTexto(it) }
        )
    }
}

/* =====================================================================
 *  BANNER "DISPONIBLE" — héroe del dashboard, con jerarquía y color.
 * ===================================================================== */

@Composable
private fun HeroPlataLibre(
    estado: EstadoFinanciero?,
    historial: List<MovimientoVista>,
    cuentas: List<Cuenta>,
    onConversacion: () -> Unit
) {
    if (estado == null) return
    val colores = coloresMonetarios()
    val enRojo = estado.disponibleUyuCentavos < 0
    var expandido by rememberSaveable { mutableStateOf(false) }
    val rotacion by animateFloatAsState(if (expandido) 180f else 0f, tween(260), label = "chevron")

    // Sparkline del saldo de la operativa UYU (cuenta débito en pesos).
    val operativa = remember(cuentas) { cuentas.firstOrNull { it.tipo == TipoCuenta.DEBITO && it.moneda == Moneda.UYU } }
    val saldoOperativa = remember(estado, operativa) {
        operativa?.let { c -> estado.saldos.firstOrNull { it.cuentaId == c.id }?.saldoCentavos } ?: 0L
    }
    val serie = remember(historial, saldoOperativa, operativa) {
        operativa?.let { serieSaldo(historial, saldoOperativa, it.nombre, dias = 30) } ?: emptyList()
    }

    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        CardHero {
            Column(Modifier.animateContentSize()) {
                // Encabezado: rótulo + botón de conversación integrado.
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = Oro, modifier = Modifier.size(16.dp))
                        Text("DISPONIBLE", color = Oro, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                    }
                    Row(
                        Modifier
                            .clip(CircleShape)
                            .background(OroContainer)
                            .border(1.dp, Oro.copy(alpha = 0.35f), CircleShape)
                            .clickable(role = Role.Button, onClickLabel = "Conversación") { onConversacion() }
                            .padding(start = 6.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MiniOrbe(tamano = 18.dp, activo = true)
                        Text("Conversación", style = MaterialTheme.typography.labelMedium, color = OroClaro)
                    }
                }
                Spacer(Modifier.height(3.dp))

                // Monto grande animado.
                ContadorAnimado(
                    centavos = estado.disponibleUyuCentavos,
                    moneda = Moneda.UYU,
                    style = EstiloMontoHero,
                    color = if (enRojo) colores.egreso else Marfil
                )
                Box(
                    Modifier
                        .padding(top = 5.dp)
                        .height(3.dp)
                        .width(44.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Brush.horizontalGradient(listOf(OroClaro, Oro)))
                )

                // Sparkline del saldo operativo (últimos 30 días).
                if (serie.size >= 2) {
                    Spacer(Modifier.height(10.dp))
                    SparklineSaldo(serie, Modifier.fillMaxWidth().height(40.dp))
                }

                Spacer(Modifier.height(9.dp))

                // Piso intocable: fila tocable que despliega el desglose.
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClickLabel = "Ver desglose del piso") { expandido = !expandido }
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = Plata, modifier = Modifier.size(14.dp))
                    Text("Piso intocable", color = Plata, style = MaterialTheme.typography.bodySmall)
                    Text(
                        Dinero.formatear(estado.pisoIntocableUyuCentavos, Moneda.UYU),
                        color = Plata, style = MaterialTheme.typography.bodySmall.tabular, fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.weight(1f))
                    Icon(
                        Icons.Rounded.ExpandMore, contentDescription = null, tint = Plata,
                        modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = rotacion }
                    )
                }

                if (expandido) {
                    Spacer(Modifier.height(6.dp))
                    FilaDesglose("Vencimientos sin pagar", estado.vencimientosUyuCentavos, colores.vencimiento)
                    FilaDesglose("Tarjeta del ciclo", estado.tarjetaUyuCentavos, colorCategoria("Tarjeta/financiero"))
                    FilaDesglose("Margen intocable", estado.margenIntocableCentavos, Plata)
                }

                if (estado.saldos.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        estado.saldos.forEach { s -> ChipSaldo(s, colores, Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

/** Fila del desglose del piso: puntito de color + concepto + monto. */
@Composable
private fun FilaDesglose(concepto: String, centavos: Long, color: Color) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(concepto, color = Plata, style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.weight(1f))
        Text(
            Dinero.formatear(centavos, Moneda.UYU),
            color = Marfil, style = MaterialTheme.typography.bodySmall.tabular, fontWeight = FontWeight.SemiBold
        )
    }
}

/** Mini-tarjeta de saldo: cada cuenta con su rótulo y su color (UYU / USD / ahorro). */
@Composable
private fun ChipSaldo(s: SaldoVista, colores: ColoresMonetarios, modifier: Modifier = Modifier) {
    val (rotulo, color) = when {
        s.nombre.contains("ahorro", true) -> "Ahorro" to colores.ingreso
        s.moneda == Moneda.USD -> "Dólares" to OroClaro
        else -> "Operativa" to Marfil
    }
    Column(
        modifier
            .clip(RoundedCornerShape(13.dp))
            .background(CarbonAlto.copy(alpha = 0.7f))
            .bordePulido(RoundedCornerShape(13.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(color))
            Text(rotulo, color = Plata, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
        Spacer(Modifier.height(2.dp))
        Text(
            Dinero.formatear(s.saldoCentavos, s.moneda),
            color = color,
            style = MaterialTheme.typography.titleSmall.tabular,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

private val FMT_HORA = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault())

@Composable
private fun Burbuja(msg: Mensaje, cierraGrupo: Boolean, modifier: Modifier = Modifier) {
    val esUsuario = msg.autor == Autor.USUARIO
    val esSistema = msg.autor == Autor.SISTEMA
    val esAsistente = msg.autor == Autor.ASISTENTE
    val color = when (msg.autor) {
        Autor.USUARIO -> MaterialTheme.colorScheme.primary
        Autor.ASISTENTE -> MaterialTheme.colorScheme.secondaryContainer
        Autor.SISTEMA -> MaterialTheme.colorScheme.errorContainer
    }
    val forma = if (esUsuario)
        RoundedCornerShape(18.dp, 18.dp, 6.dp, 18.dp)
    else RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = if (esUsuario) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Bottom
        ) {
            // Avatar mini-orbe para Asistente.
            if (esAsistente) {
                MiniOrbe(tamano = 22.dp, activo = false, modifier = Modifier.padding(end = 8.dp))
            }
            Card(
                modifier = Modifier.widthIn(max = 300.dp).bordePulido(forma),
                shape = forma,
                colors = CardDefaults.cardColors(containerColor = color)
            ) {
                SelectionContainer {
                    Text(
                        text = msg.texto,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                        textAlign = if (esSistema) TextAlign.Center else TextAlign.Start,
                        color = if (esUsuario) MaterialTheme.colorScheme.onPrimary
                        else if (esSistema) MaterialTheme.colorScheme.onErrorContainer
                        else MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }
        // Hora discreta al cerrar un grupo de mensajes del mismo autor.
        if (cierraGrupo && msg.hora != null && !esSistema) {
            Text(
                FMT_HORA.format(msg.hora),
                style = MaterialTheme.typography.labelSmall,
                color = Plata.copy(alpha = 0.55f),
                modifier = Modifier
                    .align(if (esUsuario) Alignment.End else Alignment.Start)
                    .padding(start = if (esAsistente) 30.dp else 0.dp, top = 2.dp)
            )
        }
    }
}

/** Indicador "pensando": burbuja de Asistente con tres puntos que laten mientras espera respuesta. */
@Composable
private fun IndicadorPensando() {
    val trans = rememberInfiniteTransition(label = "pensando")
    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 2.dp)) {
        MiniOrbe(tamano = 22.dp, activo = true, modifier = Modifier.padding(end = 8.dp))
        Card(
            shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                repeat(3) { i ->
                    val a by trans.animateFloat(
                        initialValue = 0.25f, targetValue = 0.25f,
                        animationSpec = infiniteRepeatable(
                            animation = androidx.compose.animation.core.keyframes {
                                durationMillis = 900
                                0.25f at (i * 150)
                                1f at (i * 150 + 300)
                                0.25f at 900
                            }
                        ),
                        label = "punto$i"
                    )
                    Box(Modifier.size(6.dp).clip(CircleShape).background(Plata.copy(alpha = a)))
                }
            }
        }
    }
}

/** Tarjeta in-thread para confirmar (o descartar) una acción sensible, sin repetir "sí". */
@Composable
private fun PendienteCard(
    descripcion: String,
    onConfirmar: () -> Unit,
    onDescartar: () -> Unit
) {
    val haptico = rememberHaptico()
    Surface(tonalElevation = 4.dp, shadowElevation = 6.dp) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.PriorityHigh, contentDescription = null, tint = Oro, modifier = Modifier.size(20.dp))
                Text("Confirma esta acción", fontWeight = FontWeight.SemiBold, color = Oro)
                Spacer(Modifier.weight(1f))
                ChipEstado("Requiere confirmación", TonoChip.ORO)
            }
            Text(descripcion, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { haptico.rechazar(); onDescartar() },
                    modifier = Modifier.weight(1f)
                ) { Text("Descartar") }
                Button(
                    onClick = { haptico.confirmar(); onConfirmar() },
                    modifier = Modifier.weight(1f)
                ) { Text("Confirmar") }
            }
        }
    }
}

@Composable
private fun Composer(
    escuchando: Boolean,
    procesando: Boolean,
    parcial: String,
    dictado: String?,
    onDictadoConsumido: () -> Unit,
    onMic: () -> Unit,
    onEnviar: (String) -> Unit
) {
    var texto by remember { mutableStateOf("") }

    // Lo que dictas por el micrófono del chat se VUELCA al campo de texto (no se manda solo).
    // Si ya había texto, lo agrega al final. Después lo revisas y envías a mano.
    LaunchedEffect(dictado) {
        dictado?.let {
            texto = if (texto.isBlank()) it else "$texto $it"
            onDictadoConsumido()
        }
    }

    // Pulso del micrófono mientras escucha.
    val transition = rememberInfiniteTransition(label = "pulso")
    val pulso by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
        label = "escala"
    )
    val escalaMic = if (escuchando) pulso else 1f
    val haptico = rememberHaptico()

    fun enviar() {
        if (texto.isNotBlank()) { haptico.tick(); onEnviar(texto); texto = "" }
    }

    Surface(tonalElevation = 3.dp, shadowElevation = 6.dp, color = com.example.asistente.ui.theme.Carbon) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                // Mientras dicta, el campo muestra lo ya escrito + lo que va entendiendo en vivo.
                value = if (escuchando) listOf(texto, parcial).filter { it.isNotBlank() }.joinToString(" ") else texto,
                onValueChange = { if (!escuchando) texto = it },
                readOnly = escuchando,
                modifier = Modifier.weight(1f),
                placeholder = {
                    Text(if (escuchando) "Dictando… (toca el micrófono para terminar)" else "Escríbele o toca el micrófono…")
                },
                enabled = !procesando,
                shape = RoundedCornerShape(24.dp),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { enviar() }),
                trailingIcon = if (texto.isNotBlank() && !procesando && !escuchando) {
                    {
                        IconButton(onClick = { enviar() }) {
                            Icon(
                                Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Enviar",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                } else null
            )

            // Botón de micrófono grande con degradé. clip antes de clickable -> ripple circular.
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .scale(escalaMic)
                    .clip(CircleShape)
                    .background(GradienteMarca)
                    .border(1.5.dp, Oro, CircleShape)   // aro dorado reluciente
                    .clickable(
                        enabled = !procesando,
                        role = Role.Button,
                        onClickLabel = if (escuchando) "Terminar dictado" else "Dictar"
                    ) { onMic() },
                contentAlignment = Alignment.Center
            ) {
                when {
                    procesando -> CircularProgressIndicator(
                        modifier = Modifier.size(26.dp),
                        color = Oro,
                        strokeWidth = 2.5.dp
                    )
                    // Mientras escucha mostramos la onda de voz; si no, el micrófono.
                    escuchando -> Icon(
                        Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = Oro,
                        modifier = Modifier.size(28.dp)
                    )
                    else -> Icon(
                        Icons.Rounded.Mic,
                        contentDescription = null,
                        tint = Oro,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    }
}

/* =====================================================================
 *  MODO CONVERSACIÓN — pantalla inmersiva con el orbe.
 * ===================================================================== */

@Composable
private fun ConversacionView(
    escuchando: Boolean,
    procesando: Boolean,
    hablando: Boolean,
    parcial: String,
    nivel: Float,
    nivelEntrada: Float,
    onTocar: () -> Unit,
    onSalir: () -> Unit,
    modifier: Modifier = Modifier
) {
    val estado = when {
        hablando -> "Hablando…"
        procesando -> "Pensando…"
        escuchando -> "Escuchando…"
        else -> null   // en reposo no hay texto: hay un botón chico
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        // Salir del modo conversación: área táctil clara y visible (no se "come" el tap).
        Surface(
            onClick = onSalir,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(46.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Salir del modo conversación",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Orbe(
                hablando = hablando,
                escuchando = escuchando,
                procesando = procesando,
                nivel = nivel,
                nivelEntrada = nivelEntrada,
                onTocar = onTocar
            )

            // Estado con transición suave entre "Escuchando… / Pensando… / Hablando…".
            AnimatedContent(
                targetState = estado,
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
                label = "estadoConv"
            ) { txt ->
                if (txt != null) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            txt,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = OroClaro
                        )
                        if (txt == "Escuchando…") {
                            Text(
                                "Toca el orbe para cortar",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }
                    }
                } else {
                    // Botón chico para arrancar a hablar (el protagonista es el orbe).
                    FilledTonalButton(onClick = onTocar) {
                        Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("  Hablar")
                    }
                }
            }

            if (parcial.isNotBlank()) {
                Text(
                    parcial,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    color = Marfil,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }
        }
    }
}

/**
 * EL ORBE 2.0 — una esfera de ORO FUNDIDO, viva:
 *  - El NÚCLEO gira por dentro (dos remolinos contrarrotantes + una burbuja de luz que
 *    orbita), como metal líquido. Al PENSAR el remolino se acelera: se lo ve "trabajar".
 *  - La SUPERFICIE se deforma con armónicas según el volumen REAL de la voz: la de
 *    Asistente al hablar ([nivel]) y la TUYA al escuchar ([nivelEntrada], RMS del micrófono).
 *  - PARTÍCULAS doradas orbitan en una órbita ecuatorial 3D (pasan por delante y por
 *    detrás de la esfera); al pensar giran rápido, como electrones.
 *  - ANILLOS de energía emanan con los picos de voz. Halo y brillo acompañan el estado.
 *  - Conserva el "despertar" (bloom + rebote) y el "suspiro" al terminar de hablar.
 */
@Composable
private fun Orbe(
    hablando: Boolean,
    escuchando: Boolean,
    procesando: Boolean,
    nivel: Float,
    nivelEntrada: Float,
    onTocar: () -> Unit
) {
    val inf = rememberInfiniteTransition(label = "orbe")
    // Respiración: la única señal de vida en reposo.
    val breath by inf.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(3800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breath"
    )
    // Nivel de voz ACTIVO: la de Asistente al hablar, la TUYA al escuchar (RMS del micrófono).
    val nivelObjetivo = when {
        hablando -> nivel
        escuchando -> nivelEntrada
        else -> 0f
    }
    val nivelSuave by animateFloatAsState(nivelObjetivo, tween(130), label = "nivel")

    // Velocidad del remolino interno (rad/s): pensar acelera fuerte, la voz lo empuja.
    val remolinoVel by animateFloatAsState(
        targetValue = when {
            procesando -> 3.4f
            hablando -> 1.4f + nivelSuave * 1.4f
            escuchando -> 0.9f
            else -> 0.45f
        },
        animationSpec = tween(700),
        label = "remolinoVel"
    )
    // Fase acumulada del remolino: integra la velocidad frame a frame, así los cambios de
    // estado ACELERAN o FRENAN el giro sin saltos (continuidad de fase).
    var fase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var previo = 0L
        while (true) {
            withFrameNanos { ahora ->
                if (previo != 0L) fase += ((ahora - previo) / 1_000_000_000f) * remolinoVel
                previo = ahora
            }
        }
    }
    // Deformación de la superficie: ondulación líquida CONTENIDA (nunca más de ~12% del
    // radio), con la voz de Asistente al hablar y la tuya al escuchar.
    val ampObjetivo = when {
        hablando -> 0.028f + nivelSuave * 0.095f
        escuchando -> 0.015f + nivelSuave * 0.065f
        else -> 0f
    }
    val amp by animateFloatAsState(ampObjetivo, tween(280), label = "amp")
    // Brillo del halo por estado; al pensar LATE suave (sube y baja con el remolino).
    val latido = (sin(fase * 2.2f) + 1f) / 2f
    val glow = when {
        hablando -> 0.36f + nivelSuave * 0.40f
        procesando -> 0.26f + 0.12f * latido
        escuchando -> 0.28f + nivelSuave * 0.35f
        else -> 0.22f
    }

    // "Despertar": al aparecer (entrar al modo conversación) el orbe crece desde chico
    // con un rebote suave, se desvanece hacia adentro y emite un destello que blooma
    // una sola vez. Es la animación de "cobrar vida".
    var despierto by remember { mutableStateOf(false) }
    val pulso = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        despierto = true
        pulso.animateTo(1f, tween(950, easing = FastOutSlowInEasing))
    }
    val escalaDespertar by animateFloatAsState(
        if (despierto) 1f else 0.5f,
        spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessLow),
        label = "escalaDespertar"
    )
    val alphaDespertar by animateFloatAsState(
        if (despierto) 1f else 0f,
        tween(420, easing = FastOutSlowInEasing),
        label = "alphaDespertar"
    )

    // "Suspiro": al TERMINAR de hablar (hablando: true -> false) el orbe se contrae un
    // toque y vuelve suave al reposo, como exhalando. Una micro-reacción de "relajarse".
    val suspiro = remember { Animatable(1f) }
    var estabaHablando by remember { mutableStateOf(false) }
    LaunchedEffect(hablando) {
        if (estabaHablando && !hablando) {
            suspiro.animateTo(0.93f, tween(150, easing = FastOutSlowInEasing))
            suspiro.animateTo(1f, spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessLow))
        }
        estabaHablando = hablando
    }

    Box(
        modifier = Modifier
            .size(260.dp)
            .graphicsLayer {
                val s = escalaDespertar * suspiro.value
                scaleX = s
                scaleY = s
                alpha = alphaDespertar
            }
            .clickable(role = Role.Button, onClickLabel = "Hablar") { onTocar() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            // Respiración + un empujón sutil con la voz.
            val r = size.minDimension * 0.30f * (1f + 0.03f * breath + 0.02f * nivelSuave)
            // Posición de la luz (especular) arriba-izquierda: vende el volumen 3D.
            val luz = Offset(c.x - r * 0.34f, c.y - r * 0.40f)

            // --- PARTÍCULAS ORBITALES: órbita ecuatorial achatada, en dos mitades (las de
            //     atrás se dibujan antes del cuerpo; las de adelante, encima). Su velocidad
            //     viene de `fase`: al pensar orbitan rápido, como electrones. ---
            val alphaParticulas = when {
                procesando -> 0.9f
                escuchando -> 0.55f
                hablando -> 0.40f
                else -> 0.30f
            }
            fun dibujarParticulas(frente: Boolean) {
                val n = 12
                for (k in 0 until n) {
                    val velK = 0.55f + 0.13f * (k % 4)
                    val pk = fase * velK + k * 2.399f            // espaciadas en ángulo áureo
                    val elev = sin(pk)                            // -1 = atrás .. +1 = adelante
                    if ((elev >= 0f) != frente) continue
                    val prof = (elev + 1f) / 2f                   // 0 atrás, 1 adelante
                    val orbita = r * (1.28f + 0.14f * sin(pk * 0.53f + k))
                    val x = c.x + orbita * cos(pk)
                    val y = c.y + orbita * 0.42f * elev
                    val tam = (0.9f + 1.6f * prof).dp.toPx()
                    val tw = 0.55f + 0.45f * sin(pk * 2.1f + k * 1.3f)   // titileo
                    val a = (alphaParticulas * tw * (0.35f + 0.65f * prof)).coerceIn(0f, 1f)
                    if (a < 0.02f) continue
                    drawCircle(Oro.copy(alpha = a * 0.35f), radius = tam * 2.4f, center = Offset(x, y))
                    drawCircle(OroClaro.copy(alpha = a), radius = tam, center = Offset(x, y))
                }
            }
            dibujarParticulas(frente = false)

            // 1) Halo exterior (crece y brilla con la voz).
            val haloR = r * (1.9f + 0.55f * nivelSuave)
            drawCircle(
                brush = Brush.radialGradient(
                    0f to Oro.copy(alpha = 0.05f + 0.18f * glow),
                    0.6f to Oro.copy(alpha = 0.04f),
                    1f to Color.Transparent,
                    center = c, radius = haloR
                ),
                radius = haloR, center = c
            )

            // 2) Silueta FLUIDA: armónicas BAJAS dominantes (lóbulos suaves, tipo gota de
            //    mercurio; sin púas). El tiempo sale de `fase`, que es continuo para siempre:
            //    cero saltos ni "resets" de animación al cambiar de estado o de ciclo.
            val path = Path()
            val pts = 120
            val ampViva = amp + 0.006f
            for (i in 0..pts) {
                val ang = 2.0 * Math.PI * i / pts
                val def = ampViva * (
                    0.45 * sin(2 * ang - fase * 0.9) +
                        0.32 * sin(3 * ang + fase * 1.4) +
                        0.15 * sin(5 * ang - fase * 2.0) +
                        0.08 * sin(7 * ang + fase * 2.6)
                    )
                val rr = r * (1.0 + def)
                val x = c.x + (rr * cos(ang)).toFloat()
                val y = c.y + (rr * sin(ang)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()

            // 3) Relleno 3D: gradiente radial DESCENTRADO (luz -> oro -> bronce -> borde oscuro).
            drawPath(
                path,
                brush = Brush.radialGradient(
                    0.0f to OroClaro,
                    0.28f to Oro,
                    0.60f to Bronce,
                    0.86f to BronceOscuro,
                    1.0f to NegroBrillo,
                    center = luz, radius = r * 1.6f
                )
            )

            // 4) NÚCLEO DE ORO FUNDIDO + profundidad, todo clipado a la silueta.
            clipPath(path) {
                // ORO FUNDIDO: manchas suaves de luz y sombra (gradientes radiales puros, sin
                // bordes) que orbitan por dentro a distintas velocidades y radios. Producen el
                // remolino de metal líquido sin ninguna costura ni banda dura. La más brillante
                // crece con la voz. Al pensar, `fase` corre rápido y el fluido se agita.
                val vetas = listOf(
                    // (velocidad, distancia al centro, color)
                    Triple(0.90f, 0.50f, OroClaro.copy(alpha = 0.22f + 0.14f * nivelSuave)),
                    Triple(-0.62f, 0.56f, BronceOscuro.copy(alpha = 0.30f)),
                    Triple(1.35f, 0.38f, Oro.copy(alpha = 0.16f)),
                    Triple(-1.05f, 0.30f, Bronce.copy(alpha = 0.26f)),
                    Triple(0.48f, 0.62f, OroPalido.copy(alpha = 0.10f))
                )
                vetas.forEachIndexed { idx, veta ->
                    val (vel, dist, col) = veta
                    val a = fase * vel + idx * 1.9f
                    val p = Offset(c.x + r * dist * cos(a), c.y + r * dist * sin(a))
                    val rad = r * (0.48f + 0.10f * (idx % 3))
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to col, 1f to Color.Transparent,
                            center = p, radius = rad
                        ),
                        radius = rad, center = p
                    )
                }

                // 5) Sombra interior en el borde -> curvatura.
                drawCircle(
                    brush = Brush.radialGradient(
                        0.55f to Color.Transparent,
                        1.0f to Onyx.copy(alpha = 0.55f),
                        center = c, radius = r * 1.04f
                    ),
                    radius = r * 1.04f, center = c
                )
                // Brillo especular (glassy) sobre la luz.
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to Color.White.copy(alpha = 0.50f),
                        0.55f to Color.White.copy(alpha = 0.06f),
                        1f to Color.Transparent,
                        center = luz, radius = r * 0.6f
                    ),
                    radius = r * 0.6f, center = luz
                )
            }

            // Partículas de ADELANTE: pasan por encima de la esfera (cierra el efecto 3D).
            dibujarParticulas(frente = true)

            // 6) Anillos de ENERGÍA: emanan del orbe con la voz (la tuya o la de Asistente),
            //    tres ondas escalonadas que nacen en el borde y se desvanecen al expandirse.
            if (nivelSuave > 0.03f) {
                for (k in 0..2) {
                    val frac = (fase * 0.45f + k / 3f).mod(1f)
                    val a = 0.26f * nivelSuave * (1f - frac) * (1f - frac)
                    if (a > 0.01f) {
                        drawCircle(
                            color = Oro.copy(alpha = a),
                            radius = r * (1.06f + 0.95f * frac),
                            center = c,
                            style = Stroke(width = (2.2f * (1f - frac) + 0.6f).dp.toPx())
                        )
                    }
                }
            }

            // 7) Destello de "despertar": DOBLE anillo dorado que blooma una sola vez al
            //    aparecer el orbe y se desvanece. Refuerza el "cobrar vida".
            val p = pulso.value
            if (p > 0.001f && p < 0.999f) {
                drawCircle(
                    color = OroClaro.copy(alpha = 0.45f * (1f - p)),
                    radius = r * (1.05f + 1.25f * p),
                    center = c,
                    style = Stroke(width = 2.dp.toPx())
                )
                drawCircle(
                    color = Oro.copy(alpha = 0.25f * (1f - p)),
                    radius = r * (1.05f + 1.85f * p),
                    center = c,
                    style = Stroke(width = 1.2.dp.toPx())
                )
            }
        }
    }
}
