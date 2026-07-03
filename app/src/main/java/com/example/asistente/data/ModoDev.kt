package com.example.asistente.data

import android.content.Context
import android.content.Intent
import java.io.File

/**
 * MODO DEV ↔ PRODUCTIVO con AISLAMIENTO real a nivel de archivo de base de datos.
 *
 * Idea: en producción usa la app de verdad. Si quiere probar cosas sin ensuciar su
 * estado real, entra a "modo dev": se hace un RESPALDO byte-a-byte de la base productiva y a
 * partir de ahí trabaja sobre una copia. Al salir de dev, se RESTAURA la base productiva exacta
 * y se descarta todo lo de dev (movimientos, vencimientos, charla con el asistente, todo).
 *
 * Por qué a nivel de archivo: es el aislamiento más fuerte y simple de razonar. Nada de dev queda
 * residual en producción —ni datos ni memoria del asistente—, así Asistente nunca se confunde.
 *
 *  - ENTRAR a dev: se checkpointea la base (lo hace el repo) y se copia asistente.db -> asistente_prod.bak.
 *    No hace falta reiniciar: la base sigue abierta y a partir de acá es el "sandbox" de dev.
 *  - SALIR de dev: hay que SOBREESCRIBIR el archivo de la base (no se puede con la base abierta), así
 *    que se marca un "restore pendiente" y se reinicia la app. Al arrancar, ANTES de abrir Room, se
 *    restaura el respaldo. Así el archivo nunca se toca mientras está abierto: 0 corrupción.
 */
object ModoDev {

    private const val PREFS = "asistente"
    private const val K_DEV = "modo_dev"
    private const val K_PENDING = "db_pending"   // "" | "restore"
    private const val DB = "asistente.db"
    private const val BAK = "asistente_prod.bak"

    fun enDev(ctx: Context): Boolean = prefs(ctx).getBoolean(K_DEV, false)

    /**
     * Entrar a dev: respalda la base productiva (ya checkpointeada por el repo) a un archivo aparte.
     * Sin reinicio: la base sigue como está y desde acá es el sandbox de dev.
     */
    fun respaldarYEntrar(ctx: Context) {
        val db = ctx.getDatabasePath(DB)
        val bak = File(db.parentFile, BAK)
        runCatching { db.copyTo(bak, overwrite = true) }
        // Por las dudas no arrastramos un WAL viejo del respaldo: lo limpiamos.
        runCatching { File(bak.path + "-wal").delete(); File(bak.path + "-shm").delete() }
        prefs(ctx).edit().putBoolean(K_DEV, true).commit()
    }

    /** Salir de dev: marca restaurar y reinicia. La restauración real ocurre al arrancar. */
    fun restaurarYSalir(ctx: Context) {
        // commit() (SÍNCRONO), no apply(): apply() escribe en otro hilo y el exit(0) de abajo
        // mata el proceso antes de que llegue al disco -> se perdería la orden de restaurar.
        prefs(ctx).edit().putBoolean(K_DEV, false).putString(K_PENDING, "restore").commit()
        reiniciar(ctx)
    }

    /**
     * Se llama al ARRANQUE (AsistenteApp.onCreate), ANTES de que Room abra la base. Si quedó un
     * restore pendiente, sobreescribe la base con el respaldo productivo (con la base cerrada => seguro).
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
                bak.delete()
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
