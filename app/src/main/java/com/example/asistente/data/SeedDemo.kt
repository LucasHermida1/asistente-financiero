package com.example.asistente.data

import androidx.room.withTransaction
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * SEED DE DEMO (datos de EJEMPLO) — estado realista al 25/06/2026 (a 3 días de cobrar,
 * ciclo 28/05–28/06 casi cerrado). Borra lo transaccional y siembra un escenario vivo para
 * VER la app funcionando: disponible ajustado, vencimientos (luz por vencer, impuestos
 * vencidos), tarjeta con cuotas (TV y notebook), consumibles, gastos con observaciones,
 * lugares. Además siembra CICLOS ANTERIORES (abril/mayo) ya pagados —con el alquiler más
 * barato que ahora— y estados de cuenta pasados de la tarjeta, para estrenar las secciones
 * de historial de Vencimientos y Tarjetas.
 *
 * Idempotente vía borrado: se puede correr las veces que quieras (botón en Config).
 * Respeta el modelo: dinero en CENTAVOS (×100), fechas Instant/LocalDate/YearMonth.
 */
object SeedDemo {

    private fun p(pesos: Int): Long = pesos.toLong() * 100
    private fun fecha(a: Int, m: Int, d: Int): Instant =
        LocalDate.of(a, m, d).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant()

    private val CICLO = YearMonth.of(2026, 6)

