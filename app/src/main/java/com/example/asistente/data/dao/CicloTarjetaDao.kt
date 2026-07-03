package com.example.asistente.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.asistente.data.CicloTarjeta
import kotlinx.coroutines.flow.Flow

/**
 * Overrides de fechas de la tarjeta por ciclo. Tabla chica: una fila por ciclo
 * que el usuario haya confirmado/adelantado. Los ciclos sin fila usan los días fijos
 * de 'config' como estimación (eso se resuelve en el repositorio, no acá).
 */
@Dao
interface CicloTarjetaDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(ciclo: CicloTarjeta)

    /** El override de un ciclo, o null si ese ciclo no fue tocado. */
    @Query("SELECT * FROM tarjeta_ciclos WHERE ciclo = :ciclo LIMIT 1")
    suspend fun get(ciclo: String): CicloTarjeta?

    @Query("DELETE FROM tarjeta_ciclos")
    suspend fun borrarTodos()

    /** Trigger reactivo: re-emite ante cualquier cambio en tarjeta_ciclos. */
    @Query("SELECT COUNT(*) FROM tarjeta_ciclos")
    fun observarCambios(): Flow<Int>
}
