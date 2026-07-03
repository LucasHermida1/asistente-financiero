package com.example.asistente

import android.app.Application
import com.example.asistente.data.AppDatabase
import com.example.asistente.data.AsistenteRepository
import com.example.asistente.data.Backup
import com.example.asistente.data.DatabaseProvider
import com.example.asistente.data.ModoDev
import com.example.asistente.notif.Recordatorios

/**
 * Punto de arranque de la app. Construye la base y el repository UNA sola vez y
 * los deja disponibles. El sembrado (base + demo) lo dispara el ViewModel, que
 * controla el orden (sembrar -> recién ahí cargar el estado) y evita carreras.
 *
 * Registrada en AndroidManifest.xml con android:name=".AsistenteApp".
 */
class AsistenteApp : Application() {

    override fun onCreate() {
        super.onCreate()
        // ANTES de tocar la base: aplicar cualquier restauración pendiente de archivo, con Room
        // todavía sin abrir. Dos fuentes posibles (claves y archivos distintos, no se pisan):
        //  - salida de modo dev (restaura la base productiva del sandbox),
        //  - restaurar el último backup manual de producción.
        ModoDev.aplicarPendiente(this)
        Backup.aplicarPendiente(this)

        // (Re)agendar los recordatorios diarios. Las alarmas no sobreviven a un reboot ni a que
        // el SO mate el proceso, así que reprogramarlas en cada arranque las mantiene vivas.
        Recordatorios.agendar(this)
    }

    val database: AppDatabase by lazy { DatabaseProvider.get(this) }
    val repository: AsistenteRepository by lazy { AsistenteRepository(database) }
}
