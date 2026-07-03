package com.example.asistente.notif

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.asistente.AsistenteApp
import com.example.asistente.data.Dinero
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Recibe los disparos de las alarmas de [Recordatorios] a su hora. Pase lo que pase, REPROGRAMA la
 * alarma para el día siguiente (las exactas son de una sola vez). Si los recordatorios están apagados,
 * no postea nada.
 *
 *  - GASTOS (22:00): recordatorio fijo de registrar los gastos.
 *  - VENCIMIENTOS (09:00): consulta Room por lo que vence MAÑANA sin pagar y, si hay, avisa cuáles.
 */
class RecordatorioReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val action = intent.action ?: return

        // Reprogramar SIEMPRE (aunque hoy no haya nada que avisar), para que mañana vuelva a disparar.
        Recordatorios.reprogramar(app, action)
        if (!Recordatorios.habilitado(app)) return

        when (action) {
            Recordatorios.ACTION_GASTOS -> Recordatorios.postear(
                app,
                Recordatorios.NID_GASTOS,
                "Registra los gastos del día",
                "No te olvides de anotar lo que gastaste hoy."
            )

            Recordatorios.ACTION_VENCIMIENTOS -> {
                // La consulta a Room es asíncrona: mantenemos vivo el receiver con goAsync().
                val pending = goAsync()
                val repo = (app as AsistenteApp).repository
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val manana = LocalDate.now().plusDays(1)
                        val vencs = repo.vencimientosEnFecha(manana)
                        if (vencs.isNotEmpty()) {
                            val titulo =
                                if (vencs.size == 1) "Mañana vence ${vencs.first().concepto}"
                                else "Mañana vencen ${vencs.size} obligaciones"
                            val texto = vencs.joinToString("\n") { v ->
                                val monto = v.monto?.let { Dinero.formatear(it, v.moneda) } ?: "sin monto"
                                "• ${v.concepto}: $monto"
                            }
                            Recordatorios.postear(app, Recordatorios.NID_VENCIMIENTOS, titulo, texto)
                        }
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }
}
