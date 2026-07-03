package com.example.asistente.api

import android.util.Log
import com.example.asistente.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Cliente de la API de Anthropic (Claude). Habla directo con /v1/messages.
 *
 * Tres cosas importantes para que Asistente sea "inteligente y con memoria":
 *  - MEMORIA: se le manda la conversación REAL como turnos user/assistant (no un resumen
 *    de una línea). Así recuerda lo charlado y responde consciente del contexto.
 *  - SYSTEM PROMPT cacheado (cache_control: ephemeral): es estable, así que se cobra una
 *    sola vez y abarata las llamadas siguientes.
 *  - JSON ROBUSTO: el parseo tolera markdown/ruido y, si igual falla, hay UN reintento de
 *    "reparación" que le pide a Claude solo el JSON. Casi nunca tendría que fallar.
 *
 * El modelo por defecto es claude-sonnet-4-6 (equilibrado). Cambialo en Ajustes.
 */
class ClaudeClient(
    private val apiKey: String = BuildConfig.ANTHROPIC_API_KEY
) {

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    // Tolerante: ignora campos que no mapeamos y acepta JSON un poco relajado.
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    /**
     * Manda el system prompt + la conversación previa (turnos) + el mensaje actual y devuelve
     * la RespuestaAsistente ya parseada. 'historial' son pares (rol, texto) con rol "user"/"assistant".
     * Lanza ClaudeException si algo falla de verdad (red, 4xx/5xx, o JSON irrecuperable).
     */
    suspend fun preguntar(
        systemPrompt: String,
        historial: List<Pair<String, String>>,
        mensajeUsuario: String,
        modelo: String = MODELO,
        maxTokens: Int = 1536
    ): RespuestaAsistente =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank()) {
                throw ClaudeException("Falta la API key. Pegala en local.properties (ANTHROPIC_API_KEY).")
            }
            val tope = maxTokens.coerceIn(512, TOPE_MAX)

            // Turnos previos + el mensaje de ahora (estado + frase). El estado va en el ÚLTIMO
            // mensaje porque cambia cada vez (no conviene cachearlo).
            val baseMsgs = historial.map { ApiMessage(it.first, it.second) } + ApiMessage("user", mensajeUsuario)

            // 1) Llamada normal. Si NO se cortó por límite de tokens, intentamos parsear ya.
            val crudo = llamar(systemPrompt, baseMsgs, modelo, tope)
            if (!crudo.truncado) extraer(crudo.texto)?.let { parsear(it)?.let { r -> return@withContext r } }

            // 2) Reparación / recuperación. Dos motivos para caer acá:
            //    - la respuesta se CORTÓ por max_tokens (JSON incompleto): reintentamos al TOPE
            //      máximo, así una tanda larga de acciones entra entera y no se vuelve a cortar.
            //    - vino texto pero no parseó (markdown/ruido raro): le pedimos SOLO el JSON.
            //    En ambos casos le reenviamos lo que tiró para que complete/corrija. Un único extra.
            val topeRep = if (crudo.truncado) TOPE_MAX else tope.coerceAtLeast(2048)
            val repairMsgs = baseMsgs +
                ApiMessage("assistant", crudo.texto.take(4000)) +
                ApiMessage("user", REPARAR)
            val crudo2 = llamar(systemPrompt, repairMsgs, modelo, topeRep)
            extraer(crudo2.texto)?.let { parsear(it)?.let { r -> return@withContext r } }

            // Falló de verdad: el JSON crudo va al logcat (para depurar), NO al chat del usuario.
            Log.w("ClaudeClient", "JSON no parseable tras reparación:\n${crudo2.texto}")
            throw ClaudeException(
                if (crudo2.truncado)
                    "La respuesta salió muy larga y se cortó. Prueba pedirme menos cosas a la vez."
                else
                    "No te pude armar una respuesta clara. Prueba de nuevo o dímelo distinto."
            )
        }

    /** Texto crudo del bloque de respuesta + si se cortó por límite de tokens (JSON incompleto). */
    private data class Crudo(val texto: String, val truncado: Boolean)

    /**
     * Una llamada a la API con reintentos ante errores TRANSITORIOS (sin red, 429, 5xx, 529).
     * Devuelve el TEXTO crudo del bloque de respuesta (sin parsear). Los 4xx fallan de inmediato.
     */
    private suspend fun llamar(
        systemPrompt: String,
        mensajes: List<ApiMessage>,
        modelo: String,
        maxTokens: Int
    ): Crudo {
        val cuerpo = ApiRequest(
            model = modelo,
            maxTokens = maxTokens,
            // System como bloque cacheable: estable -> se cobra una vez.
            system = listOf(ApiSystemBlock(text = systemPrompt, cacheControl = CacheControl())),
            messages = mensajes
        )
        val request = Request.Builder()
            .url(ENDPOINT)
            .header("x-api-key", apiKey)
            .header("anthropic-version", ANTHROPIC_VERSION)
            .header("content-type", "application/json")
            .post(json.encodeToString(cuerpo).toRequestBody(JSON_MEDIA))
            .build()

        var ultimoMsg = "error desconocido"
        repeat(MAX_INTENTOS) { intento ->
            try {
                return ejecutar(request)
            } catch (e: ReintentarException) {
                ultimoMsg = e.message ?: "transitorio"
            } catch (e: IOException) {
                ultimoMsg = e.message ?: "sin conexión"
            }
            if (intento < MAX_INTENTOS - 1) delay(BACKOFF_MS * (1L shl intento))   // 500, 1000, 2000…
        }
        throw ClaudeException("No pude comunicarme con Claude tras $MAX_INTENTOS intentos ($ultimoMsg).")
    }

    /** Un intento: texto del primer bloque "text" + si paró por max_tokens. Lanza ReintentarException si conviene reintentar. */
    private fun ejecutar(request: Request): Crudo =
        http.newCall(request).execute().use { resp ->
            val texto = resp.body?.string().orEmpty()
            if (resp.code == 429 || resp.code in 500..599) {
                throw ReintentarException("la API respondió ${resp.code}")
            }
            if (!resp.isSuccessful) {
                throw ClaudeException("La API respondió ${resp.code}: ${texto.take(300)}")
            }
            val api = json.decodeFromString<ApiResponse>(texto)
            val cuerpo = api.content.firstOrNull { it.type == "text" }?.text
                ?: throw ClaudeException("La API no devolvió texto.")
            Crudo(cuerpo, truncado = api.stopReason == "max_tokens")
        }

    /**
     * Aísla el objeto JSON: saca el cerco ``` por si vino en markdown, ubica la primera '{'
     * y busca su '}' de cierre balanceado RESPETANDO comillas y escapes (no se rompe si hay
     * llaves dentro de un string). Devuelve null si no encuentra un objeto.
     */
    private fun extraer(texto: String): String? {
        val limpio = texto.replace("```json", "").replace("```", "")
        val inicio = limpio.indexOf('{')
        if (inicio == -1) return null
        var nivel = 0
        var enString = false
        var escapado = false
        var i = inicio
        while (i < limpio.length) {
            val c = limpio[i]
            when {
                escapado -> escapado = false
                c == '\\' && enString -> escapado = true
                c == '"' -> enString = !enString
                !enString && c == '{' -> nivel++
                !enString && c == '}' -> {
                    nivel--
                    if (nivel == 0) return limpio.substring(inicio, i + 1)
                }
            }
            i++
        }
        // Sin cierre (¿se cortó?): devolvemos desde la apertura para que el parser intente igual.
        return limpio.substring(inicio)
    }

    /** Decodifica a RespuestaAsistente; devuelve null si el JSON no es válido. */
    private fun parsear(jsonStr: String): RespuestaAsistente? =
        try {
            json.decodeFromString<RespuestaAsistente>(jsonStr)
        } catch (e: Exception) {
            null
        }

    companion object {
        const val ENDPOINT = "https://api.anthropic.com/v1/messages"
        const val ANTHROPIC_VERSION = "2023-06-01"
        const val MODELO = "claude-sonnet-4-6"   // equilibrado; Opus 4.8 si quieres máxima capacidad
        private const val TOPE_MAX = 4096         // techo de tokens de salida (recuperación de truncados)
        private const val MAX_INTENTOS = 3
        private const val BACKOFF_MS = 500L
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private const val REPARAR =
            "Tu respuesta anterior no era un objeto JSON válido. Reenvía EXACTAMENTE el mismo " +
                "contenido como UN solo objeto JSON válido, sin texto antes ni después, sin markdown, " +
                "sin ``` y sin comentarios."
    }
}

/** Error de la capa API, para que la UI pueda mostrar un mensaje claro. */
class ClaudeException(mensaje: String) : Exception(mensaje)

/** Marca interna: error transitorio (red/429/5xx) que conviene reintentar. */
private class ReintentarException(mensaje: String) : Exception(mensaje)


/* ---- Modelos del "cable" (wire format de /v1/messages). Privados a este módulo. ---- */

@Serializable
private data class ApiRequest(
    val model: String,
    @SerialName("max_tokens") val maxTokens: Int,
    val system: List<ApiSystemBlock>,
    val messages: List<ApiMessage>
)

@Serializable
private data class ApiSystemBlock(
    val type: String = "text",
    val text: String,
    @SerialName("cache_control") val cacheControl: CacheControl? = null
)

@Serializable
private data class CacheControl(val type: String = "ephemeral")

@Serializable
private data class ApiMessage(
    val role: String,
    val content: String
)

@Serializable
private data class ApiResponse(
    val content: List<ApiContentBlock> = emptyList(),
    @SerialName("stop_reason") val stopReason: String? = null
)

@Serializable
private data class ApiContentBlock(
    val type: String,
    val text: String? = null
)
