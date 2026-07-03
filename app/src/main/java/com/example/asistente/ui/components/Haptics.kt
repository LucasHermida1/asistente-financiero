package com.example.asistente.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/**
 * Ayudante de vibraciones tactiles. Se usa la via de View (no la de Compose, que es limitada)
 * para tener CONFIRM/REJECT en API 30+. En API 26-29 hay fallback a un tick de tecla virtual.
 */
class Haptico(private val view: View) {
    /** Cambios livianos: tab, chip, enviar mensaje. */
    fun tick() {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    /** Confirmacion de accion (pagar, depositar, confirmar pendiente). */
    fun confirmar() {
        if (Build.VERSION.SDK_INT >= 30) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
    }

    /** Rechazo / cancelacion / borrado. */
    fun rechazar() {
        if (Build.VERSION.SDK_INT >= 30) {
            view.performHapticFeedback(HapticFeedbackConstants.REJECT)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
    }
}

@Composable
fun rememberHaptico(): Haptico {
    val v = LocalView.current
    return remember(v) { Haptico(v) }
}
