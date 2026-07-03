package com.example.asistente.data

import androidx.room.ColumnInfo
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.example.asistente.data.dao.CatalogoDao
import com.example.asistente.data.dao.CicloTarjetaDao
import com.example.asistente.data.dao.CompraCreditoDao
import com.example.asistente.data.dao.CuentaDao
import com.example.asistente.data.dao.InteraccionDao
import com.example.asistente.data.dao.MovimientoDao
import com.example.asistente.data.dao.ObligacionDao
import com.example.asistente.data.dao.PreferenciasDao
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/* =====================================================================
 *  ASISTENTE — Modelo de datos (Room)
 *
 *  Convenciones que valen para TODO el archivo:
 *   - El dinero se guarda como Long en CENTAVOS (2.143,00 -> 214300).
 *     Nunca Double: evita errores de redondeo de punto flotante.
 *   - El tipo de cambio se guarda como Long x100 (40,00 -> 4000),
 *     leído como "UYU por 1 USD".
 *   - Momentos exactos -> Instant. Días/vencimientos -> LocalDate.
 *     Ciclos mensuales -> YearMonth.
 *   - Las bajas son lógicas (activa = false), no se borran filas.
 * ===================================================================== */


/* ---------------------------------------------------------------------
 *  1) ENUMS
 * ------------------------------------------------------------------- */

enum class TipoCategoria { GASTO, INGRESO }

enum class TipoCuenta { DEBITO, AHORRO }

enum class Moneda { UYU, USD }

// El ledger se reduce a INGRESO/EGRESO a propósito (ver nota en Movimiento).
enum class TipoMovimiento { INGRESO, EGRESO }

enum class MedioPago { DEBITO, CREDITO }

enum class TipoRecurrencia { MENSUAL, CADA_N_MESES }

enum class EstadoInstancia { PENDIENTE, FACTURADA, PAGADA, OMITIDA }

enum class TipoInteraccion { ACCION, CONSULTA, DIALOGO }

enum class Importancia { NORMAL, ALTA }

enum class EstadoInteraccion { EJECUTADA, PENDIENTE_CONFIRMACION, CONFIRMADA, DESCARTADA }


/* ---------------------------------------------------------------------
 *  2) TYPE CONVERTERS
 *     SQLite solo entiende primitivos; estas funciones le enseñan a Room
 *     a traducir enums, Instant, LocalDate y YearMonth. Se registran una
 *     sola vez en AppDatabase con @TypeConverters.
 * ------------------------------------------------------------------- */

class Converters {

    // ---- Tiempos ----
    @TypeConverter fun instantToLong(v: Instant?): Long? = v?.toEpochMilli()
    @TypeConverter fun longToInstant(v: Long?): Instant? = v?.let { Instant.ofEpochMilli(it) }

    @TypeConverter fun localDateToString(v: LocalDate?): String? = v?.toString()
    @TypeConverter fun stringToLocalDate(v: String?): LocalDate? = v?.let { LocalDate.parse(it) }

    @TypeConverter fun yearMonthToString(v: YearMonth?): String? = v?.toString()
    @TypeConverter fun stringToYearMonth(v: String?): YearMonth? = v?.let { YearMonth.parse(it) }

    // ---- Enums (un par por enum: Room necesita firmas concretas) ----
    @TypeConverter fun fromTipoCategoria(v: TipoCategoria): String = v.name
    @TypeConverter fun toTipoCategoria(v: String): TipoCategoria = TipoCategoria.valueOf(v)

    @TypeConverter fun fromTipoCuenta(v: TipoCuenta): String = v.name
    @TypeConverter fun toTipoCuenta(v: String): TipoCuenta = TipoCuenta.valueOf(v)

    @TypeConverter fun fromMoneda(v: Moneda): String = v.name
    @TypeConverter fun toMoneda(v: String): Moneda = Moneda.valueOf(v)

    @TypeConverter fun fromTipoMovimiento(v: TipoMovimiento): String = v.name
    @TypeConverter fun toTipoMovimiento(v: String): TipoMovimiento = TipoMovimiento.valueOf(v)

    @TypeConverter fun fromMedioPago(v: MedioPago): String = v.name
    @TypeConverter fun toMedioPago(v: String): MedioPago = MedioPago.valueOf(v)

    @TypeConverter fun fromTipoRecurrencia(v: TipoRecurrencia): String = v.name
    @TypeConverter fun toTipoRecurrencia(v: String): TipoRecurrencia = TipoRecurrencia.valueOf(v)

