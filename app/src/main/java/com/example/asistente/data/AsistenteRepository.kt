package com.example.asistente.data

import androidx.room.withTransaction
import com.example.asistente.data.dao.LugarConStats
import com.example.asistente.data.dao.MovimientoVista
import com.example.asistente.data.dao.VencimientoDetalle
import com.example.asistente.data.dao.VencimientoHistorial
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.UUID

/**
 * EL PEGAMENTO de datos. Traduce intenciones ("gasté 500 en el super") a
 * operaciones concretas sobre el ledger, y deriva el estado financiero que
 * se le manda a Claude. Toda la precisión vive acá; Claude solo razona.
 *
 * Reglas de negocio del usuario que esta capa respeta:
 *  - El saldo se deriva, nunca se guarda.
 *  - Un ajuste ("hoy tengo X") = un INGRESO/EGRESO con esAjuste = true por la
 *    diferencia contra el saldo derivado.
 *  - Un giro UYU->USD = dos filas ligadas por grupoId.
 *  - "Disponible" se calcula solo en pesos = operativa UYU − piso intocable.
 */
class AsistenteRepository(private val db: AppDatabase) {

    private val cuentas = db.cuentaDao()
    private val movimientos = db.movimientoDao()
    private val obligaciones = db.obligacionDao()
    private val creditos = db.compraCreditoDao()
    private val catalogo = db.catalogoDao()
    private val interacciones = db.interaccionDao()
    private val tarjetaCiclos = db.cicloTarjetaDao()
    private val prefsDao = db.preferenciasDao()

