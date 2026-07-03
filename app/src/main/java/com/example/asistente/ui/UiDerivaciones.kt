package com.example.asistente.ui

import com.example.asistente.data.Moneda
import com.example.asistente.data.TipoMovimiento
import com.example.asistente.data.dao.MovimientoVista
import com.example.asistente.ui.components.GajoDonut
import com.example.asistente.ui.theme.Plata
import com.example.asistente.ui.theme.colorCategoria
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Derivaciones PURAS para la UI (data-viz del Home y Movimientos). Todo se calcula a partir de
 * datos que el ViewModel YA expone (estado, historial, catalogos), sin tocar la capa de datos.
 */

/**
 * Ciclo mensual [inicio, fin) que contiene [hoy], segun el dia de cobro (28 por defecto).
 * Misma regla que el filtro "Este ciclo" de Movimientos, pero devuelta como fechas para la
 * BarraCiclo. Si el dia de cobro no existe en el mes (p. ej. 30 en febrero), se recorta.
 */
fun rangoCiclo(diaCobro: Int, hoy: LocalDate = LocalDate.now()): Pair<LocalDate, LocalDate> {
    val d = minOf(diaCobro, hoy.lengthOfMonth())
    val inicio = if (hoy.dayOfMonth >= d) hoy.withDayOfMonth(d)
    else hoy.minusMonths(1).let { it.withDayOfMonth(minOf(diaCobro, it.lengthOfMonth())) }
    val fin = inicio.plusMonths(1)
    return inicio to fin
}

/**
 * Serie diaria del saldo de una cuenta en los ultimos [dias] dias (viejo -> nuevo). Parte del
 * saldo actual y camina hacia atras restando el neto de los movimientos posteriores a cada dia.
 * Devuelve exactamente [dias] puntos; el ultimo es el saldo actual.
 */
fun serieSaldo(
    historial: List<MovimientoVista>,
    saldoActualCentavos: Long,
    nombreCuenta: String,
    dias: Int = 30
): List<Long> {
    val zona = ZoneId.systemDefault()
    val hoy = LocalDate.now()
    val desde = hoy.minusDays((dias - 1).toLong())
    val movs = historial.filter { it.cuenta == nombreCuenta && it.moneda == Moneda.UYU }
    val puntos = ArrayList<Long>(dias)
    for (i in 0 until dias) {
        val dia = desde.plusDays(i.toLong())
        val finDia = dia.plusDays(1).atStartOfDay(zona).toInstant()
        val netoPosterior = movs
            .filter { !it.fechaHora.isBefore(finDia) }
            .sumOf { if (it.tipo == TipoMovimiento.INGRESO) it.monto else -it.monto }
        puntos.add(saldoActualCentavos - netoPosterior)
    }
    return puntos
}

/** Agrupa una lista de movimientos (ya filtrada) en gajos de donut: solo EGRESO UYU, top 6 + "Otros". */
fun gajosDe(movs: List<MovimientoVista>): List<GajoDonut> {
    val egresos = movs.filter { it.tipo == TipoMovimiento.EGRESO && it.moneda == Moneda.UYU }
    val porCategoria = egresos.groupBy { it.categoria ?: "Otros" }
        .mapValues { e -> e.value.sumOf { it.monto } }
        .entries.sortedByDescending { it.value }
    val top = porCategoria.take(6)
    val resto = porCategoria.drop(6)
    val gajos = top.map { GajoDonut(it.key, it.value, colorCategoria(it.key)) }.toMutableList()
    if (resto.isNotEmpty()) {
        gajos.add(GajoDonut("Otros", resto.sumOf { it.value }, Plata))
    }
    return gajos.filter { it.montoCentavos > 0 }
}

/** Gajos de gasto por categoria en la ventana [desde, hasta). */
fun gajosDeGastos(movs: List<MovimientoVista>, desde: Instant, hasta: Instant): List<GajoDonut> {
    val enRango = movs.filter { !it.fechaHora.isBefore(desde) && it.fechaHora.isBefore(hasta) }
    return gajosDe(enRango)
}
