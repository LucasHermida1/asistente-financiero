package com.example.asistente.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.asistente.data.Dinero
import com.example.asistente.data.Moneda
import com.example.asistente.ui.theme.Marfil
import com.example.asistente.ui.theme.Motion
import com.example.asistente.ui.theme.Onyx
import com.example.asistente.ui.theme.Oro
import com.example.asistente.ui.theme.OroClaro
import com.example.asistente.ui.theme.OroProfundo
import com.example.asistente.ui.theme.Plata
import com.example.asistente.ui.theme.CarbonAlto
import com.example.asistente.ui.theme.tabular
import java.time.LocalDate
import java.time.format.TextStyle as JTextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

// =====================================================================
//  DONUT DE GASTOS POR CATEGORIA
// =====================================================================

data class GajoDonut(val categoria: String, val montoCentavos: Long, val color: Color)

/**
 * Donut de gastos: cada gajo es una categoria. Se pinta con un sweep animado al aparecer, tiene
 * leyenda tocable debajo y permite resaltar/filtrar una categoria tocando su gajo (o el centro
 * para limpiar). El total (o el monto de la seleccionada) va en el centro.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DonutGastos(
    gajos: List<GajoDonut>,
    totalCentavos: Long,
    seleccionada: String?,
    onGajo: (String?) -> Unit,
    modifier: Modifier = Modifier,
    tamano: Dp = 168.dp
) {
    if (gajos.isEmpty() || totalCentavos <= 0L) return

    val sweep = remember(gajos) { Animatable(0f) }
    LaunchedEffect(gajos) {
        sweep.snapTo(0f)
        sweep.animateTo(1f, tween(Motion.DATAVIZ, easing = Motion.EasingSalida))
    }

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(
                Modifier
                    .size(tamano)
                    .pointerInput(gajos) {
                        detectTapGestures { pos ->
                            val c = Offset(size.width / 2f, size.height / 2f)
                            val d = hypot((pos.x - c.x).toDouble(), (pos.y - c.y).toDouble()).toFloat()
                            val radio = minOf(size.width, size.height) / 2f
                            if (d < radio * 0.6f) {
                                onGajo(null)
                            } else if (d <= radio) {
                                // Angulo desde -90 (arriba), horario, 0..360.
                                var ang = Math.toDegrees(atan2((pos.y - c.y).toDouble(), (pos.x - c.x).toDouble())).toFloat()
                                ang = (ang + 90f + 360f) % 360f
                                var acc = 0f
                                val total = gajos.sumOf { it.montoCentavos }.toFloat()
                                for (g in gajos) {
                                    val barrido = 360f * (g.montoCentavos / total)
                                    if (ang >= acc && ang < acc + barrido) {
                                        onGajo(if (g.categoria == seleccionada) null else g.categoria)
                                        break
                                    }
                                    acc += barrido
                                }
                            }
                        }
                    }
            ) {
                val strokeBase = 22.dp.toPx()
                val strokeSel = 28.dp.toPx()
                val total = gajos.sumOf { it.montoCentavos }.toFloat()
                val gap = 2f
                var inicio = -90f
                val diam = size.minDimension - strokeSel
                val topLeft = Offset((size.width - diam) / 2f, (size.height - diam) / 2f)
                for (g in gajos) {
                    val barridoTotal = 360f * (g.montoCentavos / total)
                    val barrido = (barridoTotal - gap).coerceAtLeast(0f) * sweep.value
                    val activo = seleccionada == null || seleccionada == g.categoria
                    drawArc(
                        color = g.color.copy(alpha = if (activo) 1f else 0.30f),
                        startAngle = inicio + gap / 2f,
                        sweepAngle = barrido,
                        useCenter = false,
                        topLeft = topLeft,
                        size = Size(diam, diam),
                        style = Stroke(width = if (seleccionada == g.categoria) strokeSel else strokeBase, cap = StrokeCap.Butt)
                    )
                    inicio += barridoTotal
                }
            }
            // Centro: total o monto de la seleccionada.
            val montoCentro = if (seleccionada != null) gajos.firstOrNull { it.categoria == seleccionada }?.montoCentavos ?: totalCentavos else totalCentavos
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    Dinero.formatear(montoCentro, Moneda.UYU),
                    style = MaterialTheme.typography.titleLarge.tabular,
                    color = Marfil
                )
                Text(
                    (seleccionada ?: "gastos del ciclo").uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = Plata
                )
            }
        }

        // Leyenda tocable.
        FlowRow(
            Modifier
                .fillMaxWidth()
                .padding(top = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (g in gajos) {
                val pct = (100f * g.montoCentavos / totalCentavos).roundToInt()
                val activo = seleccionada == null || seleccionada == g.categoria
                Row(
                    Modifier
                        .clip(CircleShape)
                        .pointerInput(g.categoria, seleccionada) {
                            detectTapGestures { onGajo(if (g.categoria == seleccionada) null else g.categoria) }
                        }
                        .padding(horizontal = 2.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(g.color.copy(alpha = if (activo) 1f else 0.4f)))
                    Text(
                        "${g.categoria}  ${pct}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (activo) Marfil else Plata
                    )
                }
            }
        }
    }
}

// =====================================================================
//  ANILLO DE OBJETIVO (ahorro)
// =====================================================================

/**
 * Anillo de progreso hacia un objetivo. Primera vuelta en oro; si se supera el objetivo, una
 * segunda vuelta en oro claro con glow y un chip "Objetivo superado" debajo. El centro muestra
 * el porcentaje. Resuelve la barra desbordada del Ahorro.
 */
