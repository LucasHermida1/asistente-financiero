package com.example.asistente.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Preferencias de la IA y de la app, editables desde la pantalla de Ajustes.
 * Tabla de UNA sola fila (id siempre = 1), igual que Config.
 *
 *  - modeloIa: el id del modelo de Claude a usar en runtime.
 *  - instruccionesExtra: texto libre que se ANEXA al system prompt (personalidad,
 *    reglas propias, "háblame más formal", etc.). Vacío = sin cambios.
 *  - maxTokens: tope de tokens de la respuesta de Claude.
 */
@Entity(tableName = "preferencias")
data class Preferencias(
    @PrimaryKey val id: Int = 1,
    val modeloIa: String = ModelosIa.SONNET,   // default: Sonnet (equilibrado y más barato)
    val instruccionesExtra: String = "",
    // 2048: holgado para que entre la charla + varias acciones (p. ej. dictar varias compras de
    // tarjeta de una vez). Con menos, el JSON de respuesta se corta. El cliente igual sube al tope si
    // detecta que se cortó, pero arrancar holgado evita ese reintento.
    val maxTokens: Int = 2048
)

/** Catálogo de modelos disponibles (id real de la API + nombre lindo para la UI). */
object ModelosIa {
    const val OPUS = "claude-opus-4-8"
    const val SONNET = "claude-sonnet-4-6"
    const val HAIKU = "claude-haiku-4-5"

    /** Para el selector de la UI: pares (idApi, etiqueta). */
    val opciones = listOf(
        OPUS to "Avanzado — el más capaz",
        SONNET to "Equilibrado — calidad/costo",
        HAIKU to "Rápido — el más económico"
    )

    fun etiqueta(id: String): String = opciones.firstOrNull { it.first == id }?.second ?: id
}
