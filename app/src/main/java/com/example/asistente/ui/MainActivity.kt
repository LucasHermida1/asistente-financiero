package com.example.asistente.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.asistente.ui.components.BarraNavegacionAsistente
import com.example.asistente.ui.components.DialogoConfirmacion
import com.example.asistente.ui.components.FabAsistente
import com.example.asistente.ui.components.ItemNav
import com.example.asistente.ui.components.MarcaAsistente
import com.example.asistente.ui.screens.AhorroScreen
import com.example.asistente.ui.screens.AjustesScreen
import com.example.asistente.ui.screens.AsistenteScreen
import com.example.asistente.ui.screens.CargarScreen
import com.example.asistente.ui.screens.HistorialScreen
import com.example.asistente.ui.screens.LugaresScreen
import com.example.asistente.ui.screens.TarjetaScreen
import com.example.asistente.ui.screens.VencimientosScreen
import com.example.asistente.ui.theme.AsistenteTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Edge-to-edge: la ventana NO se redimensiona con el teclado; los insets
        // (incluido el del teclado) los maneja Compose. Forzamos estilo "dark" en ambas
        // barras (la app es siempre onyx) -> íconos claros aunque el sistema esté en claro.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        setContent {
            AsistenteTheme {
                val vm: AsistenteViewModel = viewModel()
                AppRoot(vm)
            }
        }
    }
}

// 'etiqueta' es el rótulo CORTO del nav inferior; 'titulo' es el nombre COMPLETO que va
// arriba (la barra de título no se abrevia).
private data class Seccion(val etiqueta: String, val titulo: String, val icono: ImageVector)

