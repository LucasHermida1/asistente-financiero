package com.example.asistente.notif

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Las alarmas exactas NO sobreviven a un reinicio del teléfono. Al terminar el boot, reprogramamos los
 * recordatorios (si están habilitados). También se reprograman al abrir la app, por las dudas.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            Recordatorios.agendar(context.applicationContext)
        }
    }
}
