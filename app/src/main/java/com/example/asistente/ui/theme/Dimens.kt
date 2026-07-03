package com.example.asistente.ui.theme

import androidx.compose.ui.unit.dp

/**
 * Escala de espaciado y tamaños de la app. Centraliza los paddings que antes estaban
 * hardcodeados de forma inconsistente (14dp acá, 16dp allá). Base 4.
 *
 * Regla: usar SIEMPRE estos tokens en pantallas y componentes nuevos. Un solo lugar para
 * afinar el ritmo visual de toda la app.
 */
object Dimens {
    // Escala base (multiplos de 4)
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 20.dp
    val xl = 24.dp
    val xxl = 32.dp

    // Semánticos
    val pantallaH = 16.dp      // padding horizontal de TODAS las pantallas
    val entreCards = 10.dp     // verticalArrangement.spacedBy de las listas
    val cardPadding = 16.dp    // interior de CardStandard
    val heroPadding = 20.dp    // interior de CardHero
    val filaPadding = 12.dp    // interior de filas (MovimientoFila y afines)
    val touchMin = 48.dp       // area minima tactil

    val iconoChico = 16.dp
    val iconoMedio = 20.dp
    val iconoGrande = 24.dp
    val badgeCategoria = 36.dp // disco del icono de categoria
}
