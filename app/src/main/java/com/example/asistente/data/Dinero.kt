package com.example.asistente.data

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Utilidades de dinero. TODO el dinero vive en Long de CENTAVOS; estas
 * funciones solo traducen a/desde texto para mostrar o para parsear lo que
 * dicta Claude. La aritmética financiera nunca usa Double.
 */
object Dinero {

    // Formato regional: punto para miles, coma para decimales -> "12.345,67".
    private val simbolos = DecimalFormatSymbols(Locale("es")).apply {
        groupingSeparator = '.'
        decimalSeparator = ','
    }
    private val formato = DecimalFormat("#,##0.00", simbolos)

    /** 214300 (centavos) -> "2.143,00". */
    fun centavosATexto(centavos: Long): String = formato.format(centavos / 100.0)

    /** 214300 + UYU -> "$ 2.143,00"; con USD -> "US$ 2.143,00". */
    fun formatear(centavos: Long, moneda: Moneda): String {
        val signo = if (moneda == Moneda.USD) "US$" else "$"
        return "$signo ${centavosATexto(centavos)}"
    }

    /**
     * Convierte un monto en USD (centavos) a UYU (centavos) usando un tipo de
     * cambio guardado como Long x100 (4000 = 40,00 UYU/USD).
     * usdCentavos * tc / 100 -> ya queda en centavos de UYU.
     */
    fun usdAUyu(usdCentavos: Long, tipoCambioX100: Long): Long =
        usdCentavos * tipoCambioX100 / 100

    /** "2.143,50" o "2143.50" o "2143" -> 214350 (centavos). null si no parsea. */
    fun textoACentavos(texto: String): Long? {
        val limpio = texto.trim()
            .replace(".", "")     // saca separador de miles
            .replace(",", ".")    // coma decimal -> punto
        val valor = limpio.toDoubleOrNull() ?: return null
        return Math.round(valor * 100)
    }
}