    @TypeConverter fun fromEstadoInstancia(v: EstadoInstancia): String = v.name
    @TypeConverter fun toEstadoInstancia(v: String): EstadoInstancia = EstadoInstancia.valueOf(v)

    @TypeConverter fun fromTipoInteraccion(v: TipoInteraccion): String = v.name
    @TypeConverter fun toTipoInteraccion(v: String): TipoInteraccion = TipoInteraccion.valueOf(v)

    @TypeConverter fun fromImportancia(v: Importancia): String = v.name
    @TypeConverter fun toImportancia(v: String): Importancia = Importancia.valueOf(v)

    @TypeConverter fun fromEstadoInteraccion(v: EstadoInteraccion): String = v.name
    @TypeConverter fun toEstadoInteraccion(v: String): EstadoInteraccion = EstadoInteraccion.valueOf(v)
}


/* ---------------------------------------------------------------------
 *  3) ENTIDADES
 * ------------------------------------------------------------------- */

/** Categorías de gasto e ingreso. Lista cerrada y sembrada al iniciar. */
@Entity(tableName = "categorias")
data class Categoria(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nombre: String,
    val tipo: TipoCategoria,
    val activa: Boolean = true
)

/**
 * Baldes de dinero: Operativa UYU, Operativa USD, Ahorro.
 * La tarjeta NO es cuenta (se maneja con CompraCredito + instancias).
 * El saldo actual NO se guarda: se DERIVA = saldoInicial + Σ INGRESO − Σ EGRESO.
 */
@Entity(tableName = "cuentas")
data class Cuenta(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nombre: String,
    val tipo: TipoCuenta,
    val moneda: Moneda,
    val saldoInicial: Long = 0,      // centavos
    val activa: Boolean = true
)

/** Mini-CRM de lugares. 'categoria' acá es libre (parrilla, heladería, bar...). */
@Entity(tableName = "lugares")
data class Lugar(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nombre: String,
    val zona: String? = null,
    val costoTipico: Long? = null,   // centavos
    val moneda: Moneda = Moneda.UYU,
    val categoria: String? = null,
    val notas: String? = null,
    val activa: Boolean = true
)

/**
 * Consumibles reactivos (gas, comida de mascota). NO son obligaciones:
 * no vencen, se compran cuando se acaban. Sirven para responder
 * "¿cuánto me duró?" = diferencia de fechas entre las dos últimas compras
 * de movimientos con este conceptoId.
 */
