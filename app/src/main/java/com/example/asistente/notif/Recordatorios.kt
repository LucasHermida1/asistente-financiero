package com.example.asistente.notif

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * RECORDATORIOS locales (notificaciones), sin backend ni servidor: alarmas exactas del sistema
 * (`AlarmManager`) que disparan un BroadcastReceiver a la hora pactada. Dos recordatorios diarios:
 *
 *  - GASTOS (22:00): "No te olvides de registrar los gastos del día".
 *  - VENCIMIENTOS (09:00): si MAÑANA vence alguna obligación sin pagar, avisa cuáles (un día de aviso).
 *
 * Cada disparo se REPROGRAMA para el día siguiente (las alarmas exactas son de una sola vez). Como las
 * alarmas no sobreviven a un reinicio del teléfono, también se reprograman al arrancar la app y tras el boot.
 *
 * Hay un interruptor en Config (guardado en SharedPreferences, sin tocar la base). Por defecto: ON.
 */
object Recordatorios {

    private const val PREFS = "asistente"
    private const val K_ENABLED = "recordatorios"
    private const val CHANNEL = "recordatorios"

    const val ACTION_GASTOS = "com.example.asistente.RECORDATORIO_GASTOS"
    const val ACTION_VENCIMIENTOS = "com.example.asistente.RECORDATORIO_VENCIMIENTOS"

    private const val RC_GASTOS = 5101
    private const val RC_VENCIMIENTOS = 5102

    // IDs de notificación (distintos para que no se pisen).
    const val NID_GASTOS = 9101
    const val NID_VENCIMIENTOS = 9102

    // Horas de cada recordatorio.
    private const val HORA_GASTOS = 22
    private const val HORA_VENCIMIENTOS = 9

    fun habilitado(ctx: Context): Boolean = prefs(ctx).getBoolean(K_ENABLED, true)

    /** Prende/apaga los recordatorios: persiste y (re)agenda o cancela las alarmas en consecuencia. */
    fun setHabilitado(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean(K_ENABLED, on).apply()
        if (on) agendar(ctx) else cancelar(ctx)
    }

    /** Agenda (o reprograma) ambas alarmas a su próxima ocurrencia. No hace nada si está deshabilitado. */
    fun agendar(ctx: Context) {
        if (!habilitado(ctx)) return
        crearCanal(ctx)
        programar(ctx, ACTION_GASTOS, RC_GASTOS, proximaHora(HORA_GASTOS))
        programar(ctx, ACTION_VENCIMIENTOS, RC_VENCIMIENTOS, proximaHora(HORA_VENCIMIENTOS))
    }

    fun cancelar(ctx: Context) {
        alarmManager(ctx).cancel(pendingIntent(ctx, ACTION_GASTOS, RC_GASTOS))
        alarmManager(ctx).cancel(pendingIntent(ctx, ACTION_VENCIMIENTOS, RC_VENCIMIENTOS))
    }

    /** Reprograma SOLO una alarma para su próxima ocurrencia (lo llama el receiver tras disparar). */
    fun reprogramar(ctx: Context, action: String) = when (action) {
        ACTION_GASTOS -> programar(ctx, ACTION_GASTOS, RC_GASTOS, proximaHora(HORA_GASTOS))
        ACTION_VENCIMIENTOS -> programar(ctx, ACTION_VENCIMIENTOS, RC_VENCIMIENTOS, proximaHora(HORA_VENCIMIENTOS))
        else -> Unit
    }

    /** Postea una notificación (si el usuario concedió el permiso; si no, no-op silencioso). */
    fun postear(ctx: Context, id: Int, titulo: String, texto: String) {
        crearCanal(ctx)
        val noti = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(titulo)
            .setContentText(texto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
            .setAutoCancel(true)
            .setContentIntent(abrirApp(ctx))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        if (NotificationManagerCompat.from(ctx).areNotificationsEnabled()) {
            runCatching { NotificationManagerCompat.from(ctx).notify(id, noti) }
        }
    }

    /* ---------------------------- internos ---------------------------- */

    private fun programar(ctx: Context, action: String, rc: Int, triggerMillis: Long) {
        val am = alarmManager(ctx)
        val pi = pendingIntent(ctx, action, rc)
        // Exacto si se puede; si el SO no lo permite, caemos a inexacto (igual avisa, con algo de drift).
        val exacto = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        runCatching {
            if (exacto) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
        }.onFailure {
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi) }
        }
    }

    /** Epoch millis de la próxima vez que sean las HH:00 (hoy si todavía no pasó, o mañana). */
    private fun proximaHora(hora: Int): Long {
        val zona = ZoneId.systemDefault()
        val ahora = ZonedDateTime.now(zona)
        var t = ahora.withHour(hora).withMinute(0).withSecond(0).withNano(0)
        if (!t.isAfter(ahora)) t = t.plusDays(1)
        return t.toInstant().toEpochMilli()
    }

    private fun pendingIntent(ctx: Context, action: String, rc: Int): PendingIntent {
        val intent = Intent(ctx, RecordatorioReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(
            ctx, rc, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun abrirApp(ctx: Context): PendingIntent? {
        val intent = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
        return intent?.let {
            PendingIntent.getActivity(ctx, 0, it, PendingIntent.FLAG_IMMUTABLE)
        }
    }

    private fun crearCanal(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) != null) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Recordatorios", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Recordatorio diario de gastos y aviso de vencimientos próximos."
            }
        )
    }

    private fun alarmManager(ctx: Context) = ctx.getSystemService(AlarmManager::class.java)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
