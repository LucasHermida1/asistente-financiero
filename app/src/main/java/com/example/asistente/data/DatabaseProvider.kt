package com.example.asistente.data

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Construye y cachea la instancia única (singleton) de la base.
 * Abrir una base es caro; tiene que existir UNA sola por proceso.
 * El patrón double-checked locking evita que dos hilos la creen a la vez.
 */
object DatabaseProvider {

    @Volatile private var instancia: AppDatabase? = null

    /**
     * Migración 2 -> 3: cambia el modelo por defecto a Sonnet SIN borrar datos.
     * Solo toca la fila que tenía el viejo default (Opus); si elegiste otro, lo respeta.
     */
    private val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "UPDATE preferencias SET modeloIa = 'claude-sonnet-4-6' " +
                    "WHERE modeloIa = 'claude-opus-4-8'"
            )
        }
    }

    /**
     * Migración 3 -> 4: agrega la tabla de overrides de fechas de tarjeta por ciclo
     * (cierre/vencimiento flexibles). No toca ningún dato existente; los ciclos sin
     * fila acá siguen usando los días fijos de 'config' como estimación.
     */
    private val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `tarjeta_ciclos` (" +
                    "`ciclo` TEXT NOT NULL, " +
                    "`cierre` TEXT, " +
                    "`vencimiento` TEXT, " +
                    "PRIMARY KEY(`ciclo`))"
            )
        }
    }

    /**
     * Migración 4 -> 5:
     *  - 'config.margenIntocableCentavos': colchón fijo (default 2.000 UYU) que ahora
     *    integra el piso intocable, además de la dinero ya comprometida.
     *  - 'interacciones.respuestaAsistente': guarda la respuesta de Asistente por turno, para
     *    reconstruir la conversación REAL (memoria multi-turno) que se reenvía a la API.
     * Ninguna borra datos.
     */
    private val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE config ADD COLUMN margenIntocableCentavos INTEGER NOT NULL DEFAULT 200000")
            db.execSQL("ALTER TABLE interacciones ADD COLUMN respuestaAsistente TEXT")
        }
    }

    /**
     * Migración 5 -> 6: el resumen de tarjeta de cada ciclo se puede marcar como PAGADO,
     * por separado en pesos y en dólares. No toca datos existentes.
     */
    private val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE tarjeta_ciclos ADD COLUMN pagadoUyu INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE tarjeta_ciclos ADD COLUMN pagadoUsd INTEGER NOT NULL DEFAULT 0")
        }
    }

    /**
     * Migración 6 -> 7: sube el tope de tokens de respuesta de 1024 a 2048 SOLO para quien tenía
     * el viejo default (1024). Con 1024, una respuesta con varias acciones se cortaba a la mitad y
     * el JSON quedaba sin cerrar. Si elegiste otro valor a mano, se respeta.
     */
    private val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("UPDATE preferencias SET maxTokens = 2048 WHERE maxTokens = 1024")
        }
    }

    fun get(context: Context): AppDatabase =
        instancia ?: synchronized(this) {
            instancia ?: construir(context).also { instancia = it }
        }

    private fun construir(context: Context): AppDatabase =
        Room.databaseBuilder(
            context.applicationContext,
            AppDatabase::class.java,
            "asistente.db"
        )
            // Migraciones reales (preservan los datos). El fallback destructivo
            // queda solo como red de seguridad si no hay ruta de migración.
            .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
            .fallbackToDestructiveMigration()
            .build()
}
