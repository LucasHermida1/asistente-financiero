package com.example.asistente.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.asistente.data.CompraCredito
import kotlinx.coroutines.flow.Flow

/**
 * Compras de crédito y cuotas. El resumen de la tarjeta de un ciclo NO se
 * guarda: se DERIVA. Como "¿la cuota k cae en este ciclo?" implica sumar
 * meses sobre un YearMonth (difícil en SQL puro con texto "YYYY-MM"), el
 * filtro fino se hace en Kotlin (ver AsistenteRepository.resumenTarjeta).
 * Acá solo traemos las compras candidatas: las que ya empezaron a facturar.
 */
@Dao
interface CompraCreditoDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(compra: CompraCredito): Long

    @Query("SELECT * FROM compras_credito WHERE id = :id")
    suspend fun getById(id: Long): CompraCredito?

    /**
     * Compras cuyo primer ciclo de facturación es <= al ciclo consultado.
     * Candidatas a aportar una cuota a ese ciclo; el repository descarta las
     * que ya terminaron de pagarse (k fuera de rango).
     */
    @Query("SELECT * FROM compras_credito WHERE cicloInicio <= :ciclo ORDER BY cicloInicio")
    suspend fun candidatasParaCiclo(ciclo: String): List<CompraCredito>

    @Query("SELECT * FROM compras_credito ORDER BY fechaCompra DESC LIMIT :limite")
    suspend fun recientes(limite: Int = 20): List<CompraCredito>

    @Query("DELETE FROM compras_credito")
    suspend fun borrarTodas()

    /** Trigger reactivo: re-emite ante cualquier cambio en compras_credito. */
    @Query("SELECT COUNT(*) FROM compras_credito")
    fun observarCambios(): Flow<Int>
}
