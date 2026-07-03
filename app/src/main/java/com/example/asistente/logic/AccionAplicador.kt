package com.example.asistente.logic

import com.example.asistente.api.AccionDto
import com.example.asistente.data.Categoria
import com.example.asistente.data.AsistenteRepository
import com.example.asistente.data.Cuenta
import com.example.asistente.data.Lugar
import com.example.asistente.data.MedioPago
import com.example.asistente.data.Moneda
import com.example.asistente.data.TipoCuenta
import java.time.LocalDate
import java.time.YearMonth

/**
 * Traduce las AccionDto que devuelve Claude (con nombres en texto) a operaciones
 * concretas del repositorio (con ids). Acá vive el "matching" de cuentas y
 * categorías por nombre, para no obligar a Claude a conocer ids exactos.
 *
 * Devuelve una lista de líneas con lo que efectivamente pasó (para loguear/mostrar).
 */
class AccionAplicador(private val repo: AsistenteRepository) {

    suspend fun aplicar(acciones: List<AccionDto>): List<String> {
        if (acciones.isEmpty()) return emptyList()

        val cuentas = repo.cuentasActivas()
        val categorias = repo.categorias()
        // Mutable: si una acción crea un lugar nuevo, las siguientes del mismo lote lo encuentran.
        val lugares = repo.lugares().toMutableList()
        val config = repo.config()
        val tcDefault = config?.tipoCambioDefault ?: 4000

        val hechos = mutableListOf<String>()
        for (a in acciones) {
            when (a.tipo) {
                "registrar_egreso" -> {
                    val cuenta = resolverCuenta(a.cuenta, a.moneda, cuentas) ?: continue
                    val monto = a.montoCentavos ?: continue
                    val catId = resolverCategoria(a.categoria, categorias)?.id
                    repo.registrarEgreso(
                        cuentaId = cuenta.id,
                        montoCentavos = monto,
                        moneda = cuenta.moneda,
                        categoriaId = catId,
                        medio = resolverMedio(a.medio),
                        // Si el usuario nombra un lugar que no existe, lo damos de alta al pasar
                        // (así "gasté X en el bar Tal" también lo guarda en el mini-CRM).
                        lugarId = resolverOCrearLugar(a.lugar, lugares)?.id,
                        // Consumible (gas, comida de mascota): resuelve/crea el concepto para poder
                        // responder después "¿cuánto me duró?".
                        conceptoId = a.concepto?.let { repo.resolverOCrearConcepto(it, catId) },
                        observaciones = a.observaciones
                    )
                    hechos += "Egreso $monto en ${cuenta.nombre}"
                }

                "registrar_ingreso" -> {
                    val cuenta = resolverCuenta(a.cuenta, a.moneda, cuentas) ?: continue
                    val monto = a.montoCentavos ?: continue
                    repo.registrarIngreso(
                        cuentaId = cuenta.id,
                        montoCentavos = monto,
                        moneda = cuenta.moneda,
                        categoriaId = resolverCategoria(a.categoria, categorias)?.id,
                        observaciones = a.observaciones
                    )
                    hechos += "Ingreso $monto en ${cuenta.nombre}"
                }

                "ajustar_saldo" -> {
                    val cuenta = resolverCuenta(a.cuenta, a.moneda, cuentas) ?: continue
                    val objetivo = a.saldoObjetivoCentavos ?: continue
                    repo.ajustarSaldo(cuenta.id, objetivo)
                    hechos += "Ajuste de ${cuenta.nombre} a $objetivo"
                }

                // Giro entre monedas, en cualquier sentido. El nombre de la acción
                // marca la dirección; "girar" suelto se interpreta por el campo direccion.
                "girar_uyu_usd", "girar_usd_uyu", "girar" -> {
                    val uyu = cuentas.firstOrNull { it.moneda == Moneda.UYU && it.tipo == TipoCuenta.DEBITO } ?: continue
                    val usd = cuentas.firstOrNull { it.moneda == Moneda.USD } ?: continue
                    val montoUyu = a.montoUyuCentavos ?: continue
                    val montoUsd = a.montoUsdCentavos ?: continue
                    val tc = a.tipoCambioX100 ?: tcDefault
                    val aPesos = a.tipo == "girar_usd_uyu" ||
                        a.direccion?.let { d -> d.contains("peso", true) || d.contains("uyu", true) } == true
                    if (aPesos) {
                        repo.girar(usd.id, montoUsd, Moneda.USD, uyu.id, montoUyu, Moneda.UYU, tc)
                        hechos += "Giro $montoUsd USD -> $montoUyu UYU"
                    } else {
                        repo.girar(uyu.id, montoUyu, Moneda.UYU, usd.id, montoUsd, Moneda.USD, tc)
                        hechos += "Giro $montoUyu UYU -> $montoUsd USD"
                    }
                }

                "pagar_obligacion" -> {
                    val instancia = a.instanciaId ?: continue
                    val cuenta = resolverCuenta(a.cuenta, a.moneda, cuentas)
                    val monto = a.montoCentavos
                    if (monto != null && cuenta != null) {
                        val movId = repo.pagarInstancia(
                            instanciaId = instancia,
                            cuentaId = cuenta.id,
                            montoCentavos = monto,
                            categoriaId = resolverCategoria(a.categoria, categorias)?.id
                        )
                        // movId null = ya estaba pagada (o no existe): no se duplicó el egreso.
                        hechos += if (movId != null) "Pago de obligación #$instancia"
                            else "Obligación #$instancia ya estaba paga (no se duplicó)"
                    } else {
                        // Sin monto/cuenta explícitos: pagamos con el monto facturado y la operativa
                        // de su moneda. Si no se puede (falta facturar), avisamos en vez de fingir éxito.
                        val ok = repo.pagarVencimiento(instancia)
                        hechos += if (ok) "Pago de obligación #$instancia"
                            else "No pude pagar #$instancia (falta el monto facturado o la cuenta, o ya estaba paga)"
                    }
                }

                "facturar_obligacion" -> {
                    val instancia = a.instanciaId ?: continue
                    val monto = a.montoCentavos ?: continue
                    repo.facturarInstancia(instancia, monto)
                    hechos += "Factura cargada en obligación #$instancia"
                }

                "crear_obligacion" -> {
                    val concepto = a.concepto ?: continue
                    val dia = a.diaVencimiento ?: continue
                    // No recrear una plantilla que ya existe (evita vencimientos duplicados).
                    if (repo.obligacionesActivas().any { it.concepto.equals(concepto.trim(), ignoreCase = true) }) {
                        hechos += "Obligación '$concepto' ya existía (no la dupliqué)"
                        continue
                    }
                    val cat = resolverCategoria(a.categoria, categorias)
                        ?: categorias.firstOrNull()
                        ?: continue
                    val moneda = if (a.moneda?.equals("USD", true) == true) Moneda.USD else Moneda.UYU
                    val esVar = a.esVariable ?: (a.montoCentavos == null)
                    repo.crearObligacion(
                        concepto = concepto,
                        categoriaId = cat.id,
                        moneda = moneda,
                        montoEstimadoCentavos = a.montoCentavos,
                        esVariable = esVar,
                        diaVencimiento = dia,
                        intervaloMeses = a.intervaloMeses
                    )
                    hechos += "Obligación creada: $concepto"
                }

                "registrar_compra_credito" -> {
                    val monto = a.montoTotalCentavos ?: a.montoCentavos ?: continue
                    val moneda = if (a.moneda?.equals("USD", true) == true) Moneda.USD else Moneda.UYU
                    val cat = resolverCategoria(a.categoria, categorias)
                        ?: categorias.firstOrNull { it.nombre.equals("Tarjeta/financiero", true) }
                        ?: categorias.firstOrNull()
                        ?: continue
                    val ciclo = a.cicloInicio?.let {
                        try { YearMonth.parse(it) } catch (e: Exception) { null }
                    } ?: YearMonth.now()
                    val cuotas = (a.cantidadCuotas ?: 1).coerceAtLeast(1)
                    repo.registrarCompraCredito(
                        concepto = a.concepto ?: "Compra",
                        montoTotalCentavos = monto,
                        moneda = moneda,
                        cantidadCuotas = cuotas,
                        cicloInicio = ciclo,
                        categoriaId = cat.id,
                        observaciones = a.observaciones
                    )
                    hechos += "Compra crédito $monto ($cuotas cuotas)"
                }

                "crear_lugar" -> {
                    val nombre = a.lugar?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                    val existente = resolverLugar(nombre, lugares)
                    if (existente != null) {
                        hechos += "Lugar ya existía: ${existente.nombre}"
                        continue
                    }
                    val id = repo.crearLugar(
                        nombre = nombre,
                        zona = a.zona,
                        categoria = a.categoria,
                        costoTipicoCentavos = a.montoCentavos,
                        notas = a.observaciones
                    )
                    lugares += Lugar(id = id, nombre = nombre, zona = a.zona, categoria = a.categoria)
                    hechos += "Lugar creado: $nombre"
                }

                "ajustar_ciclo_tarjeta" -> {
                    val ciclo = a.ciclo?.let { runCatching { YearMonth.parse(it) }.getOrNull() }
                        ?: YearMonth.now()
                    val cierre = a.cierre?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    val venc = a.vencimiento?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    if (cierre == null && venc == null) continue   // nada que fijar
                    repo.ajustarCicloTarjeta(ciclo, cierre, venc)
                    hechos += "Fechas tarjeta $ciclo: cierre=${cierre ?: "—"} venc=${venc ?: "—"}"
                }

                // ---- Pago del resumen de tarjeta (por ciclo y moneda) ----
                "pagar_tarjeta", "pagar_resumen_tarjeta" -> {
                    val ciclo = a.ciclo?.let { runCatching { YearMonth.parse(it) }.getOrNull() } ?: YearMonth.now()
                    val moneda = if (a.moneda?.equals("USD", true) == true) Moneda.USD else Moneda.UYU
                    val ok = repo.pagarResumenTarjeta(ciclo, moneda)
                    hechos += if (ok) "Tarjeta $ciclo ($moneda) pagada"
                        else "No pude pagar la tarjeta $ciclo (todavía no cerró, no hay monto, o ya estaba paga)"
                }

                // ---- Ahorro dinámico (operativa -> Ahorro) ----
                "mover_a_ahorro", "ahorrar" -> {
                    val monto = a.montoCentavos ?: continue
                    if (repo.moverAAhorro(monto)) hechos += "A ahorro: $monto"
                }

                "retirar_ahorro", "sacar_ahorro" -> {
                    val monto = a.montoCentavos ?: continue
                    if (repo.retirarDeAhorro(monto)) hechos += "Retiro de ahorro: $monto"
                }

                // ---- Corrección / reversa de movimientos ----
                "eliminar_movimiento", "anular_movimiento", "revertir_movimiento" -> {
                    val id = a.movimientoId ?: continue
                    val r = repo.eliminarMovimiento(id)
                    hechos += if (r != null) "$r #$id" else "Movimiento #$id no existe"
                }

                "editar_movimiento", "corregir_movimiento" -> {
                    val id = a.movimientoId ?: continue
                    repo.editarMovimiento(id, a.montoCentavos, resolverCategoria(a.categoria, categorias)?.id, a.observaciones)
                    hechos += "Movimiento #$id corregido"
                }

                "eliminar_todos_los_movimientos", "eliminar_todos_los_gastos", "borrar_movimientos" -> {
                    repo.eliminarTodosLosMovimientos()
                    hechos += "Borré todos los movimientos"
                }

                // ---- Gestión a fondo de vencimientos ----
                "editar_vencimiento" -> {
                    val inst = a.instanciaId ?: continue
                    val fecha = a.fecha?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    repo.editarVencimiento(inst, a.montoCentavos, fecha, a.concepto)
                    hechos += "Vencimiento #$inst editado"
                }

                "eliminar_vencimiento", "borrar_vencimiento" -> {
                    val inst = a.instanciaId ?: continue
                    repo.eliminarVencimiento(inst)
                    hechos += "Vencimiento #$inst eliminado"
                }

                "desmarcar_pago", "desmarcar_pagado" -> {
                    val inst = a.instanciaId ?: continue
                    val ok = repo.desmarcarPagoVencimiento(inst)
                    hechos += if (ok) "Pago de #$inst revertido" else "Vencimiento #$inst no estaba pago"
                }

                "eliminar_obligacion", "dar_de_baja_obligacion" -> {
                    val concepto = a.concepto?.takeIf { it.isNotBlank() } ?: continue
                    val ok = repo.eliminarObligacionPorConcepto(concepto)
                    hechos += if (ok) "Obligación '$concepto' dada de baja" else "No encontré la obligación '$concepto'"
                }

                // ---- Acciones masivas / nuevo ciclo ----
                "resetear_vencimientos", "regenerar_vencimientos", "nuevo_ciclo_vencimientos" -> {
                    repo.resetearVencimientosDelCiclo(YearMonth.now())
                    hechos += "Vencimientos del ciclo regenerados"
                }

                "reset_total", "empezar_de_cero", "resetear_todo" -> {
                    repo.resetParaNuevoCiclo(sembrarFijas = true)
                    hechos += "App reseteada para el nuevo ciclo (con tus fijos)"
                }

                "consulta" -> { /* no modifica nada */ }
            }
        }
        return hechos
    }

