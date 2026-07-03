package com.example.asistente.data

import android.content.Context
import android.content.Intent
import java.io.File

/**
 * BACKUP MANUAL DE PRODUCCIÓN. Igual de simple y robusto que [ModoDev]: copia byte-a-byte del
 * archivo de base de datos. Pensado para uso real: el usuario hace un backup cuando quiere, y puede
 * volver a ese punto si algo se rompe o se carga mal.
 *
 *  - RESPALDAR: se checkpointea la base (lo hace el repo) y se copia asistente.db -> asistente_backup.bak,
 *    SOBREESCRIBIENDO el backup anterior. Siempre hay un único backup: "el último". Se guarda la fecha.
 *  - RESTAURAR: no se puede sobreescribir el archivo con la base abierta, así que se marca un
 *    "restore pendiente" y se reinicia. Al arrancar, ANTES de abrir Room, se restaura el backup
 *    (archivo cerrado => 0 corrupción). El backup NO se borra: se puede restaurar las veces que haga falta.
 *
 * Mecánica gemela a la de ModoDev pero con archivo y claves PROPIOS, para que nunca se pisen:
 * el respaldo de dev (asistente_prod.bak) es efímero del sandbox; este (asistente_backup.bak) es tuyo.
 */
object Backup {

    private const val PREFS = "asistente"
    private const val K_PENDING = "backup_pending"   // "" | "restore"
    private const val K_TS = "backup_ts"             // epoch millis del último backup (0 = nunca)
    private const val DB = "asistente.db"
    private const val BAK = "asistente_backup.bak"

    /** ¿Existe un backup? + su fecha (epoch millis, 0 si nunca). */
    fun info(ctx: Context): Pair<Boolean, Long> {
        val bak = File(ctx.getDatabasePath(DB).parentFile, BAK)
        return bak.exists() to prefs(ctx).getLong(K_TS, 0L)
    }

    /**
     * Respalda la base productiva (ya checkpointeada por el repo) sobreescribiendo el backup previo.
     * 'ahoraMillis' lo pasa el llamador (System.currentTimeMillis()) para registrar la fecha.
     */
    fun respaldar(ctx: Context, ahoraMillis: Long) {
        val db = ctx.getDatabasePath(DB)
        val bak = File(db.parentFile, BAK)
        db.copyTo(bak, overwrite = true)
        // No arrastramos un WAL/SHM viejo junto al backup: lo limpiamos para que sea autocontenido.
        runCatching { File(bak.path + "-wal").delete(); File(bak.path + "-shm").delete() }
        prefs(ctx).edit().putLong(K_TS, ahoraMillis).commit()
    }

    /** Marca restaurar y reinicia. La restauración real ocurre al arrancar (con la base cerrada). */
    fun restaurarYReiniciar(ctx: Context) {
        // commit() (SÍNCRONO): el exit(0) mata el proceso enseguida; apply() (async) podría no llegar a disco.
        prefs(ctx).edit().putString(K_PENDING, "restore").commit()
        reiniciar(ctx)
    }

    /**
     * Se llama al ARRANQUE (AsistenteApp.onCreate), ANTES de que Room abra la base. Si quedó un
     * restore pendiente, sobreescribe la base con el backup (base cerrada => seguro). NO borra el
     * backup: queda disponible para restaurar de nuevo.
     */
    fun aplicarPendiente(ctx: Context) {
        val p = prefs(ctx)
        if (p.getString(K_PENDING, "") != "restore") return
        val db = ctx.getDatabasePath(DB)
        val bak = File(db.parentFile, BAK)
        runCatching {
            if (bak.exists()) {
                bak.copyTo(db, overwrite = true)
                File(db.path + "-wal").delete()   // que Room reconstruya el WAL desde la base restaurada
                File(db.path + "-shm").delete()
            }
        }
        p.edit().putString(K_PENDING, "").apply()
    }

    private fun reiniciar(ctx: Context) {
        val intent = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
        intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        if (intent != null) ctx.startActivity(intent)
        Runtime.getRuntime().exit(0)
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
