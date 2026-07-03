package com.example.asistente.data

/**
 * SEED DE OBLIGACIONES FIJAS (datos de EJEMPLO) — plantillas de gastos recurrentes, sin
 * instancias: las instancias del ciclo las genera el repo con generarInstanciasDelCiclo.
 * Es lo que se siembra al "resetear para el nuevo ciclo": deja la app limpia pero con los
 * vencimientos recurrentes listos. Los montos son de muestra; se ajustan por voz si cambian.
 * Edita esta lista para reflejar tus propias obligaciones fijas.
 *
 * NO incluye la tarjeta: su resumen se deriva de compras_credito, no de una plantilla.
 */
object SeedReal {

    private fun p(pesos: Int): Long = pesos.toLong() * 100

    /** concepto, categoría, díaVenc, esVariable, montoEstimado(centavos, null si variable) */
    private data class Fija(
        val concepto: String,
        val categoria: String,
        val dia: Int,
        val variable: Boolean,
        val monto: Long?
    )

    private val fijas = listOf(
        Fija("Alquiler", "Vivienda", 1, false, p(20000)),
        Fija("Gastos comunes", "Vivienda", 1, false, p(3000)),
        Fija("Internet", "Servicios", 15, false, p(1200)),
        Fija("Celular", "Servicios", 15, false, p(900)),
        Fija("Transporte", "Transporte", 5, false, p(1000)),
        Fija("Gimnasio", "Salud/actividad", 10, false, p(1500)),
        Fija("Suscripciones", "Fijos personales", 12, false, p(600)),
        Fija("Luz", "Servicios", 27, true, null),            // variable: se factura cada mes
        Fija("Impuestos", "Tributos", 20, false, p(1500))
    )

    suspend fun sembrarObligacionesFijas(db: AppDatabase) {
        val oblDao = db.obligacionDao()
        val cats = db.catalogoDao().getCategorias().associateBy { it.nombre }
        val fallback = cats.values.firstOrNull()?.id ?: return

        // Idempotente: no recrea una plantilla activa que ya exista (por concepto).
        val existentes = oblDao.getObligacionesActivas().map { it.concepto.trim().lowercase() }.toSet()
        for (f in fijas) {
            if (f.concepto.trim().lowercase() in existentes) continue
            oblDao.insertObligacion(
                Obligacion(
                    concepto = f.concepto,
                    categoriaId = cats[f.categoria]?.id ?: fallback,
                    moneda = Moneda.UYU,
                    montoEstimado = f.monto,
                    esVariable = f.variable,
                    tipoRecurrencia = TipoRecurrencia.MENSUAL,
                    diaVencimiento = f.dia
                )
            )
        }
    }
}
