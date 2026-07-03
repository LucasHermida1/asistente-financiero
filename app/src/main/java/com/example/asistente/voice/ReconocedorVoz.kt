package com.example.asistente.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Envuelve el reconocimiento de voz NATIVO de Android (SpeechRecognizer).
 * No necesita API key ni internet propio del lado del reconocimiento: usa el
 * motor del sistema. Devuelve el texto final por callback.
 *
 * OJO: SpeechRecognizer debe crearse y usarse en el hilo principal (main).
 * Recuerda de llamar a destruir() cuando ya no se use (lo hace el ViewModel).
 */
class ReconocedorVoz(private val context: Context) {

    private var recognizer: SpeechRecognizer? = null
    private var ultimaParcial: String = ""

    // Nivel del MICRÓFONO (0..1) mientras el usuario habla, desde onRmsChanged. Alimenta el orbe
    // reactivo del modo conversación (el espejo del nivel del Locutor cuando habla Asistente).
    // Suavizado asimétrico: sube rápido (ataque) y baja lento (decaimiento), como un vúmetro.
    private val _nivel = MutableStateFlow(0f)
    val nivel: StateFlow<Float> = _nivel.asStateFlow()

    /** ¿El dispositivo tiene motor de reconocimiento disponible? */
    fun disponible(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    /**
     * Arranca a escuchar. Llama a onResultado con el texto, o a onError con un
     * mensaje legible. onFin se llama siempre al terminar (para apagar el "escuchando").
     */
    fun escuchar(
        onParcial: (String) -> Unit,
        onResultado: (String) -> Unit,
        onError: (Int, String) -> Unit,
        onFin: () -> Unit,
        dictado: Boolean = false
    ) {
        // Recreamos el recognizer en cada uso: es liviano y evita estados colgados.
        recognizer?.destroy()
        val sr = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = sr
        // Lo último que entendió en vivo: si el resultado final viene vacío o el
        // motor falla, lo usamos igual para no perder lo que el usuario dijo.
        ultimaParcial = ""

        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {
                // rmsdB llega aprox en -2..10. Normalizamos a 0..1 y suavizamos.
                val crudo = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                val previo = _nivel.value
                _nivel.value = if (crudo > previo) previo + (crudo - previo) * 0.55f
                else previo + (crudo - previo) * 0.20f
            }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { _nivel.value = 0f }
            override fun onEvent(eventType: Int, params: Bundle?) {}

            // Resultados parciales: lo que va entendiendo en tiempo real.
            override fun onPartialResults(partialResults: Bundle?) {
                val textos = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val frase = textos?.firstOrNull()?.trim().orEmpty()
                if (frase.isNotEmpty()) {
                    ultimaParcial = frase
                    onParcial(frase)
                }
            }

            override fun onError(error: Int) {
                _nivel.value = 0f
                // Rescate: si el motor falla (no-match, timeout, cliente) pero ya
                // habíamos entendido algo, lo damos por bueno en vez de descartarlo.
                val rescatable = error == SpeechRecognizer.ERROR_NO_MATCH ||
                    error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                    error == SpeechRecognizer.ERROR_CLIENT
                val parcial = ultimaParcial.trim()
                if (rescatable && parcial.isNotEmpty()) onResultado(parcial)
                else onError(error, mensajeDeError(error))
                onFin()
            }

            override fun onResults(results: Bundle?) {
                _nivel.value = 0f
                val textos = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val frase = textos?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
                    ?: ultimaParcial.trim()   // fallback al último parcial
                if (frase.isEmpty()) onError(SpeechRecognizer.ERROR_NO_MATCH, "No te entendí. Prueba de nuevo.")
                else onResultado(frase)
                onFin()
            }
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, java.util.Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, java.util.Locale.getDefault().toLanguageTag())
            // Fallback de idioma por si no hay paquete del idioma del dispositivo instalado.
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Habla")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra("android.speech.extra.DICTATION_MODE", true)
            // Tolerancia al SILENCIO: que no corte apenas haces una pausa. En dictado damos más
            // margen (hablas más pausado y quieres frases largas) que en conversación. Son "hints":
            // algunos motores (Google) los respetan y otros no, pero no molestan.
            val completo = if (dictado) 4000 else 1800
            val posible = if (dictado) 3000 else 1500
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, completo)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, posible)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, if (dictado) 2000 else 1000)
        }
        sr.startListening(intent)
    }

    /** Corta la escucha en curso sin destruir (para salir del modo conversación). */
    fun cancelar() {
        _nivel.value = 0f
        try { recognizer?.cancel() } catch (_: Exception) {}
    }

    /**
     * Termina la escucha y FUERZA el resultado con lo capturado hasta ahora
     * (a diferencia de cancelar(), que descarta). Es lo que se llama cuando el usuario
     * toca para "mandar": dispara onResults/onError, que ya rescatan el parcial.
     */
    fun finalizar() {
        try { recognizer?.stopListening() } catch (_: Exception) {}
    }

    fun destruir() {
        _nivel.value = 0f
        try { recognizer?.cancel() } catch (_: Exception) {}
        recognizer?.destroy()
        recognizer = null
    }

    private fun mensajeDeError(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_AUDIO -> "Problema con el audio."
        SpeechRecognizer.ERROR_CLIENT -> "Error del cliente de voz."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Falta el permiso de micrófono."
        SpeechRecognizer.ERROR_NETWORK -> "Sin conexión para el reconocimiento."
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Se cortó por timeout de red."
        SpeechRecognizer.ERROR_NO_MATCH -> "No te entendí. Prueba de nuevo."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "El reconocedor está ocupado, espera."
        SpeechRecognizer.ERROR_SERVER -> "Error del servidor de voz."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No escuché nada."
        else -> "Error de reconocimiento ($error)."
    }

    // Locale por defecto, por si en el futuro quieres ofrecer elegir idioma.
    @Suppress("unused")
    private val localeUy = Locale("es", "UY")
}