    suspend fun cargar(db: AppDatabase) {
        // Aseguramos la base (categorías, cuentas, config, preferencias).
        Seed.seedIfEmpty(db)

        val cuentaDao = db.cuentaDao()
        val movDao = db.movimientoDao()
        val oblDao = db.obligacionDao()
        val credDao = db.compraCreditoDao()
        val catalogo = db.catalogoDao()
        val interDao = db.interaccionDao()
        val cicloDao = db.cicloTarjetaDao()

        db.withTransaction {
            // 1) Limpiar lo transaccional (no tocamos categorías/cuentas/config/preferencias).
            movDao.borrarTodos()
            oblDao.borrarInstancias()
            oblDao.borrarObligaciones()
            credDao.borrarTodas()
            catalogo.borrarConceptos()
            catalogo.borrarLugares()
            interDao.borrarTodas()
            cicloDao.borrarTodos()   // overrides de fechas de tarjeta -> vuelven a la estimación

            // 2) Config del escenario.
            catalogo.upsertConfig(
                Config(
                    id = 1,
                    diaCobro = 28,
                    montoAhorroFijo = p(5000),       // [ajustar]
                    tarjetaDiaCierre = 2,            // ejemplo: cierra el 2
                    tarjetaDiaVencimiento = 16,      // y vence el 16
                    tipoCambioDefault = 4000
                )
            )

            // Cuentas e ids.
            val opUyu = cuentaDao.getPorTipoYMoneda(TipoCuenta.DEBITO, Moneda.UYU)!!.id
            val opUsd = cuentaDao.getPorTipoYMoneda(TipoCuenta.DEBITO, Moneda.USD)!!.id
            val ahorro = cuentaDao.getActivas().first { it.tipo == TipoCuenta.AHORRO }.id

            // Categorías por nombre.
            val cats = catalogo.getCategorias().associateBy { it.nombre }
            fun cat(nombre: String): Long = cats[nombre]?.id ?: cats.values.first().id

            // 3) Lugares.
            val idBistro = catalogo.insertLugar(
                Lugar(
                    nombre = "Bistró del Centro", zona = "Centro", costoTipico = p(1900),
                    moneda = Moneda.UYU, categoria = "restaurante",
                    notas = "muy bueno, fui con amigos"
                )
            )
            val idHeladeria = catalogo.insertLugar(
                Lugar(
                    nombre = "Heladería Artesanal", zona = null, costoTipico = p(480),
                    moneda = Moneda.UYU, categoria = "heladería",
                    notas = "la mejor de la zona"
                )
            )

            // 4) Consumibles (conceptos + compras con fechas, para "¿cuánto me duró?").
            val idGas = catalogo.insertConcepto(ConceptoConsumo(nombre = "Gas", categoriaId = cat("Hogar")))
            val idMascota = catalogo.insertConcepto(ConceptoConsumo(nombre = "Comida de mascota", categoriaId = cat("Mascota")))
            // Gas: previa 02/12/2025 y última 10/05/2026.
            egreso(movDao, opUyu, p(1300), fecha(2025, 12, 2), cat("Hogar"), conceptoId = idGas, obs = "gas")
            egreso(movDao, opUyu, p(1400), fecha(2026, 5, 10), cat("Hogar"), conceptoId = idGas, obs = "gas")
            // Comida de mascota: previa 18/04 y última 05/06.
            egreso(movDao, opUyu, p(2300), fecha(2026, 4, 18), cat("Mascota"), conceptoId = idMascota, obs = "comida de mascota")
            egreso(movDao, opUyu, p(2300), fecha(2026, 6, 5), cat("Mascota"), conceptoId = idMascota, obs = "comida de mascota")

            // 5) Obligaciones PAGADAS de este ciclo (instancia pagada + movimiento de pago).
            val idAlquiler = obligacionPagada(oblDao, movDao, opUyu, "Alquiler", p(20000), cat("Vivienda"), 1)
            val idGc = obligacionPagada(oblDao, movDao, opUyu, "Gastos comunes", p(3000), cat("Vivienda"), 1)
            obligacionPagada(oblDao, movDao, opUyu, "Internet", p(1200), cat("Servicios"), 15)
            val idCelular = obligacionPagada(oblDao, movDao, opUyu, "Celular", p(900), cat("Servicios"), 15)
            obligacionPagada(oblDao, movDao, opUyu, "Transporte", p(1000), cat("Transporte"), 5)
            val idGimnasio = obligacionPagada(oblDao, movDao, opUyu, "Gimnasio", p(1500), cat("Salud/actividad"), 10)
            obligacionPagada(oblDao, movDao, opUyu, "Suscripciones", p(600), cat("Fijos personales"), 12)
            obligacionPagada(oblDao, movDao, opUyu, "Veterinaria", p(1200), cat("Mascota"), 8)

            // Luz: variable, facturada $2.200, vence 27/06 (en 2 días) — NO pagada.
            val oblLuz = oblDao.insertObligacion(
                Obligacion(concepto = "Luz", categoriaId = cat("Servicios"), moneda = Moneda.UYU,
                    montoEstimado = null, esVariable = true, diaVencimiento = 27)
            )
            oblDao.insertInstancia(
                ObligacionInstancia(obligacionId = oblLuz, concepto = "Luz", periodo = CICLO,
                    monto = p(2200), moneda = Moneda.UYU, fechaVencimiento = LocalDate.of(2026, 6, 27),
                    estado = EstadoInstancia.FACTURADA)
            )

            // Impuestos: fija $1.500, venció el 20/06 — PENDIENTE (vencida e impaga).
            val oblImp = oblDao.insertObligacion(
                Obligacion(concepto = "Impuestos", categoriaId = cat("Tributos"), moneda = Moneda.UYU,
                    montoEstimado = p(1500), esVariable = false, diaVencimiento = 20)
            )
            oblDao.insertInstancia(
                ObligacionInstancia(obligacionId = oblImp, concepto = "Impuestos", periodo = CICLO,
                    monto = p(1500), moneda = Moneda.UYU, fechaVencimiento = LocalDate.of(2026, 6, 20),
                    estado = EstadoInstancia.PENDIENTE)
            )

            // 5b) CICLOS ANTERIORES (mayo y abril), ya pagados. Alimentan la sección "Ciclos
            //     anteriores" de Vencimientos. El alquiler era más barato antes ($19.500) que ahora
            //     ($20.000): se ve la suba. La luz (variable) cambia mes a mes, como en la vida real.
            val may = CICLO.minusMonths(1)
            val abr = CICLO.minusMonths(2)
            instanciaPasada(oblDao, idAlquiler, "Alquiler", may, p(19500), 1)
            instanciaPasada(oblDao, idGc, "Gastos comunes", may, p(2900), 1)
            instanciaPasada(oblDao, idCelular, "Celular", may, p(850), 15)
            instanciaPasada(oblDao, idGimnasio, "Gimnasio", may, p(1500), 10)
            instanciaPasada(oblDao, oblLuz, "Luz", may, p(2300), 27)
            instanciaPasada(oblDao, oblImp, "Impuestos", may, p(1500), 20)
            instanciaPasada(oblDao, idAlquiler, "Alquiler", abr, p(19500), 1)
            instanciaPasada(oblDao, idGc, "Gastos comunes", abr, p(2800), 1)
            instanciaPasada(oblDao, idCelular, "Celular", abr, p(800), 15)
            instanciaPasada(oblDao, idGimnasio, "Gimnasio", abr, p(1500), 10)
            instanciaPasada(oblDao, oblLuz, "Luz", abr, p(1900), 27)

            // Plantillas de tarjeta (el monto se deriva de las compras de crédito).
            oblDao.insertObligacion(
                Obligacion(concepto = "Tarjeta de crédito", categoriaId = cat("Tarjeta/financiero"),
                    moneda = Moneda.UYU, montoEstimado = null, esVariable = true, diaVencimiento = 5)
            )
            oblDao.insertObligacion(
                Obligacion(concepto = "Tarjeta de crédito", categoriaId = cat("Tarjeta/financiero"),
                    moneda = Moneda.USD, montoEstimado = null, esVariable = true, diaVencimiento = 5)
            )

            // 6) Gastos del ciclo (débito) — memoria consultable.
            egreso(movDao, opUyu, p(4200), fecha(2026, 6, 4), cat("Super"), obs = "super")
            egreso(movDao, opUyu, p(3800), fecha(2026, 6, 13), cat("Super"), obs = "super")
            egreso(movDao, opUyu, p(4000), fecha(2026, 6, 22), cat("Super"), obs = "super")
            egreso(movDao, opUyu, p(520), fecha(2026, 6, 6), cat("Comida"), obs = "almuerzo")
            egreso(movDao, opUyu, p(610), fecha(2026, 6, 16), cat("Comida"), obs = "almuerzo")
            egreso(movDao, opUyu, p(480), fecha(2026, 6, 23), cat("Comida"), obs = "almuerzo")
            // Ocio/extra — ejemplos para las demos.
            egreso(movDao, opUyu, p(480), fecha(2026, 6, 7), cat("Ocio/extra"), lugarId = idHeladeria,
                obs = "el mejor helado de la zona")
            egreso(movDao, opUyu, p(1900), fecha(2026, 6, 14), cat("Ocio/extra"), lugarId = idBistro,
                obs = "con amigos")
            egreso(movDao, opUyu, p(900), fecha(2026, 6, 21), cat("Ocio/extra"), obs = "salida después del trabajo")

            // 7) Tarjeta de crédito — compras del ciclo (derivan el resumen).
            //    TV en 6 cuotas (total $54.000), arrancó en mayo -> al ciclo actual le toca la 2/6.
            credDao.insert(
                CompraCredito(concepto = "Televisor", montoTotal = p(54000), moneda = Moneda.UYU,
                    cantidadCuotas = 6, cicloInicio = YearMonth.of(2026, 5),
                    fechaCompra = LocalDate.of(2026, 5, 15), categoriaId = cat("Hogar"),
                    observaciones = "TV en 6 cuotas")
            )
            // Ropa $2.500 en un pago, este ciclo.
            credDao.insert(
                CompraCredito(concepto = "Ropa", montoTotal = p(2500), moneda = Moneda.UYU,
                    cantidadCuotas = 1, cicloInicio = CICLO, fechaCompra = LocalDate.of(2026, 6, 9),
                    categoriaId = cat("Ocio/extra"))
            )
            // Compras chicas en dólares US$30, este ciclo.
            credDao.insert(
                CompraCredito(concepto = "Compras en dólares", montoTotal = 30L * 100, moneda = Moneda.USD,
                    cantidadCuotas = 1, cicloInicio = CICLO, fechaCompra = LocalDate.of(2026, 6, 10),
                    categoriaId = cat("Tarjeta/financiero"))
            )
            // Notebook en 6 cuotas (total $48.000), arrancó en FEBRERO -> da estados de cuenta en
            // los ciclos pasados (feb/mar/abr) para poblar "ver estados de cuentas pasados".
            credDao.insert(
                CompraCredito(concepto = "Notebook", montoTotal = p(24000), moneda = Moneda.UYU,
                    cantidadCuotas = 6, cicloInicio = YearMonth.of(2026, 2),
                    fechaCompra = LocalDate.of(2026, 2, 20), categoriaId = cat("Hogar"),
                    observaciones = "Notebook en 6 cuotas")
            )

            // Resúmenes de tarjeta de ciclos PREVIOS, ya CERRADOS y PAGADOS en pesos: dejan un
            // historial genuino y muestran cómo se ve un resumen saldado en el archivo.
            for (off in 1..4) {
                val c = CICLO.minusMonths(off.toLong())
                cicloDao.upsert(
                    CicloTarjeta(
                        ciclo = c,
                        cierre = LocalDate.of(c.year, c.monthValue, 2),
                        vencimiento = LocalDate.of(c.year, c.monthValue, 16),
                        pagadoUyu = true
                    )
                )
            }

            // 8) Anclas de saldo (ajustes), fecha ~28/05 post-cobro y post-ahorro.
            //    Operativa UYU: anclamos arriba; los egresos del ciclo la bajan a ~$24.000.
            val anclaUyu = p(24000) + sumaEgresosUyu()
            ancla(movDao, opUyu, anclaUyu, Moneda.UYU, "Saldo post-cobro")
            ancla(movDao, opUsd, 60L * 100, Moneda.USD, "Saldo en dólares")
            ancla(movDao, ahorro, p(5000), Moneda.UYU, "Ahorro del ciclo")
        }
    }

