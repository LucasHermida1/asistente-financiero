package com.example.asistente.data

/**
 * SEED INICIAL. Deja la base lista para usarse: las categorías cerradas,
 * las 3 cuentas y la fila única de config.
 *
 * Es IDEMPOTENTE: si ya hay categorías, no hace nada. Por eso se puede
 * llamar en cada arranque sin miedo a duplicar (ver AsistenteApp).
 */
object Seed {

    // Categorías de GASTO. "Ocio/extra" incluye salidas.
    private val categoriasGasto = listOf(
        "Vivienda", "Servicios", "Transporte", "Comida", "Super",
        "Ocio/extra", "Mascota", "Salud/actividad", "Fijos personales",
        "Hogar", "Tributos", "Tarjeta/financiero", "Ahorro"
    )

    private val categoriasIngreso = listOf("Sueldo", "Freelance", "Otros")

    suspend fun seedIfEmpty(db: AppDatabase) {
        val catalogo = db.catalogoDao()
        if (catalogo.countCategorias() > 0) return   // ya sembrado -> salgo

        // 1) Categorías
        val categorias = categoriasGasto.map { Categoria(nombre = it, tipo = TipoCategoria.GASTO) } +
            categoriasIngreso.map { Categoria(nombre = it, tipo = TipoCategoria.INGRESO) }
        catalogo.insertCategorias(categorias)

        // 2) Las 3 cuentas. El saldo arranca en 0: se ajusta por voz
        //    diciéndole "hoy tengo X" (genera un ajuste en el ledger).
        val cuentaDao = db.cuentaDao()
        cuentaDao.insert(Cuenta(nombre = "Operativa UYU", tipo = TipoCuenta.DEBITO, moneda = Moneda.UYU))
        cuentaDao.insert(Cuenta(nombre = "Operativa USD", tipo = TipoCuenta.DEBITO, moneda = Moneda.USD))
        cuentaDao.insert(Cuenta(nombre = "Ahorro", tipo = TipoCuenta.AHORRO, moneda = Moneda.UYU))

        // 3) Config (fila única id = 1).
        //    diaCobro y tipo de cambio son valores por defecto; los días de
        //    CIERRE y VENCIMIENTO de la tarjeta son PLACEHOLDERS. Se ajustan por
        //    voz ("mi tarjeta cierra el 25 y vence el 5") o tocando estos valores.
        catalogo.upsertConfig(
            Config(
                id = 1,
                diaCobro = 28,
                montoAhorroFijo = 0,           // objetivo de referencia opcional (monto fijo a ahorro al cobrar)
                tarjetaDiaCierre = 1,          // PLACEHOLDER — ajustar
                tarjetaDiaVencimiento = 15,    // PLACEHOLDER — ajustar
                tipoCambioDefault = 4000       // 40,00 UYU/USD
            )
        )

        // 4) Preferencias de IA por defecto (editables desde Ajustes).
        db.preferenciasDao().upsert(Preferencias())
    }
}