@Entity(
    tableName = "conceptos_consumo",
    foreignKeys = [
        ForeignKey(
            entity = Categoria::class,
            parentColumns = ["id"],
            childColumns = ["categoriaId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("categoriaId")]
)
data class ConceptoConsumo(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nombre: String,
    val categoriaId: Long,
    val notas: String? = null,
    val activa: Boolean = true
)

/**
 * PLANTILLA de una obligación recurrente (alquiler, luz, internet, tributos...).
 *  - Fijas: esVariable = false, montoEstimado lleva el monto real.
 *  - Variables (luz, tarjeta): esVariable = true, el monto se conoce al facturar.
 * Cambiar montoEstimado es una acción "sensible" -> requiere confirmación.
 */
@Entity(
    tableName = "obligaciones",
    foreignKeys = [
        ForeignKey(
            entity = Categoria::class,
            parentColumns = ["id"],
            childColumns = ["categoriaId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("categoriaId")]
)
data class Obligacion(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val concepto: String,
    val categoriaId: Long,
    val moneda: Moneda,
    val montoEstimado: Long? = null,        // centavos; null/promedio si es variable
    val esVariable: Boolean = false,
    val tipoRecurrencia: TipoRecurrencia = TipoRecurrencia.MENSUAL,
    val diaVencimiento: Int,                // día típico del mes (1-31)
    val intervaloMeses: Int? = null,        // solo para CADA_N_MESES (tributos = 2)
    val activa: Boolean = true
)

/**
 * OCURRENCIA concreta de una obligación en un ciclo (el vencimiento real).
 *  - 'concepto' se denormaliza para sobrevivir si se borra la plantilla.
 *  - obligacionId es null en las ANTICIPADAS/one-off cargadas a mano.
 *  - El RESUMEN DE TARJETA se modela como DOS instancias por ciclo
 *    (una moneda UYU y otra USD, mismo periodo y vencimiento), pagables
 *    por separado. Su monto se deriva de CompraCredito o se reconcilia
 *    con el resumen real del banco.
 */
@Entity(
    tableName = "obligacion_instancias",
    foreignKeys = [
        ForeignKey(
            entity = Obligacion::class,
            parentColumns = ["id"],
            childColumns = ["obligacionId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("obligacionId"), Index("periodo"), Index("fechaVencimiento")]
)
data class ObligacionInstancia(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val obligacionId: Long? = null,
    val concepto: String,
    val periodo: YearMonth,
    val monto: Long? = null,                // centavos; null hasta que se factura
    val moneda: Moneda,
    val fechaVencimiento: LocalDate,
    val estado: EstadoInstancia = EstadoInstancia.PENDIENTE,
    val notas: String? = null
)

/**
 * Compras de crédito, incluidas las CUOTAS (sin interés en v1).
 *  - cantidadCuotas = 1 es un pago único de crédito.
 *  - montoCuota = montoTotal / cantidadCuotas.
 *  - La cuota k (0..cantidadCuotas-1) cae en cicloInicio.plusMonths(k).
 *  - El resumen de la tarjeta de un ciclo NO se guarda: se DERIVA sumando
 *    las cuotas activas en ese ciclo (por moneda) + las compras de un solo pago.
 */
@Entity(
    tableName = "compras_credito",
    foreignKeys = [
        ForeignKey(
            entity = Categoria::class,
            parentColumns = ["id"],
            childColumns = ["categoriaId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("categoriaId"), Index("cicloInicio")]
)
data class CompraCredito(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val concepto: String,
    val montoTotal: Long,                   // centavos
    val moneda: Moneda,
    val cantidadCuotas: Int = 1,
    val cicloInicio: YearMonth,             // ciclo del primer resumen donde aparece
    val fechaCompra: LocalDate,
    val categoriaId: Long,
    val observaciones: String? = null
)

/**
 * EL LEDGER. Cada fila toca UNA cuenta con UN signo (lo da 'tipo').
 * Saldo de una cuenta = saldoInicial + Σ INGRESO − Σ EGRESO.  (una sola query)
 *
 * Casos especiales, todos reducidos a INGRESO/EGRESO para que la fórmula
 * de saldo no tenga ramas:
 *  - Ajuste de saldo ("hoy tengo 35.000"): se calcula la diferencia contra
 *    el saldo derivado y se inserta un INGRESO o EGRESO con esAjuste = true.
 *  - Transferencia / giro UYU->USD: DOS filas ligadas por 'grupoId'
 *    (un EGRESO en la cuenta origen + un INGRESO en la destino). En la pata
 *    del giro va 'tipoCambio'. El destino USD suele ser puro pasaje.
 *  - Pago de obligación: EGRESO con 'obligacionInstanciaId' apuntando a la
 *    instancia que salda (y se marca esa instancia como PAGADA).
 */
@Entity(
    tableName = "movimientos",
    foreignKeys = [
        ForeignKey(entity = Cuenta::class, parentColumns = ["id"], childColumns = ["cuentaId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = Categoria::class, parentColumns = ["id"], childColumns = ["categoriaId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = ConceptoConsumo::class, parentColumns = ["id"], childColumns = ["conceptoId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = Lugar::class, parentColumns = ["id"], childColumns = ["lugarId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = ObligacionInstancia::class, parentColumns = ["id"], childColumns = ["obligacionInstanciaId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = CompraCredito::class, parentColumns = ["id"], childColumns = ["compraCreditoId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [
        Index("cuentaId"), Index("categoriaId"), Index("conceptoId"),
        Index("lugarId"), Index("obligacionInstanciaId"), Index("compraCreditoId"),
        Index("grupoId"), Index("fechaHora")
    ]
)
data class Movimiento(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fechaHora: Instant,
    val tipo: TipoMovimiento,
    val monto: Long,                        // centavos, siempre positivo (el signo lo da 'tipo')
    val moneda: Moneda,
    val cuentaId: Long,
    val medio: MedioPago = MedioPago.DEBITO,
    val esAjuste: Boolean = false,
    val tipoCambio: Long? = null,           // UYU por USD x100; solo en patas de giro
    val grupoId: String? = null,            // liga las dos patas de una transferencia
    val categoriaId: Long? = null,          // null en giros/ajustes
    val conceptoId: Long? = null,           // consumibles (gas, mascota)
    val lugarId: Long? = null,
    val obligacionInstanciaId: Long? = null,
    val compraCreditoId: Long? = null,
    val observaciones: String? = null,
    val origen: String = "voz",
    val textoOriginal: String? = null
)

/**
 * Capa conversacional. Guarda 'resumen' compacto SIEMPRE; 'textoOriginal'
 * solo cuando importancia = ALTA. La ventana de 24h que se reenvía a la API
 * son estos resúmenes. La precisión financiera vive en el ledger, no acá.
 *
 * 'accionJson' + 'estado' implementan la confirmación de acciones sensibles:
 * cuando Asistente propone algo, se guarda como PENDIENTE_CONFIRMACION y la app
 * lo ejecuta recién cuando confirmas en el turno siguiente.
 */
@Entity(tableName = "interacciones", indices = [Index("fechaHora")])
data class Interaccion(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fechaHora: Instant,
    val tipo: TipoInteraccion,
    val resumen: String,
    val textoOriginal: String? = null,      // lo que dijo el usuario (turno user)
    val respuestaAsistente: String? = null,   // lo que respondió Asistente (turno assistant)
    val importancia: Importancia = Importancia.NORMAL,
    val accionJson: String? = null,
    val estado: EstadoInteraccion = EstadoInteraccion.EJECUTADA
)

/**
 * Configuración del sistema. Tabla de UNA sola fila (id siempre = 1).
 */
@Entity(tableName = "config")
data class Config(
    @PrimaryKey val id: Int = 1,
    val diaCobro: Int = 28,
    // OBJETIVO de ahorro (referencia, NO fijo). El ahorro real lo decidel usuario;
    // Asistente sugiere cuánto mandar a Ahorro según el ciclo (ingresos − piso − gastos).
    val montoAhorroFijo: Long = 0,          // centavos
    val tarjetaDiaCierre: Int,
    val tarjetaDiaVencimiento: Int,
    val tipoCambioDefault: Long = 4000,     // UYU por USD x100 (40,00)
    // Margen intocable EXTRA (además de la dinero con gasto ya asignado): un colchón
    // fijo en pesos que se descuenta de la "disponible" para no gastar al límite.
    // El defaultValue debe coincidir con el de la migración 4->5 (si no, Room valida y crashea).
    @ColumnInfo(defaultValue = "200000")
    val margenIntocableCentavos: Long = 200000   // 2.000 UYU por defecto
)

/**
 * Override de fechas de la TARJETA DE CRÉDITO, POR CICLO.
 *
 * El cierre y el vencimiento de la tarjeta NO son fijos: cada mes caen un día
 * distinto, y el usuario los confirma (por voz/chat o a mano). Esta tabla guarda, por
 * ciclo, las fechas reales. Si un ciclo no tiene fila acá, se cae al cálculo por
 * los días fijos de 'config' (tarjetaDiaCierre / tarjetaDiaVencimiento) como
 * estimación. 'cierre'/'vencimiento' son independientes: se puede fijar solo uno.
 */
@Entity(tableName = "tarjeta_ciclos")
data class CicloTarjeta(
    @PrimaryKey val ciclo: YearMonth,
    val cierre: LocalDate? = null,
    val vencimiento: LocalDate? = null,
    // El resumen de un ciclo se paga por separado en pesos y en dólares (dos montos). Estos flags
    // marcan cada uno como pagado, para sacarlo del piso intocable y mostrarlo distinto en la UI.
    @ColumnInfo(defaultValue = "0") val pagadoUyu: Boolean = false,
    @ColumnInfo(defaultValue = "0") val pagadoUsd: Boolean = false
)


/* ---------------------------------------------------------------------
 *  4) BASE DE DATOS
 *     Registra las 10 entidades + los Converters, y expone los DAOs.
 *     La construcción del singleton + el seed inicial viven en
 *     DatabaseProvider.kt (para no mezclar definición con instanciación).
 * ------------------------------------------------------------------- */

@Database(
    entities = [
        Categoria::class,
        Cuenta::class,
        Lugar::class,
        ConceptoConsumo::class,
        Obligacion::class,
        ObligacionInstancia::class,
        CompraCredito::class,
        Movimiento::class,
        Interaccion::class,
        Config::class,
        CicloTarjeta::class,
        Preferencias::class
    ],
    version = 7,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun cuentaDao(): CuentaDao
    abstract fun movimientoDao(): MovimientoDao
    abstract fun obligacionDao(): ObligacionDao
    abstract fun compraCreditoDao(): CompraCreditoDao
    abstract fun catalogoDao(): CatalogoDao
    abstract fun interaccionDao(): InteraccionDao
    abstract fun cicloTarjetaDao(): CicloTarjetaDao
    abstract fun preferenciasDao(): PreferenciasDao
}