    /** Suma de los egresos UYU que sembramos (para calcular el ancla y que el saldo dé ~$24.000). */
    private fun sumaEgresosUyu(): Long {
        val pagos = listOf(20000, 3000, 1200, 900, 1000, 1500, 600, 1200)      // obligaciones pagadas
        val super_ = listOf(4200, 3800, 4000)
        val comida = listOf(520, 610, 480)
        val ocio = listOf(480, 1900, 900)
        val mascota = listOf(2300, 2300)
        val gas = listOf(1300, 1400)
        val total = (pagos + super_ + comida + ocio + mascota + gas).sum()
        return total.toLong() * 100
    }

    private suspend fun egreso(
        movDao: com.example.asistente.data.dao.MovimientoDao,
        cuentaId: Long,
        montoCent: Long,
        fechaHora: Instant,
        categoriaId: Long?,
        lugarId: Long? = null,
        conceptoId: Long? = null,
        obs: String? = null,
        medio: MedioPago = MedioPago.DEBITO,
        moneda: Moneda = Moneda.UYU
    ) {
        movDao.insert(
            Movimiento(
                fechaHora = fechaHora, tipo = TipoMovimiento.EGRESO, monto = montoCent, moneda = moneda,
                cuentaId = cuentaId, medio = medio, categoriaId = categoriaId, lugarId = lugarId,
                conceptoId = conceptoId, observaciones = obs, origen = "seed"
            )
        )
    }