    /* ---- Resolución de nombres -> entidades ---- */

    private fun resolverCuenta(cuenta: String?, moneda: String?, cuentas: List<Cuenta>): Cuenta? {
        val texto = (cuenta ?: "").lowercase()
        // Ahorro primero (es la única cuenta AHORRO).
        if (texto.contains("ahorro")) {
            return cuentas.firstOrNull { it.tipo == TipoCuenta.AHORRO }
        }
        // Por moneda explícita o por palabra "dólar/usd".
        val esUsd = moneda?.equals("USD", true) == true ||
            texto.contains("usd") || texto.contains("dolar") || texto.contains("dólar")
        val monedaBuscada = if (esUsd) Moneda.USD else Moneda.UYU
        return cuentas.firstOrNull { it.moneda == monedaBuscada && it.tipo == TipoCuenta.DEBITO }
            ?: cuentas.firstOrNull { it.moneda == monedaBuscada }
    }

    private fun resolverCategoria(nombre: String?, categorias: List<Categoria>): Categoria? {
        if (nombre.isNullOrBlank()) return null
        return categorias.firstOrNull { it.nombre.equals(nombre, ignoreCase = true) }
            ?: categorias.firstOrNull { it.nombre.contains(nombre, ignoreCase = true) }
    }

    private fun resolverMedio(medio: String?): MedioPago =
        if (medio?.equals("CREDITO", true) == true) MedioPago.CREDITO else MedioPago.DEBITO

    /** Matchea el lugar por nombre (exacto, o por contención en cualquier sentido). */
    private fun resolverLugar(nombre: String?, lugares: List<Lugar>): Lugar? {
        if (nombre.isNullOrBlank()) return null
        return lugares.firstOrNull { it.nombre.equals(nombre, ignoreCase = true) }
            ?: lugares.firstOrNull {
                it.nombre.contains(nombre, ignoreCase = true) || nombre.contains(it.nombre, ignoreCase = true)
            }
    }

    /**
     * Resuelve el lugar por nombre; si no existe, lo da de alta (mínimo: nombre) y
     * lo agrega a la lista en memoria para que el resto del lote lo encuentre.
     */
    private suspend fun resolverOCrearLugar(nombre: String?, lugares: MutableList<Lugar>): Lugar? {
        if (nombre.isNullOrBlank()) return null
        resolverLugar(nombre, lugares)?.let { return it }
        val limpio = nombre.trim()
        val id = repo.crearLugar(nombre = limpio)
        val nuevo = Lugar(id = id, nombre = limpio)
        lugares += nuevo
        return nuevo
    }
}
