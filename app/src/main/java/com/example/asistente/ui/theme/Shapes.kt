package com.example.asistente.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Registro de formas de la app. Antes los RoundedCornerShape(14/16/24) estaban repartidos
 * a mano; ahora hay un vocabulario unico. Usar estos en componentes nuevos.
 */
object Formas {
    val fila = RoundedCornerShape(14.dp)    // filas de lista
    val card = RoundedCornerShape(16.dp)    // cards estandar
    val hero = RoundedCornerShape(20.dp)    // cards hero
    val dialogo = RoundedCornerShape(24.dp)
    val pill = CircleShape                   // chips y botones pill
    val campo = RoundedCornerShape(14.dp)    // inputs
}

/**
 * Registro de formas de Material 3. Al pasarlo al MaterialTheme, los componentes M3
 * (chips, menus, dialogos, botones) toman estas esquinas automaticamente y quedan alineados
 * con el resto sin tener que estilarlos uno por uno.
 */
val FormasAsistente = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)