    private suspend fun ancla(
        movDao: com.example.asistente.data.dao.MovimientoDao,
        cuentaId: Long,
        montoCent: Long,
        moneda: Moneda,
        obs: String
    ) {
        movDao.insert(
            Movimiento(
                fechaHora = fecha(2026, 5, 28), tipo = TipoMovimiento.INGRESO, monto = montoCent,
                moneda = moneda, cuentaId = cuentaId, esAjuste = true, observaciones = obs, origen = "seed"
            )
        )
    }

    private suspend fun obligacionPagada(
        oblDao: com.example.asistente.data.dao.ObligacionDao,
        movDao: com.example.asistente.data.dao.MovimientoDao,
        cuentaId: Long,
        concepto: String,
        montoCent: Long,
        categoriaId: Long,
        diaVenc: Int
    ): Long {
        val oblId = oblDao.insertObligacion(
            Obligacion(concepto = concepto, categoriaId = categoriaId, moneda = Moneda.UYU,
                montoEstimado = montoCent, esVariable = false, diaVencimiento = diaVenc)
        )
        val venc = LocalDate.of(2026, 6, diaVenc)
        val instId = oblDao.insertInstancia(
            ObligacionInstancia(obligacionId = oblId, concepto = concepto, periodo = CICLO,
                monto = montoCent, moneda = Moneda.UYU, fechaVencimiento = venc,
                estado = EstadoInstancia.PAGADA)
        )
        movDao.insert(
            Movimiento(
                fechaHora = venc.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant(),
                tipo = TipoMovimiento.EGRESO, monto = montoCent, moneda = Moneda.UYU, cuentaId = cuentaId,
                medio = MedioPago.DEBITO, categoriaId = categoriaId, obligacionInstanciaId = instId,
                observaciones = "Pago: $concepto", origen = "seed"
            )
        )
        return oblId
    }

    /**
     * Instancia de un ciclo PASADO (solo la fila, sin movimiento de pago: así no toca el saldo
     * actual, que ya está anclado). Alimenta la sección "Ciclos anteriores" de Vencimientos.
     */
    private suspend fun instanciaPasada(
        oblDao: com.example.asistente.data.dao.ObligacionDao,
        oblId: Long?,
        concepto: String,
        periodo: YearMonth,
        montoCent: Long?,
        diaVenc: Int,
        estado: EstadoInstancia = EstadoInstancia.PAGADA,
        moneda: Moneda = Moneda.UYU
    ) {
        val dia = minOf(diaVenc, periodo.lengthOfMonth())
        oblDao.insertInstancia(
            ObligacionInstancia(
                obligacionId = oblId, concepto = concepto, periodo = periodo,
                monto = montoCent, moneda = moneda,
                fechaVencimiento = LocalDate.of(periodo.year, periodo.monthValue, dia),
                estado = estado
            )
        )
    }
}
