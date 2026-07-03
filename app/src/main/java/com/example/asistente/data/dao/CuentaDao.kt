package com.example.asistente.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.asistente.data.Cuenta
import com.example.asistente.data.Moneda
import com.example.asistente.data.TipoCuenta

/**
 * Queries de cuentas. La idea central del modelo: el saldo NO se guarda,
 * se DERIVA con una sola query sumando el ledger. Así nunca hay un saldo
 * "desincronizado" con los movimientos.
 */
@Dao
interface CuentaDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(cuenta: Cuenta): Long

    @Update
    suspend fun update(cuenta: Cuenta)

    @Query("SELECT * FROM cuentas WHERE activa = 1 ORDER BY id")
    suspend fun getActivas(): List<Cuenta>

    @Query("SELECT * FROM cuentas WHERE id = :id")
    suspend fun getById(id: Long): Cuenta?

    @Query("SELECT * FROM cuentas WHERE tipo = :tipo AND moneda = :moneda AND activa = 1 LIMIT 1")
    suspend fun getPorTipoYMoneda(tipo: TipoCuenta, moneda: Moneda): Cuenta?

    @Query("SELECT COUNT(*) FROM cuentas")
    suspend fun count(): Int

    /**
     * Saldo derivado de UNA cuenta = saldoInicial + Σ INGRESO − Σ EGRESO.
     * COALESCE(...,0) cubre el caso "cuenta sin movimientos" (SUM daría NULL).
     */
    @Query(
        """
        SELECT
            (SELECT saldoInicial FROM cuentas WHERE id = :cuentaId)
            + COALESCE((SELECT SUM(monto) FROM movimientos WHERE cuentaId = :cuentaId AND tipo = 'INGRESO'), 0)
            - COALESCE((SELECT SUM(monto) FROM movimientos WHERE cuentaId = :cuentaId AND tipo = 'EGRESO'), 0)
        """
    )
    suspend fun saldoDe(cuentaId: Long): Long

    /**
     * Saldo derivado de TODAS las cuentas activas, en una sola pasada.
     * El LEFT JOIN trae también las cuentas sin movimientos (saldo = inicial).
     */
    @Query(
        """
        SELECT c.id AS cuentaId,
               c.nombre AS nombre,
               c.moneda AS moneda,
               c.saldoInicial
                 + COALESCE(SUM(CASE WHEN m.tipo = 'INGRESO' THEN m.monto ELSE 0 END), 0)
                 - COALESCE(SUM(CASE WHEN m.tipo = 'EGRESO'  THEN m.monto ELSE 0 END), 0) AS saldo
        FROM cuentas c
        LEFT JOIN movimientos m ON m.cuentaId = c.id
        WHERE c.activa = 1
        GROUP BY c.id
        ORDER BY c.id
        """
    )
    suspend fun saldos(): List<SaldoCuenta>
}
