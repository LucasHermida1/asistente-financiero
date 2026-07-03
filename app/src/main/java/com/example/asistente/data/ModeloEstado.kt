package com.example.asistente.data

import java.time.LocalDate
import java.time.YearMonth

/**
 * Vistas DERIVADAS del estado financiero. No son entidades: se arman al vuelo
 * desde el ledger y las obligaciones. Esto es lo que la app le manda a Claude
 * como "estado actual" en cada interacción (la capa 1 de contexto).
 */

/** Un saldo de cuenta listo para mostrar/mandar. */
data class SaldoVista(
    val cuentaId: Long,
    val nombre: String,
    val moneda: Moneda,
    val saldoCentavos: Long
)

/** Un vencimiento próximo (instancia de obligación sin pagar). */
data class VencimientoVista(
    val instanciaId: Long,
    val concepto: String,
    val montoCentavos: Long?,        // null si todavía no se facturó
    val moneda: Moneda,
    val fechaVencimiento: LocalDate,
    val estado: EstadoInstancia
)

/** Resumen de la tarjeta de un ciclo, derivado de las cuotas/compras. */
data class ResumenTarjeta(
    val ciclo: YearMonth,
    val totalUyuCentavos: Long,
    val totalUsdCentavos: Long,
    // Fechas del ciclo (flexibles): override del usuario o cálculo por defecto. Null si no se resolvieron.
    val cierre: LocalDate? = null,
    val vencimiento: LocalDate? = null,
    // Cada moneda del resumen se paga por separado.
    val pagadoUyu: Boolean = false,
    val pagadoUsd: Boolean = false
)

/**
 * Las fechas (flexibles, por ciclo) de cierre/vencimiento de la tarjeta. Cada mes
 * caen un día distinto. 'esOverride' = true si las fijó el usuario; false si son la
 * estimación por los días fijos de config.
 */
data class FechasCicloTarjeta(
    val ciclo: YearMonth,
    val cierre: LocalDate,
    val vencimiento: LocalDate,
    val esOverride: Boolean
)

/** Una línea del resumen de tarjeta de un ciclo: qué compra aporta y qué cuota. */
data class CuotaCiclo(
    val concepto: String,
    val cuotaActual: Int,          // 1-based (la "2" de "cuota 2 de 6")
    val cuotas: Int,               // total de cuotas (la "6")
    val montoCuotaCentavos: Long,
    val moneda: Moneda,
    val esUnico: Boolean           // pago único (1 cuota): se muestra distinto
)

/** Detalle completo de un ciclo de tarjeta: para "entrar al ciclo y ver qué debo". */
data class DetalleCicloTarjeta(
    val ciclo: YearMonth,
    val totalUyuCentavos: Long,
    val totalUsdCentavos: Long,
    val cierre: LocalDate,
    val vencimiento: LocalDate,
    val items: List<CuotaCiclo>
)

/**
 * El "estado actual" completo. saldos + piso intocable + disponible +
 * próximos vencimientos. La precisión vive acá (en el ledger), no en la
 * charla con Claude.
 */
data class EstadoFinanciero(
    val saldos: List<SaldoVista>,
    val pisoIntocableUyuCentavos: Long,
    val disponibleUyuCentavos: Long,
    val proximosVencimientos: List<VencimientoVista>,
    val resumenTarjeta: ResumenTarjeta?,
    // Proyección de la tarjeta: el ciclo actual y los próximos (lo que vas a deber).
    val proyeccionTarjeta: List<ResumenTarjeta>,
    // Fechas de cierre/vencimiento de la tarjeta para el ciclo actual y los próximos
    // (flexibles: cada mes cambian). Para que Asistente responda "cuándo es el próximo cierre".
    val ciclosTarjeta: List<FechasCicloTarjeta> = emptyList(),
    val tipoCambioX100: Long,
    // Desglose del piso para que Asistente razone (y la UI lo muestre):
    val vencimientosUyuCentavos: Long = 0,   // vencimientos sin pagar, en pesos (USD convertido)
    val tarjetaUyuCentavos: Long = 0,        // resumen de tarjeta del ciclo, en pesos
    val margenIntocableCentavos: Long = 0,   // colchón fijo extra (config)
    // Ahorro YA hecho este ciclo (lo que entró a Ahorro sin contar anclajes). Si es 0,
    // Asistente sugiere cuánto mandar a ahorro.
    val ahorroCicloCentavos: Long = 0
)
