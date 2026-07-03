package com.example.asistente.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Chair
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalActivity
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.asistente.data.TipoMovimiento
import com.example.asistente.ui.theme.Dimens
import com.example.asistente.ui.theme.colorCategoria

/** Icono representativo de cada categoria (gasto o ingreso). Fallback: recibo. */
fun iconoCategoria(nombre: String?): ImageVector = when (nombre) {
    "Vivienda" -> Icons.Rounded.Home
    "Servicios" -> Icons.Rounded.Bolt
    "Transporte" -> Icons.Rounded.DirectionsBus
    "Comida" -> Icons.Rounded.Restaurant
    "Super" -> Icons.Rounded.ShoppingCart
    "Ocio/extra" -> Icons.Rounded.LocalActivity
    "Mascota" -> Icons.Rounded.Pets
    "Salud/actividad" -> Icons.Rounded.FitnessCenter
    "Fijos personales" -> Icons.Rounded.Person
    "Hogar" -> Icons.Rounded.Chair
    "Tributos" -> Icons.Rounded.AccountBalance
    "Tarjeta/financiero" -> Icons.Rounded.CreditCard
    "Ahorro" -> Icons.Rounded.Savings
    "Sueldo" -> Icons.Rounded.Payments
    "Freelance" -> Icons.Rounded.Work
    "Otros" -> Icons.Rounded.AddCircle
    else -> Icons.AutoMirrored.Rounded.ReceiptLong
}

/**
 * Disco con el icono de la categoria, teñido con su color. Reemplaza la flecha roja/verde
 * confusa de las filas de movimiento: se lee la categoria de un vistazo. Para INGRESO usa el
 * verde de ingreso (o una flecha hacia abajo si no hay categoria).
 */
@Composable
fun BadgeCategoria(nombre: String?, tipo: TipoMovimiento, modifier: Modifier = Modifier) {
    val esIngreso = tipo == TipoMovimiento.INGRESO
    val color = if (esIngreso) com.example.asistente.ui.theme.MonetariosEsmoquin.ingreso else colorCategoria(nombre)
    val icono = if (nombre != null) iconoCategoria(nombre)
    else if (esIngreso) Icons.Rounded.ArrowDownward else Icons.AutoMirrored.Rounded.ReceiptLong
    Box(
        modifier
            .size(Dimens.badgeCategoria)
            .background(color.copy(alpha = 0.16f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(icono, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
    }
}
