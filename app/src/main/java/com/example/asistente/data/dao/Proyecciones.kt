package com.example.asistente.data.dao

import androidx.room.Embedded
import com.example.asistente.data.EstadoInstancia
import com.example.asistente.data.Lugar
import com.example.asistente.data.MedioPago
import com.example.asistente.data.Moneda
import com.example.asistente.data.TipoMovimiento
import java.time.Instant
import java.time.LocalDate

/* Clases "de proyección": no son entidades (no tienen tabla). Son el molde
 * donde Room vuelca el resultado de queries que devuelven columnas calculadas.
 * Room mapea por nombre de columna -> nombre de propiedad. */

/** Saldo derivado de una cuenta (saldoInicial + Σ ingresos − Σ egresos). */
data class SaldoCuenta(
    val cuentaId: Long,
    val nombre: String,
    val moneda: Moneda,
    val saldo: Long            // centavos
)

/** Total acumulado por categoría en un rango (para "cuánto gasté en comida"). */
data class TotalPorCategoria(
    val categoriaId: Long?,
    val categoria: String?,
    val total: Long            // centavos
)

/**
 * Un vencimiento "rico" para la pantalla: la instancia + el tipo (de su plantilla)
 * y la categoría ya resuelta. obligacionId null = ocasional (cargado a mano sin plantilla).
 */
data class VencimientoDetalle(
    val instanciaId: Long,
    val obligacionId: Long?,
    val concepto: String,
    val monto: Long?,              // null = sin facturar (variable)
    val moneda: Moneda,
    val fechaVencimiento: LocalDate,
    val estado: EstadoInstancia,
    val esVariable: Boolean,       // de la plantilla (0 si es ocasional)
    val categoria: String?
)

/**
 * Una instancia de vencimiento de un ciclo YA PASADO, con su periodo, para la sección
 * "Ciclos anteriores": ver, p. ej., cuánto era el alquiler en junio y si quedó pago.
 */
data class VencimientoHistorial(
    val periodo: String,           // "YYYY-MM" del ciclo
    val concepto: String,
    val monto: Long?,
    val moneda: Moneda,
    val fechaVencimiento: LocalDate,
    val estado: EstadoInstancia,
    val categoria: String?
)

/** Un lugar con estadísticas derivadas del ledger (para el mini-CRM de Lugares). */
data class LugarConStats(
    @Embedded val lugar: Lugar,
    val visitas: Int,              // cantidad de egresos con este lugar
    val totalGastado: Long,        // centavos (suma de egresos)
    val ultimaVisita: Instant?     // fecha del último egreso, null si nunca fuiste
)

/** Una fila del historial, ya con nombres de cuenta y categoría resueltos. */
data class MovimientoVista(
    val id: Long,
    val fechaHora: Instant,
    val tipo: TipoMovimiento,
    val monto: Long,           // centavos
    val moneda: Moneda,
    val medio: MedioPago,
    val cuenta: String?,
    val categoria: String?,
    val lugar: String?,
    val observaciones: String?
)
