package com.example.asistente.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * El CONTRATO con Claude. Le pedimos (en el system prompt) que SIEMPRE responda
 * con un único objeto JSON con esta forma. La app lo parsea y aplica las acciones.
 *
 * 'acciones' es una lista plana y tolerante: cada acción trae un 'tipo' y solo
 * los campos que le correspondan (el resto van null). Es más simple y robusto
 * que un JSON polimórfico, y la app resuelve nombres -> ids al aplicar.
 */
@Serializable
data class RespuestaAsistente(
    // Lo que el asistente le dice al usuario (tono cercano, corto).
    val respuesta: String,
    // Acciones a aplicar sobre el ledger. Vacío si es solo consulta/charla.
    val acciones: List<AccionDto> = emptyList(),
    // true si es una acción sensible que requiere confirmación en dos pasos.
    @SerialName("requiere_confirmacion") val requiereConfirmacion: Boolean = false,
    // Resumen compacto para guardar en la ventana conversacional (24h).
    val resumen: String? = null
)

/**
 * Una acción. 'tipo' manda; los demás campos son opcionales según el tipo.
 * Tipos soportados (deben coincidir con el system prompt):
 *  - "registrar_egreso", "registrar_ingreso", "ajustar_saldo"
 *  - "girar_uyu_usd" / "girar_usd_uyu", "mover_a_ahorro"
 *  - "pagar_obligacion", "facturar_obligacion", "crear_obligacion"
 *  - "registrar_compra_credito", "ajustar_ciclo_tarjeta", "crear_lugar"
 *  - "eliminar_movimiento", "editar_movimiento", "eliminar_todos_los_movimientos"
 *  - "editar_vencimiento", "eliminar_vencimiento", "desmarcar_pago", "eliminar_obligacion"
 *  - "resetear_vencimientos", "reset_total"
 *  - "consulta" (no modifica nada; la respuesta ya está en 'respuesta')
 */
@Serializable
data class AccionDto(
    val tipo: String,

    // Cuenta destino/origen, referida por su moneda o un pedazo del nombre:
    // "UYU", "USD", "Ahorro", "Operativa"... La app la resuelve a un id.
    val cuenta: String? = null,
    val moneda: String? = null,                 // "UYU" | "USD"

    // Montos SIEMPRE en centavos (enteros). Asistente convierte pesos -> centavos.
    @SerialName("monto_centavos") val montoCentavos: Long? = null,
    @SerialName("saldo_objetivo_centavos") val saldoObjetivoCentavos: Long? = null,

    val categoria: String? = null,              // nombre de categoría sembrada
    val medio: String? = null,                  // "DEBITO" | "CREDITO"
    val lugar: String? = null,
    val zona: String? = null,                   // barrio/zona del lugar (crear_lugar)
    val concepto: String? = null,               // consumible (gas, mascota)

    // Pago / facturación de obligación.
    @SerialName("instancia_id") val instanciaId: Long? = null,

    // Corrección/baja de movimientos del ledger (eliminar_movimiento, editar_movimiento).
    @SerialName("movimiento_id") val movimientoId: Long? = null,
    // Fecha genérica AAAA-MM-DD (editar_vencimiento: nuevo vencimiento).
    val fecha: String? = null,

    // Alta de obligación (crear_obligacion).
    @SerialName("dia_vencimiento") val diaVencimiento: Int? = null,
    @SerialName("es_variable") val esVariable: Boolean? = null,
    @SerialName("intervalo_meses") val intervaloMeses: Int? = null,

    // Giro entre monedas (UYU<->USD, en cualquier sentido).
    @SerialName("monto_uyu_centavos") val montoUyuCentavos: Long? = null,
    @SerialName("monto_usd_centavos") val montoUsdCentavos: Long? = null,
    @SerialName("tipo_cambio_x100") val tipoCambioX100: Long? = null,
    val direccion: String? = null,              // "a_dolares" | "a_pesos" (para la acción "girar")

    // Compra con TARJETA DE CRÉDITO (cuotas).
    @SerialName("monto_total_centavos") val montoTotalCentavos: Long? = null,
    @SerialName("cantidad_cuotas") val cantidadCuotas: Int? = null,
    @SerialName("ciclo_inicio") val cicloInicio: String? = null,   // "AAAA-MM"

    // Ajuste de fechas FLEXIBLES de tarjeta por ciclo (ajustar_ciclo_tarjeta).
    val ciclo: String? = null,                  // "AAAA-MM" (por defecto el ciclo actual)
    val cierre: String? = null,                 // "AAAA-MM-DD"
    val vencimiento: String? = null,            // "AAAA-MM-DD"

    val observaciones: String? = null
)
