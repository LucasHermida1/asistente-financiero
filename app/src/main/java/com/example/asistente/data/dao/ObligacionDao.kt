package com.example.asistente.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.asistente.data.EstadoInstancia
import com.example.asistente.data.Obligacion
import com.example.asistente.data.ObligacionInstancia
import kotlinx.coroutines.flow.Flow

/**
 * Obligaciones (plantillas) y sus instancias concretas por ciclo.
 * El "qué tengo que pagar pronto" sale de las instancias PENDIENTE/FACTURADA
 * ordenadas por vencimiento.
 */
@Dao
interface ObligacionDao {

    // ---- Plantillas ----
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertObligacion(obligacion: Obligacion): Long

    @Query("SELECT * FROM obligaciones WHERE activa = 1 ORDER BY diaVencimiento")
    suspend fun getObligacionesActivas(): List<Obligacion>

    @Query("SELECT * FROM obligaciones WHERE id = :id")
    suspend fun getObligacion(id: Long): Obligacion?

    /** Baja LÓGICA de una plantilla (no se borra la fila, deja de generar vencimientos). */
    @Query("UPDATE obligaciones SET activa = 0 WHERE id = :id")
    suspend fun darDeBaja(id: Long)

    /** Plantilla activa por concepto (para resolver "elimina el vencimiento de X" por nombre). */
    @Query("SELECT * FROM obligaciones WHERE activa = 1 AND concepto = :concepto COLLATE NOCASE LIMIT 1")
    suspend fun getActivaPorConcepto(concepto: String): Obligacion?

    // ---- Instancias ----
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertInstancia(instancia: ObligacionInstancia): Long

    @Update
    suspend fun updateInstancia(instancia: ObligacionInstancia)

    @Query("SELECT * FROM obligacion_instancias WHERE id = :id")
    suspend fun getInstancia(id: Long): ObligacionInstancia?

    /** Instancias de un ciclo para una plantilla (evita duplicar al regenerar el ciclo). */
    @Query("SELECT * FROM obligacion_instancias WHERE obligacionId = :obligacionId AND periodo = :periodo")
    suspend fun instanciasDe(obligacionId: Long, periodo: String): List<ObligacionInstancia>

    /** Edita los campos de un vencimiento (monto/fecha/concepto), conservando los no provistos. */
    @Query(
        """
        UPDATE obligacion_instancias
        SET monto = COALESCE(:monto, monto),
            fechaVencimiento = COALESCE(:fecha, fechaVencimiento),
            concepto = COALESCE(:concepto, concepto)
        WHERE id = :id
        """
    )
    suspend fun editarInstancia(id: Long, monto: Long?, fecha: String?, concepto: String?)

    /** Cambia solo el estado de una instancia (p. ej. desmarcar un pago -> FACTURADA/PENDIENTE). */
    @Query("UPDATE obligacion_instancias SET estado = :estado WHERE id = :id")
    suspend fun setEstado(id: Long, estado: EstadoInstancia)

    /** Borra un vencimiento (instancia) por id. */
    @Query("DELETE FROM obligacion_instancias WHERE id = :id")
    suspend fun deleteInstancia(id: Long)

    /**
     * Borra solo las instancias PENDIENTE (vacías) de un ciclo, para "resetear" el ciclo SIN
     * perder lo que ya tiene dato: las FACTURADA (monto real de una variable ya cargado, p. ej.
     * la luz) se conservan, y las PAGADA quedan como historial.
     */
    @Query("DELETE FROM obligacion_instancias WHERE periodo = :periodo AND estado = 'PENDIENTE'")
    suspend fun borrarAbiertasDeCiclo(periodo: String)

    /**
     * Próximos vencimientos: lo que está sin pagar hasta una fecha tope.
     * fechaVencimiento es texto ISO ("2026-07-05"), comparable lexicográficamente.
     */
    @Query(
        """
        SELECT * FROM obligacion_instancias
        WHERE estado IN ('PENDIENTE', 'FACTURADA')
          AND fechaVencimiento <= :hasta
        ORDER BY fechaVencimiento
        """
    )
    suspend fun pendientesHasta(hasta: String): List<ObligacionInstancia>

