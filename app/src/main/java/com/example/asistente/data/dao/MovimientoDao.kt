package com.example.asistente.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.asistente.data.Movimiento
import kotlinx.coroutines.flow.Flow

/**
 * El ledger. Acá se registra cada ingreso/egreso y se consultan históricos.
 * Las consultas históricas (RAG casero) salen de acá: la app recorta lo
 * relevante y se lo pasa a Claude, en vez de mandarle todo.
 */
@Dao
interface MovimientoDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(movimiento: Movimiento): Long

    /** Para giros/transferencias: inserta las dos patas ligadas por grupoId. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(movimientos: List<Movimiento>): List<Long>

    @Query("SELECT * FROM movimientos WHERE id = :id")
    suspend fun getById(id: Long): Movimiento?

    /** Todas las patas de un giro/transferencia (ligadas por grupoId). */
    @Query("SELECT * FROM movimientos WHERE grupoId = :grupoId")
    suspend fun getPorGrupo(grupoId: String): List<Movimiento>

    /** Los movimientos (egresos) que pagaron una instancia de obligación. Para revertir un pago. */
    @Query("SELECT * FROM movimientos WHERE obligacionInstanciaId = :instanciaId")
    suspend fun getPorInstancia(instanciaId: Long): List<Movimiento>

    @Query("UPDATE movimientos SET observaciones = :obs WHERE id = :id")
    suspend fun actualizarObservacion(id: Long, obs: String?)

    /** Cambia solo el monto (para mantener un pago en sincronía si se edita su vencimiento). */
    @Query("UPDATE movimientos SET monto = :monto WHERE id = :id")
    suspend fun actualizarMonto(id: Long, monto: Long)

    /** Edición de un movimiento ya cargado (corregir monto/categoría/nota). */
    @Query("UPDATE movimientos SET monto = :monto, categoriaId = :categoriaId, observaciones = :obs WHERE id = :id")
    suspend fun editar(id: Long, monto: Long, categoriaId: Long?, obs: String?)

    /** Borra UN movimiento por id (revierte su efecto en el saldo, que es derivado). */
    @Query("DELETE FROM movimientos WHERE id = :id")
    suspend fun deleteById(id: Long)

    /** Borra todas las patas de un giro de una sola vez. */
    @Query("DELETE FROM movimientos WHERE grupoId = :grupoId")
    suspend fun deletePorGrupo(grupoId: String)

    @Query("DELETE FROM movimientos")
    suspend fun borrarTodos()

    /** Trigger reactivo: re-emite ante cualquier cambio en la tabla movimientos. */
    @Query("SELECT COUNT(*) FROM movimientos")
    fun observarCambios(): Flow<Int>

    /**
     * Historial para mostrar: cada movimiento con el nombre de su cuenta y categoría
     * ya resueltos (LEFT JOIN, por si la categoría es null en giros/ajustes).
     */
    @Query(
        """
        SELECT m.id AS id, m.fechaHora AS fechaHora, m.tipo AS tipo, m.monto AS monto,
               m.moneda AS moneda, m.medio AS medio, c.nombre AS cuenta,
               cat.nombre AS categoria, lug.nombre AS lugar, m.observaciones AS observaciones
        FROM movimientos m
        LEFT JOIN cuentas c ON c.id = m.cuentaId
        LEFT JOIN categorias cat ON cat.id = m.categoriaId
        LEFT JOIN lugares lug ON lug.id = m.lugarId
        ORDER BY m.fechaHora DESC
        LIMIT :limite
        """
    )
    suspend fun historial(limite: Int = 50): List<MovimientoVista>

    /** Igual que historial() pero REACTIVO (Flow): para la pantalla de Movimientos. */
    @Query(
        """
        SELECT m.id AS id, m.fechaHora AS fechaHora, m.tipo AS tipo, m.monto AS monto,
               m.moneda AS moneda, m.medio AS medio, c.nombre AS cuenta,
               cat.nombre AS categoria, lug.nombre AS lugar, m.observaciones AS observaciones
        FROM movimientos m
        LEFT JOIN cuentas c ON c.id = m.cuentaId
        LEFT JOIN categorias cat ON cat.id = m.categoriaId
        LEFT JOIN lugares lug ON lug.id = m.lugarId
        ORDER BY m.fechaHora DESC
        LIMIT :limite
        """
    )
    fun historialFlow(limite: Int = 200): Flow<List<MovimientoVista>>

    /** Historial reactivo filtrando por medio de pago (DEBITO / CREDITO). */
    @Query(
        """
        SELECT m.id AS id, m.fechaHora AS fechaHora, m.tipo AS tipo, m.monto AS monto,
               m.moneda AS moneda, m.medio AS medio, c.nombre AS cuenta,
               cat.nombre AS categoria, lug.nombre AS lugar, m.observaciones AS observaciones
        FROM movimientos m
        LEFT JOIN cuentas c ON c.id = m.cuentaId
        LEFT JOIN categorias cat ON cat.id = m.categoriaId
        LEFT JOIN lugares lug ON lug.id = m.lugarId
        WHERE m.medio = :medio
        ORDER BY m.fechaHora DESC
        LIMIT :limite
        """
    )
    fun historialPorMedioFlow(medio: String, limite: Int = 200): Flow<List<MovimientoVista>>

    /** Movimientos de un lugar concreto (para el detalle del lugar). */
    @Query(
        """
        SELECT m.id AS id, m.fechaHora AS fechaHora, m.tipo AS tipo, m.monto AS monto,
               m.moneda AS moneda, m.medio AS medio, c.nombre AS cuenta,
               cat.nombre AS categoria, lug.nombre AS lugar, m.observaciones AS observaciones
        FROM movimientos m
        LEFT JOIN cuentas c ON c.id = m.cuentaId
        LEFT JOIN categorias cat ON cat.id = m.categoriaId
        LEFT JOIN lugares lug ON lug.id = m.lugarId
        WHERE m.lugarId = :lugarId
        ORDER BY m.fechaHora DESC
        LIMIT :limite
        """
    )
    suspend fun movimientosDeLugar(lugarId: Long, limite: Int = 50): List<MovimientoVista>

    /** Movimientos de una cuenta concreta (para el historial de Ahorro: depósitos y retiros de Ahorro). */
    @Query(
        """
        SELECT m.id AS id, m.fechaHora AS fechaHora, m.tipo AS tipo, m.monto AS monto,
               m.moneda AS moneda, m.medio AS medio, c.nombre AS cuenta,
               cat.nombre AS categoria, lug.nombre AS lugar, m.observaciones AS observaciones
        FROM movimientos m
        LEFT JOIN cuentas c ON c.id = m.cuentaId
        LEFT JOIN categorias cat ON cat.id = m.categoriaId
        LEFT JOIN lugares lug ON lug.id = m.lugarId
        WHERE m.cuentaId = :cuentaId
        ORDER BY m.fechaHora DESC
        LIMIT :limite
        """
    )
    suspend fun movimientosDeCuenta(cuentaId: Long, limite: Int = 100): List<MovimientoVista>

    /** Rango por fecha (epoch millis). Para "qué gasté esta semana". */
    @Query("SELECT * FROM movimientos WHERE fechaHora BETWEEN :desde AND :hasta ORDER BY fechaHora DESC")
    suspend fun entreFechas(desde: Long, hasta: Long): List<Movimiento>

    /**
     * Ingresos NO-ajuste a una cuenta en un rango. Para saber cuánto se ahorró en el
     * ciclo (sumando lo que entró a Ahorro), sin contar los anclajes de saldo.
     */
    @Query(
        """
        SELECT COALESCE(SUM(monto), 0) FROM movimientos
        WHERE cuentaId = :cuentaId AND tipo = 'INGRESO' AND esAjuste = 0
          AND fechaHora BETWEEN :desde AND :hasta
        """
    )
    suspend fun ingresosNoAjuste(cuentaId: Long, desde: Long, hasta: Long): Long

    /**
     * Las dos últimas compras de un consumible (gas, comida de mascota).
     * La diferencia de fechas entre ambas responde "¿cuánto me duró?".
     */
    @Query("SELECT * FROM movimientos WHERE conceptoId = :conceptoId ORDER BY fechaHora DESC LIMIT 2")
    suspend fun ultimasDosDeConcepto(conceptoId: Long): List<Movimiento>

    /** Gasto agrupado por categoría en un rango (solo EGRESOS, no ajustes). */
    @Query(
        """
        SELECT m.categoriaId AS categoriaId,
               cat.nombre   AS categoria,
               SUM(m.monto) AS total
        FROM movimientos m
        LEFT JOIN categorias cat ON cat.id = m.categoriaId
        WHERE m.tipo = 'EGRESO'
          AND m.esAjuste = 0
          AND m.moneda = :moneda
          AND m.fechaHora BETWEEN :desde AND :hasta
        GROUP BY m.categoriaId
        ORDER BY total DESC
        """
    )
    suspend fun gastoPorCategoria(desde: Long, hasta: Long, moneda: String): List<TotalPorCategoria>
}
