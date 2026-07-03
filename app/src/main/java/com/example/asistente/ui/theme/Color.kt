package com.example.asistente.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/* =====================================================================
 *  Paleta de Asistente — "Esmoquin" (tuxedo).
 *  Ónix negro + marfil (camisa) + oro champagne (gemelos/moño). Sobrio,
 *  elegante y con terminaciones relucientes. Tema fijo (siempre oscuro).
 * ===================================================================== */

val Onyx = Color(0xFF0A0A0C)        // fondo, negro profundo
val Carbon = Color(0xFF141417)      // superficies (tarjetas)
val CarbonAlto = Color(0xFF1C1C21)  // superficies elevadas / variantes
val Marfil = Color(0xFFF5F5F2)      // texto principal (blanco camisa)
val Plata = Color(0xFFB7B7BD)       // texto secundario
val Oro = Color(0xFFC9A24A)         // acento oro champagne
val OroClaro = Color(0xFFE6C766)    // brillo/realce dorado
val NegroBrillo = Color(0xFF2C2C32) // tope de los degradés "pulidos"

// --- Ramp de oro extendida (estados secundarios y detalles metalicos) ---
val OroProfundo = Color(0xFF8A6D2F)   // oro apagado, estados secundarios / tracks
val OroPalido = Color(0xFFF0DBA6)     // realce suave (ya usado como onPrimaryContainer)
val Bronce = Color(0xFF7A5E22)        // el bronce del relleno del Orbe, ahora token oficial
val BronceOscuro = Color(0xFF2E2814)  // sombra del bronce

// --- Containers tonales (fondo/frente) para chips de estado y badges ---
val VerdeContainer = Color(0xFF16281D); val VerdeOn = Color(0xFFA8DDBC)
val RojoContainer = Color(0xFF33171A); val RojoOn = Color(0xFFE8A3AA)
val OroContainer = Color(0xFF2A2214); val OroOn = OroClaro
val NeutroContainer = Color(0xFF1F1F25); val NeutroOn = Plata

/**
 * Colores por categoria de GASTO — jewel tones desaturados, armonicos con el oro y
 * distinguibles entre si sobre Onyx. La clave es el nombre EXACTO de la categoria sembrada.
 * Se usan en el donut de gastos, los badges de categoria y los puntitos de leyenda.
 */
val ColoresCategoria: Map<String, Color> = mapOf(
    "Vivienda" to Color(0xFFD4A15A),           // ambar (pariente del oro)
    "Servicios" to Color(0xFF7A9CC6),          // azul acero
    "Transporte" to Color(0xFF5FA8A0),         // teal
    "Comida" to Color(0xFFC97B5A),             // terracota
    "Super" to Color(0xFF9BAF6B),              // oliva
    "Ocio/extra" to Color(0xFFC287B5),         // magenta apagado
    "Mascota" to Color(0xFFD98E8A),            // coral
    "Salud/actividad" to Color(0xFF77C2A0),    // menta
    "Fijos personales" to Color(0xFF9E93C9),   // lavanda
    "Hogar" to Color(0xFFC9B79A),              // arena
    "Tributos" to Color(0xFF8C99A8),           // gris azulado
    "Tarjeta/financiero" to Color(0xFFC08552), // cobre
    "Ahorro" to Color(0xFF6FBF8A)              // verde ingreso (semantica)
)

/** Color de una categoria; fallback Plata si no esta mapeada o es nula. */
fun colorCategoria(nombre: String?): Color = ColoresCategoria[nombre] ?: Plata

val EsquemaEsmoquin = darkColorScheme(
    primary = Oro,
    onPrimary = Color(0xFF1A1408),
    primaryContainer = Color(0xFF3A2E12),
    onPrimaryContainer = Color(0xFFF0DBA6),
    secondary = Color(0xFFC9CDD3),          // platino
    onSecondary = Color(0xFF1A1A1E),
    secondaryContainer = Color(0xFF2A2A30),
    onSecondaryContainer = Color(0xFFE6E8EC),
    tertiary = OroClaro,
    onTertiary = Color(0xFF1A1408),
    tertiaryContainer = Color(0xFF3A2E12),
    onTertiaryContainer = Color(0xFFF0DBA6),
    background = Onyx,
    onBackground = Marfil,
    surface = Carbon,
    onSurface = Marfil,
    surfaceVariant = CarbonAlto,
    onSurfaceVariant = Plata,
    // Contenedores con escalón de profundidad (los usan diálogos, menús, chips de M3).
    surfaceContainerLowest = Color(0xFF0C0C0F),
    surfaceContainerLow = Color(0xFF131316),
    surfaceContainer = Color(0xFF17171B),
    surfaceContainerHigh = Color(0xFF1F1F25),
    surfaceContainerHighest = Color(0xFF26262C),
    // Bordes SUTILES: el input en reposo apenas se insinúa; el foco lo marca el oro (primary).
    outline = Color(0xFF3D3D47),
    outlineVariant = Color(0xFF27272D),
    error = Color(0xFFE06C75),
    onError = Color(0xFF2A0A0D),
    errorContainer = Color(0xFF4A1A1F),
    onErrorContainer = Color(0xFFF6C9CD)
)

/** Colores semánticos de dinero (entra / sale / vence). */
data class ColoresMonetarios(
    val ingreso: Color,
    val egreso: Color,
    val vencimiento: Color
)

val MonetariosEsmoquin = ColoresMonetarios(
    ingreso = Color(0xFF6FBF8A),
    egreso = Color(0xFFE06C75),
    vencimiento = Oro
)

/** Se proveen desde AsistenteTheme. */
val LocalColoresMonetarios = staticCompositionLocalOf { MonetariosEsmoquin }

/** Colores de dinero del tema actual (ingreso / egreso / vencimiento). */
@Composable
fun coloresMonetarios(): ColoresMonetarios = LocalColoresMonetarios.current