// Tabs inferiores (6). Se deslizan de lado a lado (HorizontalPager). Config va en el
// engranaje de arriba y "Cargar a mano" en el FAB: ambos abren como pantalla aparte.
private val tabs = listOf(
    Seccion("Home", "Home", Icons.Rounded.GraphicEq),
    Seccion("Vencen", "Vencimientos", Icons.Rounded.CalendarMonth),
    Seccion("Movim.", "Movimientos", Icons.AutoMirrored.Rounded.ReceiptLong),
    Seccion("Tarjetas", "Tarjetas", Icons.Rounded.CreditCard),
    Seccion("Lugares", "Lugares", Icons.Rounded.Place),
    Seccion("Ahorro", "Ahorro", Icons.Rounded.Savings)
)
private const val TAB_MOVIMIENTOS = 2

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppRoot(vm: AsistenteViewModel) {
    val snackbar = remember { SnackbarHostState() }
    val aviso by vm.aviso.collectAsStateWithLifecycle()
    // Modo conversación (orbe) = inmersión total: se ocultan las barras de la app.
    val inmersivo by vm.modoConversacion.collectAsStateWithLifecycle()
    val bienvenida by vm.mostrarBienvenida.collectAsStateWithLifecycle()
    val enModoDev by vm.modoDev.collectAsStateWithLifecycle()

    val pager = rememberPagerState(pageCount = { tabs.size })
    val scope = rememberCoroutineScope()
    // Pantallas "aparte" que tapan el pager: null | "ajustes" | "cargar".
    var overlay by rememberSaveable { mutableStateOf<String?>(null) }

    // ¿Teclado abierto? Cuando lo está, ocultamos la barra de navegación: si no, su alto se
    // sumaría bajo el teclado y el campo de texto quedaría "flotando" demasiado arriba.
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    val tecladoAbierto by remember(imeInsets, density) {
        derivedStateOf { imeInsets.getBottom(density) > 0 }
    }

    LaunchedEffect(aviso) {
        aviso?.let {
            snackbar.showSnackbar(it)
            vm.limpiarAviso()
        }
    }

    // Permiso de notificaciones (Android 13+): se pide una vez al abrir, para que los recordatorios
    // puedan postear. Si lo niega, las alarmas igual se agendan; simplemente no aparecen las notis.
    val context = LocalContext.current
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Atrás: primero cierra Config/Cargar; si no, vuelve al Home; si ya estás en Home, sale de la app.
    BackHandler(enabled = overlay != null || pager.currentPage != 0) {
        if (overlay != null) overlay = null
        else scope.launch { pager.animateScrollToPage(0) }
    }

    val titulo = when (overlay) {
        "ajustes" -> "Config"
        "cargar" -> "Cargar a mano"
        else -> tabs[pager.currentPage].titulo
    }
    // El ícono del logo ACOMPAÑA la sección donde estás (cambia al navegar).
    val iconoActual = when (overlay) {
        "ajustes" -> Icons.Rounded.Settings
        "cargar" -> Icons.Rounded.Add
        else -> tabs[pager.currentPage].icono
    }

    Scaffold(
        topBar = {
            // En conversación se colapsa (inmersión total del orbe).
            AnimatedVisibility(visible = !inmersivo) {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                            MarcaAsistente(tamano = 32.dp, icono = iconoActual)
                            Text(titulo, style = MaterialTheme.typography.titleLarge)
                            if (enModoDev) BadgeDev()
                        }
                    },
                    navigationIcon = {
                        // Flecha de "volver" cuando estás en Config o Cargar.
                        if (overlay != null) {
                            IconButton(onClick = { overlay = null }) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                            }
                        }
                    },
                    actions = {
                        if (overlay == null) {
                            IconButton(onClick = { overlay = "ajustes" }) {
                                Icon(Icons.Rounded.Settings, contentDescription = "Config")
                            }
                        }
                    }
                )
            }
        },
        bottomBar = {
            AnimatedVisibility(visible = !inmersivo && overlay == null && !tecladoAbierto) {
                BarraNavegacionAsistente(
                    items = tabs.map { ItemNav(it.etiqueta, it.icono) },
                    seleccionado = pager.currentPage,
                    onSeleccion = { scope.launch { pager.animateScrollToPage(it) } }
                )
            }
        },
        floatingActionButton = {
            // En Movimientos, un "+" para cargar a mano.
            if (overlay == null && pager.currentPage == TAB_MOVIMIENTOS) {
                FabAsistente(Icons.Rounded.Add, "Cargar a mano", onClick = { overlay = "cargar" })
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        // padding + consumeWindowInsets: el Scaffold ya inseta por las barras del sistema; al
        // CONSUMIRLO, el imePadding() de las pantallas no vuelve a sumar el alto de la barra de
        // navegación, así el campo de texto queda pegado al teclado (no flotando arriba).
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            // El pager SIEMPRE está montado: así no se pierde la página ni el estado de cada
            // pantalla (búsqueda, filtros) al abrir Config/Cargar.
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
                // No se desliza en conversación (el orbe ocupa todo) ni con un overlay abierto.
                userScrollEnabled = !inmersivo && overlay == null
            ) { page ->
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        // Paralaje sutil + fade al deslizar entre pestañas.
                        val off = (pager.currentPage - page) + pager.currentPageOffsetFraction
                        alpha = 1f - 0.25f * kotlin.math.abs(off).coerceIn(0f, 1f)
                        translationX = -off * 24.dp.toPx() * 0.15f
                    }
                ) {
                    when (page) {
                        0 -> AsistenteScreen(vm)
                        1 -> VencimientosScreen(vm)
                        2 -> HistorialScreen(vm)
                        3 -> TarjetaScreen(vm)
                        4 -> LugaresScreen(vm)
                        else -> AhorroScreen(vm)
                    }
                }
            }
            // Overlay opaco por encima (Config / Cargar a mano).
            if (overlay != null) {
                Surface(Modifier.fillMaxSize()) {
                    when (overlay) {
                        "ajustes" -> AjustesScreen(vm)
                        "cargar" -> CargarScreen(vm)
                    }
                }
            }
        }
    }

    // Bienvenida del primer arranque (no carga la demo sola): cargar ejemplo o empezar limpio.
    if (bienvenida) {
        DialogoConfirmacion(
            titulo = "¡Bienvenido!",
            mensaje = "¿Cargo datos de EJEMPLO para que explores la app, o empezamos de cero con tu " +
                "información real? Lo puedes cambiar después desde Config.",
            textoConfirmar = "Cargar ejemplo",
            textoCancelar = "Empezar de cero",
            onConfirmar = { vm.cargarDemoInicial() },
            onCancelar = { vm.empezarLimpio() }
        )
    }
}

/** Píldora "DEV" en la barra superior: recordatorio siempre visible de que estás en el sandbox. */
@Composable
private fun BadgeDev() {
    Box(
        modifier = Modifier
            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(
            "DEV",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimary
        )
    }
}