    /** Todas las instancias de un ciclo (incluye las dos patas de tarjeta). */
    @Query("SELECT * FROM obligacion_instancias WHERE periodo = :periodo ORDER BY fechaVencimiento")
    suspend fun instanciasDePeriodo(periodo: String): List<ObligacionInstancia>

    /** Vencimientos sin pagar que caen EXACTAMENTE en una fecha (para el recordatorio de "mañana vence"). */
    @Query(
        """
        SELECT * FROM obligacion_instancias
        WHERE fechaVencimiento = :fecha AND estado IN ('PENDIENTE', 'FACTURADA')
        ORDER BY fechaVencimiento
        """
    )
    suspend fun pendientesEnFecha(fecha: String): List<ObligacionInstancia>

    /**
     * Vencimientos abiertos (sin pagar) con el tipo de su plantilla y la categoría
     * resueltos. Para la pantalla de Vencimientos (gestión a fondo).
     */
    @Query(
        """
        SELECT i.id AS instanciaId, i.obligacionId AS obligacionId, i.concepto AS concepto,
               i.monto AS monto, i.moneda AS moneda, i.fechaVencimiento AS fechaVencimiento,
               i.estado AS estado, COALESCE(o.esVariable, 0) AS esVariable, cat.nombre AS categoria
        FROM obligacion_instancias i
        LEFT JOIN obligaciones o ON o.id = i.obligacionId
        LEFT JOIN categorias cat ON cat.id = o.categoriaId
        WHERE i.estado IN ('PENDIENTE', 'FACTURADA')
        ORDER BY i.fechaVencimiento
        """
    )
    fun vencimientosAbiertosFlow(): Flow<List<VencimientoDetalle>>

    /** Vencimientos ya pagados de un ciclo (para la sección "pagadas este ciclo"). */
    @Query(
        """
        SELECT i.id AS instanciaId, i.obligacionId AS obligacionId, i.concepto AS concepto,
               i.monto AS monto, i.moneda AS moneda, i.fechaVencimiento AS fechaVencimiento,
               i.estado AS estado, COALESCE(o.esVariable, 0) AS esVariable, cat.nombre AS categoria
        FROM obligacion_instancias i
        LEFT JOIN obligaciones o ON o.id = i.obligacionId
        LEFT JOIN categorias cat ON cat.id = o.categoriaId
        WHERE i.estado = 'PAGADA' AND i.periodo = :periodo
        ORDER BY i.fechaVencimiento
        """
    )
    fun vencimientosPagadosFlow(periodo: String): Flow<List<VencimientoDetalle>>

    /**
     * Historial de vencimientos de ciclos YA PASADOS (periodo < el actual), con su periodo,
     * para la sección "Ciclos anteriores". Se agrupa por periodo en la UI.
     */
    @Query(
        """
        SELECT i.periodo AS periodo, i.concepto AS concepto, i.monto AS monto, i.moneda AS moneda,
               i.fechaVencimiento AS fechaVencimiento, i.estado AS estado, cat.nombre AS categoria
        FROM obligacion_instancias i
        LEFT JOIN obligaciones o ON o.id = i.obligacionId
        LEFT JOIN categorias cat ON cat.id = o.categoriaId
        WHERE i.periodo < :periodoActual
        ORDER BY i.periodo DESC, i.fechaVencimiento
        """
    )
    fun vencimientosHistorialFlow(periodoActual: String): Flow<List<VencimientoHistorial>>

    @Query("UPDATE obligacion_instancias SET estado = :estado, monto = COALESCE(:monto, monto) WHERE id = :id")
    suspend fun setEstadoYMonto(id: Long, estado: EstadoInstancia, monto: Long?)

    /** Trigger reactivo: re-emite ante cualquier cambio en obligacion_instancias. */
    @Query("SELECT COUNT(*) FROM obligacion_instancias")
    fun observarInstancias(): Flow<Int>

    @Query("DELETE FROM obligacion_instancias")
    suspend fun borrarInstancias()

    @Query("DELETE FROM obligaciones")
    suspend fun borrarObligaciones()
}
