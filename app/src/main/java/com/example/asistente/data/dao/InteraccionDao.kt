package com.example.asistente.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.asistente.data.EstadoInteraccion
import com.example.asistente.data.Interaccion

/**
 * Capa conversacional. De acá sale la "ventana de 24h" (resúmenes compactos)
 * que se reenvía a la API, y la confirmación en dos pasos de acciones sensibles.
 */
@Dao
interface InteraccionDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(interaccion: Interaccion): Long

    /** Ventana conversacional: resúmenes desde un epoch millis dado (ej. -24h). */
    @Query("SELECT * FROM interacciones WHERE fechaHora >= :desde ORDER BY fechaHora ASC")
    suspend fun desde(desde: Long): List<Interaccion>

    /**
     * Las últimas N interacciones, MÁS NUEVAS PRIMERO. Sirven para reconstruir la
     * conversación REAL (turnos user/assistant) que se reenvía a la API: así Asistente
     * "se acuerda" de lo charlado aunque se cierre la app. El repo las da vuelta a orden
     * cronológico antes de mandarlas.
     */
    @Query("SELECT * FROM interacciones ORDER BY fechaHora DESC LIMIT :limite")
    suspend fun ultimas(limite: Int): List<Interaccion>

    /** La acción sensible que quedó esperando confirmación, si hay alguna. */
    @Query("SELECT * FROM interacciones WHERE estado = 'PENDIENTE_CONFIRMACION' ORDER BY fechaHora DESC LIMIT 1")
    suspend fun pendienteConfirmacion(): Interaccion?

    @Query("UPDATE interacciones SET estado = :estado WHERE id = :id")
    suspend fun setEstado(id: Long, estado: EstadoInteraccion)

    @Query("DELETE FROM interacciones")
    suspend fun borrarTodas()
}
