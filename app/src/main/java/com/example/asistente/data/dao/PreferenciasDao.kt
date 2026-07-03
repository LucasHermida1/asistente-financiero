package com.example.asistente.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.asistente.data.Preferencias

/** Acceso a la fila única de preferencias (id = 1). */
@Dao
interface PreferenciasDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(preferencias: Preferencias)

    @Query("SELECT * FROM preferencias WHERE id = 1")
    suspend fun get(): Preferencias?
}
