package com.example.asistente.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.asistente.data.Categoria
import com.example.asistente.data.ConceptoConsumo
import com.example.asistente.data.Config
import com.example.asistente.data.Lugar
import kotlinx.coroutines.flow.Flow

/**
 * Catálogos "de fondo": categorías, lugares, conceptos de consumo y la fila
 * única de config. Junté todo lo de baja frecuencia en un solo DAO para no
 * multiplicar interfaces.
 */
@Dao
interface CatalogoDao {

    // ---- Categorías ----
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategorias(categorias: List<Categoria>)

    @Query("SELECT * FROM categorias WHERE activa = 1 ORDER BY tipo, nombre")
    suspend fun getCategorias(): List<Categoria>

    @Query("SELECT COUNT(*) FROM categorias")
    suspend fun countCategorias(): Int

    // ---- Lugares ----
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLugar(lugar: Lugar): Long

    @Update
    suspend fun updateLugar(lugar: Lugar)

    @Query("SELECT * FROM lugares WHERE activa = 1 ORDER BY nombre")
    suspend fun getLugares(): List<Lugar>

    /**
     * Lugares con estadísticas derivadas del ledger: cuántas veces fuiste (egresos),
     * cuánto gastaste en total y la fecha de la última visita. LEFT JOIN para incluir
     * también los lugares a los que todavía no fuiste (visitas = 0).
     */
    @Query(
        """
        SELECT l.*,
               COUNT(m.id) AS visitas,
               COALESCE(SUM(m.monto), 0) AS totalGastado,
               MAX(m.fechaHora) AS ultimaVisita
        FROM lugares l
        LEFT JOIN movimientos m ON m.lugarId = l.id AND m.tipo = 'EGRESO'
        WHERE l.activa = 1
        GROUP BY l.id
        ORDER BY visitas DESC, l.nombre
        """
    )
    fun getLugaresConStatsFlow(): Flow<List<LugarConStats>>

    // ---- Conceptos de consumo (gas, comida de mascota...) ----
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertConcepto(concepto: ConceptoConsumo): Long

    @Query("SELECT * FROM conceptos_consumo WHERE activa = 1 ORDER BY nombre")
    suspend fun getConceptos(): List<ConceptoConsumo>

    @Query("DELETE FROM conceptos_consumo")
    suspend fun borrarConceptos()

    @Query("DELETE FROM lugares")
    suspend fun borrarLugares()

    // ---- Config (fila única id = 1) ----
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConfig(config: Config)

    @Query("SELECT * FROM config WHERE id = 1")
    suspend fun getConfig(): Config?

    /** Config reactiva: re-emite al guardar cambios (también sirve de trigger). */
    @Query("SELECT * FROM config WHERE id = 1")
    fun observarConfig(): Flow<Config?>
}