    /**
     * Vuelca el WAL al archivo principal de la base (.db) y lo deja consistente. Lo usa el modo
     * dev ANTES de respaldar/restaurar, para copiar un único archivo .db completo y confiable.
     */
    suspend fun checkpoint() = withContext(Dispatchers.IO) {
        runCatching { db.query("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() } }
        Unit
    }

    /* ===================================================================
     *  FLUJOS REACTIVOS
     *  Room re-emite SOLO cuando cambian las tablas involucradas. La UI se
     *  suscribe a esto y se actualiza sola: no hace falta "refrescar a mano".
     * =================================================================== */

    /** Config reactiva (y, además, uno de los triggers del estado derivado). */
    val configFlow: Flow<Config?> = catalogo.observarConfig()

    /**
     * Trigger del estado DERIVADO: emite cuando cambia cualquiera de las tablas que
     * afectan saldos / piso / tarjeta. Sobre él se recalculan estado, ciclos y fechas.
     * (Las listas de pantalla NO dependen de esto: van directo a su tabla, más granular.)
     */
    private val cambios: Flow<Unit> = combine(
        movimientos.observarCambios(),
        obligaciones.observarInstancias(),
        creditos.observarCambios(),
        configFlow,
        tarjetaCiclos.observarCambios()
    ) { _, _, _, _, _ -> }

    /** Estado financiero completo (saldos, piso, disponible, tarjeta), reactivo. */
    val estadoFlow: Flow<EstadoFinanciero> = cambios.map { estadoActual() }

    /** Proyección de ciclos de tarjeta (lo que vas a deber), reactiva. */
    val ciclosTarjetaFlow: Flow<List<ResumenTarjeta>> = cambios.map { proyeccionTarjetaCompleta() }

    /** Fechas (flexibles) del ciclo actual + próximos, reactivas. */
    val fechasTarjetaFlow: Flow<List<FechasCicloTarjeta>> = cambios.map { proximosCiclosTarjeta() }

    /** Listas de pantalla, reactivas y granulares (cada una a su propia tabla). */
    val historialFlow: Flow<List<MovimientoVista>> = movimientos.historialFlow(200)
    val debitoFlow: Flow<List<MovimientoVista>> = movimientos.historialPorMedioFlow(MedioPago.DEBITO.name, 200)
    val vencimientosAbiertosFlow: Flow<List<VencimientoDetalle>> = obligaciones.vencimientosAbiertosFlow()
    val vencimientosPagadosFlow: Flow<List<VencimientoDetalle>> =
        obligaciones.vencimientosPagadosFlow(YearMonth.now().toString())
    /** Vencimientos de ciclos pasados (para "Ciclos anteriores"). Se agrupan por periodo en la UI. */
    val vencimientosHistorialFlow: Flow<List<VencimientoHistorial>> =
        obligaciones.vencimientosHistorialFlow(YearMonth.now().toString())
    val lugaresFlow: Flow<List<LugarConStats>> = catalogo.getLugaresConStatsFlow()

    /** Historial de movimientos de ahorro (Ahorro): depósitos y retiros, reactivo (pantalla Ahorro). */
    val ahorroMovimientosFlow: Flow<List<MovimientoVista>> = cambios.map { movimientosDeAhorro() }

    /* ===================================================================
     *  ESTADO ACTUAL (capa 1 de contexto para Claude)
     * =================================================================== */

    suspend fun estadoActual(hoy: LocalDate = LocalDate.now()): EstadoFinanciero {
        val config = catalogo.getConfig() ?: Config(
            tarjetaDiaCierre = 1, tarjetaDiaVencimiento = 15
        )
        val tc = config.tipoCambioDefault

        val saldos = cuentas.saldos().map {
            SaldoVista(it.cuentaId, it.nombre, it.moneda, it.saldo)
        }

        // Ciclo de cobro actual: inicia en el último cobro (<= hoy) y termina en el PRÓXIMO cobro
        // (un mes después). OJO el día exacto del cobro: el próximo es el mes que viene, NO hoy; si
        // usáramos "primer cobro >= hoy" el día 28 el ciclo [inicio, próximo) quedaría vacío y el piso
        // no contaría las obligaciones del ciclo que recién arranca (alquiler, tarjeta de julio, etc.).
        val inicioCiclo = ultimoDiaDelMes(hoy, config.diaCobro)
        val proximoCobro = inicioCiclo.plusMonths(1)
            .let { it.withDayOfMonth(minOf(config.diaCobro, it.lengthOfMonth())) }

        // Vencimientos sin pagar hasta el próximo cobro (lo que hay que cubrir).
        val vencimientos = obligaciones.pendientesHasta(proximoCobro.toString()).map {
            VencimientoVista(it.id, it.concepto, it.monto, it.moneda, it.fechaVencimiento, it.estado)
        }

        val cicloActual = YearMonth.from(hoy)
        val resumen = resumenTarjeta(cicloActual, config)
        // Proyección de tarjeta: ciclo actual + próximos 3 (los que tengan cuotas).
        val proyeccion = (0..3).mapNotNull { off -> resumenTarjeta(cicloActual.plusMonths(off.toLong()), config) }
        // Fechas (flexibles) del ciclo actual + los 2 siguientes, haya o no cuotas:
        // sirve para que Asistente sepa "cuándo es el próximo cierre y el que sigue".
        val ciclosFechas = (0..2).map { off -> fechasDeCiclo(cicloActual.plusMonths(off.toLong()), config) }

        // PISO INTOCABLE (en pesos) = dinero que YA tiene un gasto asignado + un margen fijo:
        //   (1) vencimientos sin pagar antes del próximo cobro (USD convertido a pesos),
        //   (2) el resumen de la tarjeta del ciclo (UYU + el dólar de la tarjeta convertido,
        //       porque se paga girando pesos), y
        //   (3) un MARGEN intocable extra (colchón fijo de config) para no gastar al límite.
        // La "disponible" = operativa UYU − piso, así el usuario ve solo lo realmente disponible.
        val pisoVencimientos = vencimientos.sumOf { v ->
            val m = v.montoCentavos ?: 0L
            if (v.moneda == Moneda.USD) Dinero.usdAUyu(m, tc) else m
        }
        // El piso cuenta SOLO el resumen de tarjeta que VENCE dentro del ciclo operativo actual
        // (entre el último cobro y el próximo) y que todavía no se pagó. Lo que se está gastando
        // ahora pero cierra/vence el mes que viene NO infla el piso de hoy: cuenta recién cuando
        // arranca el ciclo siguiente. Cada moneda se descuenta solo si no está paga.
        var pisoTarjeta = 0L
        for (off in -3..3) {
            val rt = resumenTarjeta(cicloActual.plusMonths(off.toLong()), config) ?: continue
            val venc = rt.vencimiento ?: continue
            if (venc < inicioCiclo || !venc.isBefore(proximoCobro)) continue   // vence fuera del ciclo operativo
            if (!rt.pagadoUyu) pisoTarjeta += rt.totalUyuCentavos
            if (!rt.pagadoUsd) pisoTarjeta += Dinero.usdAUyu(rt.totalUsdCentavos, tc)
        }
        val margen = config.margenIntocableCentavos
        val piso = pisoVencimientos + pisoTarjeta + margen

        // Disponible = saldo operativa UYU − piso. Solo en pesos.
        // Identificamos la operativa por tipo+moneda (DEBITO+UYU), no por el nombre.
        val operativaUyu = cuentas.getPorTipoYMoneda(TipoCuenta.DEBITO, Moneda.UYU)
        val saldoOperativaUyu = operativaUyu
            ?.let { acc -> saldos.firstOrNull { it.cuentaId == acc.id }?.saldoCentavos }
            ?: 0L
        val disponible = saldoOperativaUyu - piso

        // Ahorro YA hecho este ciclo: lo que entró a Ahorro (ingresos no-ajuste) desde el
        // último cobro. Si es 0, Asistente sabe que todavía no se ahorró y puede sugerirlo.
        val cuentaAhorro = cuentas.getActivas().firstOrNull { it.tipo == TipoCuenta.AHORRO }
        val ahorroCiclo = cuentaAhorro?.let {
            movimientos.ingresosNoAjuste(
                it.id,
                inicioCiclo.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(),
                Instant.now().toEpochMilli()
            )
        } ?: 0L

        return EstadoFinanciero(
            saldos = saldos,
            pisoIntocableUyuCentavos = piso,
            disponibleUyuCentavos = disponible,
            proximosVencimientos = vencimientos,
            resumenTarjeta = resumen,
            proyeccionTarjeta = proyeccion,
            ciclosTarjeta = ciclosFechas,
            tipoCambioX100 = tc,
            vencimientosUyuCentavos = pisoVencimientos,
            tarjetaUyuCentavos = pisoTarjeta,
            margenIntocableCentavos = margen,
            ahorroCicloCentavos = ahorroCiclo
        )
    }

    /* ===================================================================
     *  REGISTRO EN EL LEDGER
     * =================================================================== */

    /** Gasto: un EGRESO. medio DEBITO por defecto (la comida del día a día). */
    suspend fun registrarEgreso(
        cuentaId: Long,
        montoCentavos: Long,
        moneda: Moneda,
        categoriaId: Long? = null,
        medio: MedioPago = MedioPago.DEBITO,
        lugarId: Long? = null,
        conceptoId: Long? = null,
        observaciones: String? = null,
        textoOriginal: String? = null
    ): Long = movimientos.insert(
        Movimiento(
            fechaHora = Instant.now(),
            tipo = TipoMovimiento.EGRESO,
            monto = montoCentavos,
            moneda = moneda,
            cuentaId = cuentaId,
            medio = medio,
            categoriaId = categoriaId,
            lugarId = lugarId,
            conceptoId = conceptoId,
            observaciones = observaciones,
            textoOriginal = textoOriginal
        )
    )

    /** Ingreso: un INGRESO (sueldo, freelance, devolución...). */
    suspend fun registrarIngreso(
        cuentaId: Long,
        montoCentavos: Long,
        moneda: Moneda,
        categoriaId: Long? = null,
        observaciones: String? = null,
        textoOriginal: String? = null
    ): Long = movimientos.insert(
        Movimiento(
            fechaHora = Instant.now(),
            tipo = TipoMovimiento.INGRESO,
            monto = montoCentavos,
            moneda = moneda,
            cuentaId = cuentaId,
            categoriaId = categoriaId,
            observaciones = observaciones,
            textoOriginal = textoOriginal
        )
    )

    /**
     * Ajuste "hoy tengo X en tal cuenta". Calcula la diferencia contra el saldo
     * derivado y mete UN movimiento (INGRESO si falta dinero, EGRESO si sobra)
     * con esAjuste = true. Si ya coincide, no hace nada y devuelve null.
     */
    suspend fun ajustarSaldo(cuentaId: Long, saldoObjetivoCentavos: Long): Long? {
        val actual = cuentas.saldoDe(cuentaId)
        val diff = saldoObjetivoCentavos - actual
        if (diff == 0L) return null
        val cuenta = cuentas.getById(cuentaId) ?: return null
        return movimientos.insert(
            Movimiento(
                fechaHora = Instant.now(),
                tipo = if (diff > 0) TipoMovimiento.INGRESO else TipoMovimiento.EGRESO,
                monto = kotlin.math.abs(diff),
                moneda = cuenta.moneda,
                cuentaId = cuentaId,
                esAjuste = true,
                observaciones = "Ajuste de saldo"
            )
        )
    }

    /**
     * Giro UYU -> USD: dos patas ligadas por grupoId. EGRESO en la cuenta de
     * pesos por 'montoUyuCentavos'; INGRESO en la cuenta de dólares por
     * 'montoUsdCentavos'. El tipo de cambio queda anotado en ambas patas.
     */
    /**
     * Giro entre cuentas de DISTINTA moneda, en cualquier sentido (pesos->dólares
     * o dólares->pesos). Dos filas ligadas por grupoId: EGRESO de la cuenta origen
     * + INGRESO en la destino. El tipo de cambio se guarda en ambas patas.
     */
    suspend fun girar(
        cuentaOrigenId: Long,
        montoOrigenCentavos: Long,
        monedaOrigen: Moneda,
        cuentaDestinoId: Long,
        montoDestinoCentavos: Long,
        monedaDestino: Moneda,
        tipoCambioX100: Long
    ): String {
        val grupo = UUID.randomUUID().toString()
        val ahora = Instant.now()
        fun nombre(m: Moneda) = if (m == Moneda.USD) "dólares" else "pesos"
        movimientos.insertAll(
            listOf(
                Movimiento(
                    fechaHora = ahora,
                    tipo = TipoMovimiento.EGRESO,
                    monto = montoOrigenCentavos,
                    moneda = monedaOrigen,
                    cuentaId = cuentaOrigenId,
                    tipoCambio = tipoCambioX100,
                    grupoId = grupo,
                    observaciones = "Giro a ${nombre(monedaDestino)}"
                ),
                Movimiento(
                    fechaHora = ahora,
                    tipo = TipoMovimiento.INGRESO,
                    monto = montoDestinoCentavos,
                    moneda = monedaDestino,
                    cuentaId = cuentaDestinoId,
                    tipoCambio = tipoCambioX100,
                    grupoId = grupo,
                    observaciones = "Giro desde ${nombre(monedaOrigen)}"
                )
            )
        )
        return grupo
    }

    /**
     * Pagar una instancia de obligación: un EGRESO ligado a la instancia +
     * marcarla PAGADA (y fijar su monto real si no estaba). Devuelve el id del
     * movimiento, o null si la instancia no existe.
     */
    suspend fun pagarInstancia(
        instanciaId: Long,
        cuentaId: Long,
        montoCentavos: Long,
        categoriaId: Long? = null
    ): Long? {
        // TODO atómico: leemos el estado, chequeamos idempotencia y registramos, todo
        // DENTRO de la transacción. Así el chequeo "¿ya está pagada?" y el egreso no se
        // pueden colar entre dos operaciones (evita el doble pago incluso con concurrencia).
        return db.withTransaction {
            val inst = obligaciones.getInstancia(instanciaId) ?: return@withTransaction null
            if (inst.estado == EstadoInstancia.PAGADA) return@withTransaction null
            val movId = movimientos.insert(
                Movimiento(
                    fechaHora = Instant.now(),
                    tipo = TipoMovimiento.EGRESO,
                    monto = montoCentavos,
                    moneda = inst.moneda,
                    cuentaId = cuentaId,
                    categoriaId = categoriaId,
                    obligacionInstanciaId = instanciaId,
                    observaciones = "Pago: ${inst.concepto}"
                )
            )
            obligaciones.setEstadoYMonto(instanciaId, EstadoInstancia.PAGADA, montoCentavos)
            movId
        }
    }

    /* ===================================================================
     *  VENCIMIENTOS (gestión de obligaciones)
     * =================================================================== */

    /** Carga el monto real de una factura variable (luz, etc.): pasa a FACTURADA. */
    suspend fun facturarInstancia(instanciaId: Long, montoCentavos: Long) =
        obligaciones.setEstadoYMonto(instanciaId, EstadoInstancia.FACTURADA, montoCentavos)

    /** Marca una instancia como OMITIDA (este mes no aplica / no se paga). */
    suspend fun omitirInstancia(instanciaId: Long) =
        obligaciones.setEstadoYMonto(instanciaId, EstadoInstancia.OMITIDA, null)

    /**
     * Paga un vencimiento facturado: resuelve la cuenta operativa de su moneda y la
     * categoría de la obligación, y registra el pago (EGRESO + PAGADA, atómico).
     * Devuelve false si la instancia no tiene monto (hay que facturar antes) o no
     * hay cuenta de esa moneda.
     */
    suspend fun pagarVencimiento(instanciaId: Long): Boolean {
        val inst = obligaciones.getInstancia(instanciaId) ?: return false
        if (inst.estado == EstadoInstancia.PAGADA) return false   // ya estaba pago
        val monto = inst.monto ?: return false
        val cuenta = cuentas.getPorTipoYMoneda(TipoCuenta.DEBITO, inst.moneda)
            ?: cuentas.getActivas().firstOrNull { it.moneda == inst.moneda }
            ?: return false
        val catId = inst.obligacionId?.let { obligaciones.getObligacion(it)?.categoriaId }
        pagarInstancia(instanciaId, cuenta.id, monto, catId)
        return true
    }

    /**
     * Alta de obligación: inserta la plantilla y genera la instancia del ciclo
     * actual (PENDIENTE), todo en una transacción. Si es variable, la instancia
     * queda sin monto (se factura después). Devuelve el id de la plantilla.
     */
    suspend fun crearObligacion(
        concepto: String,
        categoriaId: Long,
        moneda: Moneda,
        montoEstimadoCentavos: Long?,
        esVariable: Boolean,
        diaVencimiento: Int,
        intervaloMeses: Int? = null,
        ciclo: YearMonth = YearMonth.now()
    ): Long = db.withTransaction {
        val recurrencia =
            if ((intervaloMeses ?: 1) > 1) TipoRecurrencia.CADA_N_MESES else TipoRecurrencia.MENSUAL
        val diaSeguro = diaVencimiento.coerceIn(1, 31)
        val oblId = obligaciones.insertObligacion(
            Obligacion(
                concepto = concepto,
                categoriaId = categoriaId,
                moneda = moneda,
                montoEstimado = if (esVariable) null else montoEstimadoCentavos,
                esVariable = esVariable,
                tipoRecurrencia = recurrencia,
                diaVencimiento = diaSeguro,
                intervaloMeses = if (recurrencia == TipoRecurrencia.CADA_N_MESES) intervaloMeses else null
            )
        )
        val dia = minOf(diaSeguro, ciclo.lengthOfMonth())
        obligaciones.insertInstancia(
            ObligacionInstancia(
                obligacionId = oblId,
                concepto = concepto,
                periodo = ciclo,
                monto = if (esVariable) null else montoEstimadoCentavos,
                moneda = moneda,
                fechaVencimiento = ciclo.atDay(dia),
                estado = EstadoInstancia.PENDIENTE
            )
        )
        oblId
    }

    /**
     * Registra una compra con TARJETA DE CRÉDITO (1 o más cuotas). NO descuenta
     * de ninguna cuenta: va a la tarjeta y se paga después. El resumen del ciclo
     * se deriva solo de estas compras.
     */
    suspend fun registrarCompraCredito(
        concepto: String,
        montoTotalCentavos: Long,
        moneda: Moneda,
        cantidadCuotas: Int,
        cicloInicio: YearMonth,
        categoriaId: Long,
        observaciones: String? = null
    ): Long = creditos.insert(
        CompraCredito(
            concepto = concepto,
            montoTotal = montoTotalCentavos,
            moneda = moneda,
            cantidadCuotas = cantidadCuotas.coerceAtLeast(1),
            cicloInicio = cicloInicio,
            fechaCompra = LocalDate.now(),
            categoriaId = categoriaId,
            observaciones = observaciones
        )
    )

    /* ===================================================================
     *  RESUMEN DE TARJETA (derivado en Kotlin)
     * =================================================================== */

    /**
     * Suma las cuotas activas en 'ciclo' (por moneda) + las compras de un solo
     * pago que caen en ese ciclo. La cuota k de una compra cae en
     * cicloInicio.plusMonths(k); está activa si 0 <= k < cantidadCuotas.
     * Devuelve null si no hay nada que sumar.
     */
    suspend fun resumenTarjeta(ciclo: YearMonth, config: Config? = null): ResumenTarjeta? {
        val candidatas = creditos.candidatasParaCiclo(ciclo.toString())
        if (candidatas.isEmpty()) return null

        var totalUyu = 0L
        var totalUsd = 0L
        for (c in candidatas) {
            val k = c.cicloInicio.until(ciclo, ChronoUnit.MONTHS)
            if (k < 0 || k >= c.cantidadCuotas) continue   // cuota fuera de rango
            // División entera: la ÚLTIMA cuota se lleva el resto, así la suma de
            // todas las cuotas da EXACTAMENTE montoTotal (no se pierden centavos).
            val cuotaBase = c.montoTotal / c.cantidadCuotas
            val cuota = if (k.toInt() == c.cantidadCuotas - 1)
                c.montoTotal - cuotaBase * (c.cantidadCuotas - 1)
            else cuotaBase
            when (c.moneda) {
                Moneda.UYU -> totalUyu += cuota
                Moneda.USD -> totalUsd += cuota
            }
        }
        if (totalUyu == 0L && totalUsd == 0L) return null
        val f = fechasDeCiclo(ciclo, config ?: catalogo.getConfig())
        val ov = tarjetaCiclos.get(ciclo.toString())
        return ResumenTarjeta(
            ciclo, totalUyu, totalUsd, f.cierre, f.vencimiento,
            pagadoUyu = ov?.pagadoUyu == true, pagadoUsd = ov?.pagadoUsd == true
        )
    }

    /**
     * Desglose de un ciclo: qué compra aporta cada cuota ("Televisor, cuota 2 de
     * 6"), totales por moneda y fechas de cierre/vencimiento. Es lo que se ve al
     * "entrar" a un ciclo desde la pantalla de Tarjetas. Devuelve null si el ciclo
     * no tiene ninguna cuota activa.
     */
    suspend fun resumenCicloDetallado(ciclo: YearMonth): DetalleCicloTarjeta? {
        val candidatas = creditos.candidatasParaCiclo(ciclo.toString())
        val items = mutableListOf<CuotaCiclo>()
        var totalUyu = 0L
        var totalUsd = 0L
        for (c in candidatas) {
            val k = c.cicloInicio.until(ciclo, ChronoUnit.MONTHS)
            if (k < 0 || k >= c.cantidadCuotas) continue
            // Misma regla que resumenTarjeta: la última cuota se lleva el resto.
            val cuotaBase = c.montoTotal / c.cantidadCuotas
            val cuota = if (k.toInt() == c.cantidadCuotas - 1)
                c.montoTotal - cuotaBase * (c.cantidadCuotas - 1)
            else cuotaBase
            items += CuotaCiclo(
                concepto = c.concepto,
                cuotaActual = k.toInt() + 1,
                cuotas = c.cantidadCuotas,
                montoCuotaCentavos = cuota,
                moneda = c.moneda,
                esUnico = c.cantidadCuotas == 1
            )
            when (c.moneda) {
                Moneda.UYU -> totalUyu += cuota
                Moneda.USD -> totalUsd += cuota
            }
        }
        if (items.isEmpty()) return null

        val f = fechasDeCiclo(ciclo, catalogo.getConfig())
        return DetalleCicloTarjeta(
            ciclo = ciclo,
            totalUyuCentavos = totalUyu,
            totalUsdCentavos = totalUsd,
            cierre = f.cierre,
            vencimiento = f.vencimiento,
            items = items.sortedByDescending { it.montoCuotaCentavos }
        )
    }

    /* ===================================================================
     *  FECHAS FLEXIBLES DE TARJETA (cierre/vencimiento por ciclo)
     * =================================================================== */

    /**
     * Fechas (cierre, vencimiento) de un ciclo de tarjeta. Si el usuario fijó un override
     * para ese ciclo, mandan esas; si no, se calculan con los días fijos de config
     * (estimación). 'esOverride' indica de dónde vinieron, para mostrarlo y para que
     * Asistente sepa si están confirmadas o son solo una estimación.
     */
    private suspend fun fechasDeCiclo(ciclo: YearMonth, config: Config?): FechasCicloTarjeta {
        val ov = tarjetaCiclos.get(ciclo.toString())
        val cierreDia = config?.tarjetaDiaCierre ?: 1
        val vencDia = config?.tarjetaDiaVencimiento ?: 15
        val cierre = ov?.cierre ?: diaSeguroDeCiclo(ciclo, cierreDia)
        val venc = ov?.vencimiento ?: vencimientoDeCiclo(ciclo, cierreDia, vencDia)
        val esOverride = ov?.cierre != null || ov?.vencimiento != null
        return FechasCicloTarjeta(ciclo, cierre, venc, esOverride)
    }

    /**
     * Fija (o adelanta) las fechas reales de un ciclo de tarjeta. cierre/vencimiento
     * son independientes: pasar null en uno conserva el valor previo de ESE campo.
     */
    suspend fun ajustarCicloTarjeta(ciclo: YearMonth, cierre: LocalDate?, vencimiento: LocalDate?) {
        val previo = tarjetaCiclos.get(ciclo.toString())
        tarjetaCiclos.upsert(
            CicloTarjeta(
                ciclo = ciclo,
                cierre = cierre ?: previo?.cierre,
                vencimiento = vencimiento ?: previo?.vencimiento,
                pagadoUyu = previo?.pagadoUyu ?: false,   // preservar el estado de pago al editar fechas
                pagadoUsd = previo?.pagadoUsd ?: false
            )
        )
    }

    /**
     * Paga el resumen de tarjeta de un ciclo en UNA moneda (pesos o dólares): registra el EGRESO
     * por el total derivado desde la operativa de esa moneda y marca esa pata como pagada (sale del
     * piso). Reglas: NO se puede pagar antes del CIERRE (todavía está abierto/acumulando), ni si el
     * total es 0, ni si ya estaba pago. Devuelve false en esos casos.
     */
    suspend fun pagarResumenTarjeta(ciclo: YearMonth, moneda: Moneda): Boolean = db.withTransaction {
        val config = catalogo.getConfig()
        val rt = resumenTarjeta(ciclo, config) ?: return@withTransaction false
        // Hasta que no cierra, no se paga (entiende la fecha de cierre).
        rt.cierre?.let { if (LocalDate.now().isBefore(it)) return@withTransaction false }
        val total = if (moneda == Moneda.USD) rt.totalUsdCentavos else rt.totalUyuCentavos
        val yaPago = if (moneda == Moneda.USD) rt.pagadoUsd else rt.pagadoUyu
        if (total <= 0L || yaPago) return@withTransaction false
        val cuenta = cuentas.getPorTipoYMoneda(TipoCuenta.DEBITO, moneda)
            ?: cuentas.getActivas().firstOrNull { it.moneda == moneda }
            ?: return@withTransaction false
        val catId = catalogo.getCategorias().firstOrNull { it.nombre.equals("Tarjeta/financiero", true) }?.id
        movimientos.insert(
            Movimiento(
                fechaHora = Instant.now(),
                tipo = TipoMovimiento.EGRESO,
                monto = total,
                moneda = moneda,
                cuentaId = cuenta.id,
                categoriaId = catId,
                observaciones = "Pago tarjeta $ciclo (${if (moneda == Moneda.USD) "USD" else "UYU"})"
            )
        )
        val previo = tarjetaCiclos.get(ciclo.toString())
        tarjetaCiclos.upsert(
            CicloTarjeta(
                ciclo = ciclo,
                cierre = previo?.cierre ?: rt.cierre,
                vencimiento = previo?.vencimiento ?: rt.vencimiento,
                pagadoUyu = if (moneda == Moneda.UYU) true else (previo?.pagadoUyu ?: false),
                pagadoUsd = if (moneda == Moneda.USD) true else (previo?.pagadoUsd ?: false)
            )
        )
        true
    }

    /** El ciclo actual + los siguientes con sus fechas (override o estimadas). Para la UI. */
    suspend fun proximosCiclosTarjeta(
        desde: YearMonth = YearMonth.now(),
        cantidad: Int = 3
    ): List<FechasCicloTarjeta> {
        val config = catalogo.getConfig()
        return (0 until cantidad).map { fechasDeCiclo(desde.plusMonths(it.toLong()), config) }
    }

    /**
     * Todos los ciclos que vas a deber, desde 'desde' hasta el último con alguna
     * cuota activa (no solo los próximos 3). Para la lista de la pantalla Tarjetas.
     */
    suspend fun proyeccionTarjetaCompleta(desde: YearMonth = YearMonth.now().minusMonths(5)): List<ResumenTarjeta> {
        val todas = creditos.recientes(1000)
        if (todas.isEmpty()) return emptyList()
        val ultimo = todas.maxOf { it.cicloInicio.plusMonths((it.cantidadCuotas - 1).toLong()) }
        if (ultimo.isBefore(desde)) return emptyList()
        val meses = desde.until(ultimo, ChronoUnit.MONTHS).toInt().coerceIn(0, 36)
        val config = catalogo.getConfig()
        // Incluye un par de meses previos (con su estado de pago) para tener "periodos anteriores".
        return (0..meses).mapNotNull { resumenTarjeta(desde.plusMonths(it.toLong()), config) }
    }

    /* ===================================================================
     *  CONSUMIBLES ("¿cuánto me duró la gas?")
     * =================================================================== */

    suspend fun duracionConsumible(conceptoId: Long): Long? {
        val dos = movimientos.ultimasDosDeConcepto(conceptoId)
        if (dos.size < 2) return null
        return ChronoUnit.DAYS.between(dos[1].fechaHora, dos[0].fechaHora)
    }

    /* ===================================================================
     *  CAPA CONVERSACIONAL
     * =================================================================== */

    /** Historial reciente de movimientos (con nombres de cuenta/categoría). */
    suspend fun movimientosRecientes(limite: Int = 50): List<com.example.asistente.data.dao.MovimientoVista> =
        movimientos.historial(limite)

    /** Edita la observación/nota de un movimiento ya cargado. */
    suspend fun editarObservacion(id: Long, obs: String?) =
        movimientos.actualizarObservacion(id, obs?.ifBlank { null })

    /** Ventana de las últimas 24h (resúmenes compactos) para mandar a la API. */
    suspend fun ventanaConversacional(hasta: Instant = Instant.now()): List<Interaccion> {
        val desde = hasta.minus(24, ChronoUnit.HOURS).toEpochMilli()
        return interacciones.desde(desde)
    }

    suspend fun guardarInteraccion(i: Interaccion): Long = interacciones.insert(i)

    suspend fun confirmacionPendiente(): Interaccion? = interacciones.pendienteConfirmacion()

    /** Cierra una acción que estaba pendiente: CONFIRMADA (se aplicó) o DESCARTADA. */
    suspend fun resolverConfirmacion(id: Long, estado: EstadoInteraccion) =
        interacciones.setEstado(id, estado)

    /* ===================================================================
     *  ACCESO A CATÁLOGOS (para resolver nombres -> ids)
     * =================================================================== */

    suspend fun cuentasActivas(): List<Cuenta> = cuentas.getActivas()
    suspend fun categorias(): List<Categoria> = catalogo.getCategorias()
    suspend fun lugares(): List<Lugar> = catalogo.getLugares()
    suspend fun obligacionesActivas(): List<Obligacion> = obligaciones.getObligacionesActivas()

    /* ---- Lugares (mini-CRM): detalle, alta y edición (la lista va por lugaresFlow) ---- */
    suspend fun movimientosDeLugar(lugarId: Long): List<com.example.asistente.data.dao.MovimientoVista> =
        movimientos.movimientosDeLugar(lugarId)

    suspend fun crearLugar(
        nombre: String,
        zona: String? = null,
        categoria: String? = null,
        costoTipicoCentavos: Long? = null,
        notas: String? = null
    ): Long = catalogo.insertLugar(
        Lugar(
            nombre = nombre,
            zona = zona?.ifBlank { null },
            costoTipico = costoTipicoCentavos,
            categoria = categoria?.ifBlank { null },
            notas = notas?.ifBlank { null }
        )
    )

    /** Actualiza un lugar (notas, zona, etc.). La baja lógica es activa = false. */
    suspend fun actualizarLugar(lugar: Lugar) = catalogo.updateLugar(lugar)

    /**
     * Resuelve un consumible (gas, comida de mascota…) por nombre; si no existe, lo crea con la
     * categoría dada. Devuelve su id. Sirve para que "gasté en gas" registre el conceptoId y
     * después se pueda responder "¿cuánto me duró?".
     */
    suspend fun resolverOCrearConcepto(nombre: String, categoriaId: Long?): Long? {
        val limpio = nombre.trim().ifBlank { return null }
        catalogo.getConceptos().firstOrNull { it.nombre.equals(limpio, ignoreCase = true) }?.let { return it.id }
        val cat = categoriaId ?: catalogo.getCategorias().firstOrNull()?.id ?: return null
        return catalogo.insertConcepto(ConceptoConsumo(nombre = limpio, categoriaId = cat))
    }

    /* ---- Config financiera (día de cobro, ahorro, tipo de cambio, tarjeta) ---- */
    suspend fun config(): Config? = catalogo.getConfig()
    suspend fun guardarConfig(config: Config) = catalogo.upsertConfig(config)

    /* ---- Preferencias de IA (modelo, instrucciones extra, maxTokens) ---- */
    suspend fun preferencias(): Preferencias =
        prefsDao.get() ?: Preferencias().also { prefsDao.upsert(it) }
    suspend fun guardarPreferencias(p: Preferencias) = prefsDao.upsert(p)

    /* ---- Seed base + datos de demo ---- */
    /** Vencimientos sin pagar que caen en una fecha exacta (lo usa el recordatorio de "mañana vence"). */
    suspend fun vencimientosEnFecha(fecha: LocalDate): List<ObligacionInstancia> =
        obligaciones.pendientesEnFecha(fecha.toString())

    suspend fun asegurarBase() = Seed.seedIfEmpty(db)
    suspend fun cargarDemo() = SeedDemo.cargar(db)

    /* ===================================================================
     *  AUXILIARES
     * =================================================================== */

    /** El día 'dia' del ciclo, recortado al largo del mes (29/02 -> 28, etc.). */
    private fun diaSeguroDeCiclo(ym: YearMonth, dia: Int): LocalDate =
        ym.atDay(minOf(dia, ym.lengthOfMonth()))

    /**
     * Vencimiento de un ciclo: el día 'venc' que cae DESPUÉS del cierre. Si el día
     * de vencimiento es <= al de cierre (típico: cierra 22, vence 5), cae el mes
     * siguiente. Si es mayor, en el mismo mes.
     */
    private fun vencimientoDeCiclo(ym: YearMonth, cierre: Int, venc: Int): LocalDate =
        if (venc > cierre) diaSeguroDeCiclo(ym, venc)
        else diaSeguroDeCiclo(ym.plusMonths(1), venc)

    /** El primer día 'dia' del mes que cae hoy o más adelante. */
    private fun proximoDiaDelMes(hoy: LocalDate, dia: Int): LocalDate {
        val diaSeguro = minOf(dia, hoy.lengthOfMonth())
        val esteMines = hoy.withDayOfMonth(diaSeguro)
        return if (!esteMines.isBefore(hoy)) esteMines
        else {
            val sig = hoy.plusMonths(1)
            sig.withDayOfMonth(minOf(dia, sig.lengthOfMonth()))
        }
    }

    /** El último día 'dia' del mes que cae hoy o antes (inicio del ciclo de cobro actual). */
    private fun ultimoDiaDelMes(hoy: LocalDate, dia: Int): LocalDate {
        val diaSeguro = minOf(dia, hoy.lengthOfMonth())
        return if (hoy.dayOfMonth >= diaSeguro) hoy.withDayOfMonth(diaSeguro)
        else hoy.minusMonths(1).let { it.withDayOfMonth(minOf(dia, it.lengthOfMonth())) }
    }

    /* ===================================================================
     *  CORRECCIÓN / REVERSA DE MOVIMIENTOS
     *  Todo lo que el usuario (o Asistente) puede DESHACER. El saldo es derivado, así que
     *  borrar un movimiento "lo devuelve" solo; acá además revertimos los efectos
     *  ligados (pagos de obligación, patas de un giro).
     * =================================================================== */

    /**
     * Elimina un movimiento y revierte su efecto:
     *  - Si es una pata de un giro (grupoId), borra LAS DOS patas.
     *  - Si pagó una obligación, esa instancia vuelve a quedar por pagar
     *    (FACTURADA si tenía monto, PENDIENTE si no).
     * Devuelve una descripción de lo deshecho, o null si el movimiento no existe.
     */
    suspend fun eliminarMovimiento(id: Long): String? = db.withTransaction {
        val mov = movimientos.getById(id) ?: return@withTransaction null
        // Si saldaba una obligación, primero la "reabrimos".
        mov.obligacionInstanciaId?.let { instId ->
            obligaciones.getInstancia(instId)?.let { inst ->
                val nuevo = if (inst.monto != null) EstadoInstancia.FACTURADA else EstadoInstancia.PENDIENTE
                obligaciones.setEstado(instId, nuevo)
            }
        }
        if (mov.grupoId != null) {
            movimientos.deletePorGrupo(mov.grupoId)
            "Giro revertido"
        } else {
            movimientos.deleteById(id)
            "Movimiento eliminado"
        }
    }

    /** Corrige un movimiento ya cargado (monto, categoría y/o nota). */
    suspend fun editarMovimiento(id: Long, montoCentavos: Long?, categoriaId: Long?, observaciones: String?) {
        val mov = movimientos.getById(id) ?: return
        movimientos.editar(
            id = id,
            monto = montoCentavos ?: mov.monto,
            categoriaId = categoriaId ?: mov.categoriaId,
            obs = observaciones ?: mov.observaciones
        )
    }

    /** Borra TODOS los movimientos (acción masiva: "borra todos los gastos"). */
    suspend fun eliminarTodosLosMovimientos() = movimientos.borrarTodos()

    /* ===================================================================
     *  GESTIÓN A FONDO DE VENCIMIENTOS (editar / borrar / desmarcar pago)
     * =================================================================== */

    /**
     * Edita un vencimiento: monto, fecha (AAAA-MM-DD) y/o concepto. Los null se conservan.
     * Si la instancia ya estaba PAGADA y se cambia el monto, también se ajusta el movimiento de
     * pago para que el saldo (derivado) no quede desincronizado con el vencimiento.
     */
    suspend fun editarVencimiento(instanciaId: Long, montoCentavos: Long?, fecha: LocalDate?, concepto: String?) =
        db.withTransaction {
            val inst = obligaciones.getInstancia(instanciaId)
            obligaciones.editarInstancia(instanciaId, montoCentavos, fecha?.toString(), concepto?.trim()?.ifBlank { null })
            if (montoCentavos != null && inst?.estado == EstadoInstancia.PAGADA) {
                movimientos.getPorInstancia(instanciaId).forEach { movimientos.actualizarMonto(it.id, montoCentavos) }
            }
        }

    /**
     * Desmarca un pago: borra el movimiento de pago (devuelve el saldo) y la instancia
     * vuelve a quedar por pagar. Devuelve false si la instancia no estaba pagada.
     */
    suspend fun desmarcarPagoVencimiento(instanciaId: Long): Boolean = db.withTransaction {
        val inst = obligaciones.getInstancia(instanciaId) ?: return@withTransaction false
        if (inst.estado != EstadoInstancia.PAGADA) return@withTransaction false
        movimientos.getPorInstancia(instanciaId).forEach { movimientos.deleteById(it.id) }
        obligaciones.setEstado(
            instanciaId,
            if (inst.monto != null) EstadoInstancia.FACTURADA else EstadoInstancia.PENDIENTE
        )
        true
    }

    /** Borra un vencimiento (instancia) y, si estaba pago, también su movimiento de pago. */
    suspend fun eliminarVencimiento(instanciaId: Long) = db.withTransaction {
        movimientos.getPorInstancia(instanciaId).forEach { movimientos.deleteById(it.id) }
        obligaciones.deleteInstancia(instanciaId)
    }

    /** Da de baja una obligación (plantilla) y borra sus vencimientos abiertos del ciclo actual. */
    suspend fun eliminarObligacionPorConcepto(concepto: String): Boolean = db.withTransaction {
        val obl = obligaciones.getActivaPorConcepto(concepto.trim()) ?: return@withTransaction false
        obligaciones.darDeBaja(obl.id)
        obligaciones.instanciasDe(obl.id, YearMonth.now().toString())
            .filter { it.estado == EstadoInstancia.PENDIENTE || it.estado == EstadoInstancia.FACTURADA }
            .forEach { obligaciones.deleteInstancia(it.id) }
        true
    }

    /* ===================================================================
     *  AHORRO (operativa UYU -> Ahorro), dinámico
     * =================================================================== */

    /**
     * Manda dinero a ahorro (Ahorro): EGRESO de la operativa UYU + INGRESO en Ahorro, en pesos,
     * ligados por grupoId. Es lo que hace que "ahorroCiclo" suba. Devuelve false si faltan cuentas.
     */
    suspend fun moverAAhorro(montoCentavos: Long): Boolean {
        val op = cuentas.getPorTipoYMoneda(TipoCuenta.DEBITO, Moneda.UYU) ?: return false
        val cuentaAhorro = cuentas.getActivas().firstOrNull { it.tipo == TipoCuenta.AHORRO } ?: return false
        val grupo = UUID.randomUUID().toString()
        val ahora = Instant.now()
        movimientos.insertAll(
            listOf(
                Movimiento(
                    fechaHora = ahora, tipo = TipoMovimiento.EGRESO, monto = montoCentavos,
                    moneda = Moneda.UYU, cuentaId = op.id, grupoId = grupo, observaciones = "A ahorro (Ahorro)"
                ),
                Movimiento(
                    fechaHora = ahora, tipo = TipoMovimiento.INGRESO, monto = montoCentavos,
                    moneda = Moneda.UYU, cuentaId = cuentaAhorro.id, grupoId = grupo, observaciones = "Ahorro del ciclo"
                )
            )
        )
        return true
    }

    /**
     * RETIRO de ahorro (Ahorro -> operativa UYU): espejo de moverAAhorro. EGRESO de Ahorro + INGRESO en
     * la operativa, ligados por grupoId. Guarda: no se puede retirar más de lo que hay en ahorro
     * (ni montos <= 0). Devuelve false si faltan cuentas o el monto no entra.
     */
    suspend fun retirarDeAhorro(montoCentavos: Long): Boolean {
        val op = cuentas.getPorTipoYMoneda(TipoCuenta.DEBITO, Moneda.UYU) ?: return false
        val cuentaAhorro = cuentas.getActivas().firstOrNull { it.tipo == TipoCuenta.AHORRO } ?: return false
        val saldoAhorro = cuentas.saldos().firstOrNull { it.cuentaId == cuentaAhorro.id }?.saldo ?: 0L
        if (montoCentavos <= 0 || montoCentavos > saldoAhorro) return false
        val grupo = UUID.randomUUID().toString()
        val ahora = Instant.now()
        movimientos.insertAll(
            listOf(
                Movimiento(
                    fechaHora = ahora, tipo = TipoMovimiento.EGRESO, monto = montoCentavos,
                    moneda = Moneda.UYU, cuentaId = cuentaAhorro.id, grupoId = grupo, observaciones = "Retiro de ahorro (Ahorro)"
                ),
                Movimiento(
                    fechaHora = ahora, tipo = TipoMovimiento.INGRESO, monto = montoCentavos,
                    moneda = Moneda.UYU, cuentaId = op.id, grupoId = grupo, observaciones = "Desde ahorro"
                )
            )
        )
        return true
    }

    /** Movimientos de la cuenta de ahorro (Ahorro): depósitos y retiros, para la pantalla Ahorro. */
    suspend fun movimientosDeAhorro(limite: Int = 100): List<MovimientoVista> {
        val cuentaAhorro = cuentas.getActivas().firstOrNull { it.tipo == TipoCuenta.AHORRO } ?: return emptyList()
        return movimientos.movimientosDeCuenta(cuentaAhorro.id, limite)
    }

    /* ===================================================================
     *  REGENERAR VENCIMIENTOS DEL CICLO + RESET PARA NUEVO CICLO
     * =================================================================== */

    /**
     * Genera las instancias del ciclo para cada obligación activa que corresponda (mensuales
     * siempre; cada-N-meses si toca), sin duplicar las que ya existen. Las variables quedan
     * sin monto (a facturar); las fijas con su montoEstimado. No toca la tarjeta (su resumen
     * se deriva de las compras). Devuelve cuántas creó.
     */
    suspend fun generarInstanciasDelCiclo(): Int = db.withTransaction {
        val hoy = LocalDate.now()
        var creadas = 0
        for (obl in obligaciones.getObligacionesActivas()) {
            // La TARJETA no genera instancia: su resumen del ciclo se deriva de compras_credito.
            // (Si no, se contaría dos veces y aparecerían vencimientos fantasma.)
            if (obl.concepto.contains("tarjeta", ignoreCase = true)) continue
            // PRÓXIMO vencimiento del día d EN O DESPUÉS de hoy (este mes si todavía no pasó; si ya
            // pasó, el mes que viene). Así "arrancar el ciclo" siembra los vencimientos QUE VIENEN,
            // no los del mes anterior ya vencidos. (el usuario cobra el 28: la mayoría caen el mes próximo.)
            val venc = proximoDiaDelMes(hoy, obl.diaVencimiento)
            val periodo = YearMonth.from(venc)
            // Cada-N-meses: cae cuando (mes index) % n == 0.
            if (obl.tipoRecurrencia == TipoRecurrencia.CADA_N_MESES) {
                val n = (obl.intervaloMeses ?: 2).coerceAtLeast(1)
                if ((periodo.monthValue - 1) % n != 0) continue
            }
            if (obligaciones.instanciasDe(obl.id, periodo.toString()).isNotEmpty()) continue
            obligaciones.insertInstancia(
                ObligacionInstancia(
                    obligacionId = obl.id,
                    concepto = obl.concepto,
                    periodo = periodo,
                    monto = if (obl.esVariable) null else obl.montoEstimado,
                    moneda = obl.moneda,
                    fechaVencimiento = venc,
                    estado = EstadoInstancia.PENDIENTE
                )
            )
            creadas++
        }
        creadas
    }

    /**
     * "Resetea los vencimientos, empieza un nuevo ciclo": borra los vencimientos ABIERTOS del
     * ciclo (deja los pagados como historial) y los regenera limpios desde las plantillas activas.
     */
    suspend fun resetearVencimientosDelCiclo(ciclo: YearMonth = YearMonth.now()) {
        obligaciones.borrarAbiertasDeCiclo(ciclo.toString())
        generarInstanciasDelCiclo()
    }

    /**
     * RESET PRODUCTIVO ("arrancar de cero para el nuevo ciclo"): borra todo lo transaccional
     * pero deja la base (categorías, cuentas, config, preferencias) y SIEMBRA las obligaciones
     * fijas reales del usuario, generando sus instancias del ciclo actual. Saldos arrancan en 0
     * (el usuario los fija por voz: "hoy tengo X"). Marca la demo como ya cargada para que NO vuelva.
     */
    suspend fun resetParaNuevoCiclo(sembrarFijas: Boolean = true) {
        Seed.seedIfEmpty(db)
        db.withTransaction {
            movimientos.borrarTodos()
            obligaciones.borrarInstancias()
            obligaciones.borrarObligaciones()
            creditos.borrarTodas()
            catalogo.borrarConceptos()
            catalogo.borrarLugares()
            interacciones.borrarTodas()
            tarjetaCiclos.borrarTodos()
            if (sembrarFijas) {
                SeedReal.sembrarObligacionesFijas(db)
                generarInstanciasDelCiclo()
            }
        }
    }

    /** Borra TODO lo transaccional, sin sembrar nada (app totalmente vacía). */
    suspend fun resetTotal() = resetParaNuevoCiclo(sembrarFijas = false)

    /* ===================================================================
     *  MEMORIA: reconstrucción de la conversación REAL (turnos user/assistant)
     * =================================================================== */

    /**
     * Los últimos turnos de la charla, en orden cronológico, como pares (el usuario, Asistente).
     * Es lo que se reenvía a la API como historial de mensajes para que Asistente recuerde
     * lo charlado aunque se haya cerrado la app. Saltea interacciones sin texto.
     */
    suspend fun turnosRecientes(limite: Int = 16): List<TurnoChat> =
        interacciones.ultimas(limite).asReversed().mapNotNull { i ->
            val user = i.textoOriginal?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            // La API rechaza mensajes con contenido vacío: si no hay respuesta ni resumen, salteamos.
            val asis = i.respuestaAsistente?.takeIf { it.isNotBlank() }
                ?: i.resumen.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            TurnoChat(user, asis)
        }
}

/** Un turno de la conversación: lo que dijo el usuario y lo que respondió Asistente. */
data class TurnoChat(val usuario: String, val asistente: String)
