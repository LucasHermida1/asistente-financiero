package com.example.asistente.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

/** Tema raíz de la app. Esmoquin fijo (siempre oscuro), para una identidad estable. */
@Composable
fun AsistenteTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalColoresMonetarios provides MonetariosEsmoquin
    ) {
        MaterialTheme(
            colorScheme = EsquemaEsmoquin,
            typography = TipografiaAsistente,
            shapes = FormasAsistente,
            content = content
        )
    }
}