@Composable
fun AnilloObjetivo(
    ahorradoCentavos: Long,
    objetivoCentavos: Long,
    modifier: Modifier = Modifier,
    tamano: Dp = 148.dp
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        val p = if (objetivoCentavos > 0L) ahorradoCentavos.toFloat() / objetivoCentavos else 0f
        val animado = remember(objetivoCentavos) { Animatable(0f) }
        LaunchedEffect(p) {
            animado.animateTo(p, tween(1100, delayMillis = 150, easing = Motion.EasingSalida))
        }
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(tamano)) {
                val stroke = 14.dp.toPx()
                val diam = size.minDimension - stroke
                val topLeft = Offset((size.width - diam) / 2f, (size.height - diam) / 2f)
                val v = animado.value
                // Track.
                drawArc(
                    color = Plata.copy(alpha = 0.15f),
                    startAngle = 0f, sweepAngle = 360f, useCenter = false,
                    topLeft = topLeft, size = Size(diam, diam),
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                if (objetivoCentavos > 0L) {
                    // Primera vuelta.
                    drawArc(
                        color = Oro,
                        startAngle = -90f, sweepAngle = 360f * v.coerceAtMost(1f), useCenter = false,
                        topLeft = topLeft, size = Size(diam, diam),
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                    // Segunda vuelta (superado) + glow.
                    if (v > 1f) {
                        val extra = 360f * (v - 1f).coerceAtMost(1f)
                        drawArc(
                            color = OroClaro.copy(alpha = 0.25f),
                            startAngle = -90f, sweepAngle = extra, useCenter = false,
                            topLeft = topLeft, size = Size(diam, diam),
                            style = Stroke(width = stroke + 8.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = OroClaro,
                            startAngle = -90f, sweepAngle = extra, useCenter = false,
                            topLeft = topLeft, size = Size(diam, diam),
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (objetivoCentavos > 0L) {
                    Text("${(p * 100).roundToInt()}%", style = MaterialTheme.typography.headlineSmall.tabular, color = Marfil)
                    Text("de ${Dinero.formatear(objetivoCentavos, Moneda.UYU)}", style = MaterialTheme.typography.labelSmall, color = Plata)
                } else {
                    Text(Dinero.formatear(ahorradoCentavos, Moneda.UYU), style = MaterialTheme.typography.titleMedium.tabular, color = Marfil)
                    Text("sin objetivo fijado", style = MaterialTheme.typography.labelSmall, color = Plata)
                }
            }
        }
        if (objetivoCentavos > 0L && p > 1f) {
            ChipEstado("Objetivo superado", TonoChip.VERDE, Modifier.padding(top = 10.dp))
        }
    }
}

// =====================================================================
//  SPARKLINE DE SALDO
// =====================================================================

/**
 * Mini-grafico de linea de la evolucion del saldo. Linea suavizada con relleno degradado y un
 * punto al final. Se revela de izquierda a derecha al aparecer. El caller fija el tamano.
 */
@Composable
fun SparklineSaldo(
    puntos: List<Long>,
    modifier: Modifier = Modifier,
    color: Color = Oro
) {
    if (puntos.size < 2) return
    val progreso by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(800, easing = Motion.EasingSalida),
        label = "spark"
    )
    Canvas(modifier) {
        val minV = puntos.min().toFloat()
        val maxV = puntos.max().toFloat()
        val rango = (maxV - minV).takeIf { it > 0f } ?: 1f
        val paso = size.width / (puntos.size - 1)
        val pad = 3.dp.toPx()
        val alto = size.height - pad * 2
        fun x(i: Int) = i * paso
        fun y(v: Long) = pad + alto * (1f - (v.toFloat() - minV) / rango)

        val linea = Path()
        linea.moveTo(x(0), y(puntos[0]))
        for (i in 1 until puntos.size) {
            val px = x(i - 1); val py = y(puntos[i - 1])
            val cx = x(i); val cy = y(puntos[i])
            val mx = (px + cx) / 2f
            linea.quadraticBezierTo(mx, py, cx, cy)
        }

        clipRect(right = size.width * progreso) {
            // Relleno bajo la linea.
            val relleno = Path()
            relleno.addPath(linea)
            relleno.lineTo(x(puntos.size - 1), size.height)
            relleno.lineTo(x(0), size.height)
            relleno.close()
            drawPath(
                relleno,
                brush = Brush.verticalGradient(listOf(color.copy(alpha = 0.22f), Color.Transparent))
            )
            drawPath(linea, color = color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        }
        // Punto final.
        val fx = x(puntos.size - 1) * progreso
        if (progreso > 0.98f) {
            drawCircle(OroClaro, radius = 3.dp.toPx(), center = Offset(x(puntos.size - 1), y(puntos.last())))
        } else {
            // durante el revelado, el punto sigue el clip
            drawCircle(OroClaro, radius = 3.dp.toPx(), center = Offset(fx, y(puntos[(puntos.size - 1)])))
        }
    }
}

// =====================================================================
//  BARRA DEL CICLO (28 -> 28)
// =====================================================================

data class MarcadorCiclo(val fecha: LocalDate, val color: Color)

/**
 * Progreso del ciclo mensual (28 al 28) con marcadores de vencimientos y un cabezal "hoy".
 * Debajo, los extremos con fecha y el dia actual dentro del ciclo.
 */
@Composable
fun BarraCiclo(
    inicio: LocalDate,
    fin: LocalDate,
    hoy: LocalDate,
    marcadores: List<MarcadorCiclo>,
    modifier: Modifier = Modifier
) {
    val totalDias = ChronoUnit.DAYS.between(inicio, fin).toFloat().coerceAtLeast(1f)
    val diaActual = ChronoUnit.DAYS.between(inicio, hoy).toFloat().coerceIn(0f, totalDias)
    val fracHoy = diaActual / totalDias
    val fracAnim by animateFloatAsState(fracHoy, tween(Motion.DATAVIZ, easing = Motion.EasingSalida), label = "ciclo")

    Column(modifier.fillMaxWidth()) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(14.dp)
        ) {
            val h = 6.dp.toPx()
            val yMid = size.height / 2f
            val corner = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx(), 3.dp.toPx())
            // Track.
            drawRoundRect(
                color = CarbonAlto,
                topLeft = Offset(0f, yMid - h / 2f),
                size = Size(size.width, h),
                cornerRadius = corner
            )
            // Relleno hasta hoy.
            drawRoundRect(
                brush = Brush.horizontalGradient(listOf(OroProfundo, Oro)),
                topLeft = Offset(0f, yMid - h / 2f),
                size = Size(size.width * fracAnim, h),
                cornerRadius = corner
            )
            // Marcadores de vencimiento.
            for (m in marcadores) {
                val f = (ChronoUnit.DAYS.between(inicio, m.fecha).toFloat() / totalDias).coerceIn(0f, 1f)
                val cx = size.width * f
                drawCircle(m.color.copy(alpha = 0.20f), radius = 9.dp.toPx() / 2f * 1.8f, center = Offset(cx, yMid))
                drawCircle(m.color, radius = 5.dp.toPx() / 2f, center = Offset(cx, yMid))
            }
            // Cabezal "hoy".
            val hx = size.width * fracAnim
            drawCircle(Marfil, radius = 8.dp.toPx() / 2f, center = Offset(hx, yMid))
            drawCircle(Onyx, radius = 8.dp.toPx() / 2f, center = Offset(hx, yMid), style = Stroke(width = 1.5.dp.toPx()))
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(etiquetaFecha(inicio), style = MaterialTheme.typography.labelSmall, color = Plata)
            Text(
                "Día ${diaActual.roundToInt()} de ${totalDias.roundToInt()}",
                style = MaterialTheme.typography.labelSmall,
                color = Plata,
                fontWeight = FontWeight.SemiBold
            )
            Text(etiquetaFecha(fin), style = MaterialTheme.typography.labelSmall, color = Plata)
        }
    }
}

private fun etiquetaFecha(f: LocalDate): String {
    val mes = f.month.getDisplayName(JTextStyle.SHORT, Locale("es", "UY")).replace(".", "")
    return "${f.dayOfMonth} $mes"
}
