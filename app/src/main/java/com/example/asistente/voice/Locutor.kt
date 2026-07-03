package com.example.asistente.voice

import android.content.Context
import android.media.MediaPlayer
import android.media.audiofx.Visualizer
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.asistente.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Le pone VOZ a Asistente. Dos motores, con degradé de calidad:
 *
 *  1) Si hay ELEVENLABS_API_KEY -> voz NEURONAL de ElevenLabs (mayordomo de verdad).
 *     Sintetiza un MP3 y lo reproduce con MediaPlayer.
 *  2) Si no hay key, o la llamada falla (sin internet, cupo agotado, etc.) ->
 *     cae automáticamente a la voz del sistema (TextToSpeech), así nunca se queda mudo.
 *
 * Es robusto a propósito: cualquier error de red/playback termina hablando con
 * el motor del sistema. La voz premium es un "plus", no un punto de falla.
 *
 * Además expone [nivel] (0..1): la amplitud de la voz en tiempo real mientras
 * habla. El orbe del asistente la usa para moverse "como música". Sale del
 * Visualizer enganchado al MediaPlayer; si no se puede, de una envolvente
 * sintética. En silencio vuelve a 0.
 */
class Locutor(context: Context) {

    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val elevenKey = BuildConfig.ELEVENLABS_API_KEY

    private var tts: TextToSpeech? = null
    private var ttsListo = false
    private var alTerminarTts: (() -> Unit)? = null

    private var player: MediaPlayer? = null
    private var visualizer: Visualizer? = null
    private var nivelSuavizado = 0f

    // Nivel de voz (0..1) para el orbe reactivo. 0 = en silencio.
    private val _nivel = MutableStateFlow(0f)
    val nivel: StateFlow<Float> = _nivel.asStateFlow()

    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    init {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val t = tts ?: return@TextToSpeech
                // Preferimos el idioma del dispositivo; si no está, caemos a variantes de español
                // (latinoamericano lee mejor los números) y por último genérico.
                val locales = listOf(
                    Locale.getDefault(), Locale("es", "US"), Locale("es", "MX"),
                    Locale("es", "ES"), Locale("es")
                )
                for (loc in locales) {
                    val r = t.setLanguage(loc)
                    if (r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED) break
                }
                t.setPitch(0.92f)
                t.setSpeechRate(0.98f)
                // Mejor voz en español disponible en el motor del sistema.
                try {
                    val esVoces = t.voices?.filter { v ->
                        v.locale.language == "es" &&
                            v.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true
                    }
                    esVoces?.maxByOrNull { it.quality }?.let { t.voice = it }
                } catch (_: Exception) { /* motor sin soporte de voces */ }
                t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) { arrancarEnvolvente() }
                    override fun onDone(utteranceId: String?) { pararEnvolvente(); alTerminarTts?.invoke() }
                    @Suppress("OVERRIDE_DEPRECATION")
                    override fun onError(utteranceId: String?) { pararEnvolvente(); alTerminarTts?.invoke() }
                })
                ttsListo = true
            }
        }
    }

    /** Lee 'texto' en voz alta. onFin se llama al terminar (para encadenar el diálogo). */
    fun hablar(texto: String, onFin: () -> Unit = {}) {
        if (texto.isBlank()) { onFin(); return }
        detener()
        // Normalizamos los montos a palabras antes de hablar: así NO dice "2000 dólars" por
        // el símbolo $, ni "veinte y cero cero" por los puntos/comas del formato.
        val hablado = normalizarParaVoz(texto)
        if (elevenKey.isNotBlank()) {
            hablarEleven(hablado, onFin)
        } else {
            hablarSistema(hablado, onFin)
        }
    }

    /**
     * Convierte los montos formateados a algo que la voz lee bien en español:
     *  - "$ 2.000,00"  -> "2000 pesos"
     *  - "US$ 2.024,50"-> "2024 dólares con 50 centavos"
     *  - "35.000"      -> "35000"  (para que diga "treinta y cinco mil", no "punto cero cero cero")
     * El símbolo $ se elimina (si no, el motor lo lee como "dólares"/"dollars").
     */
    private fun normalizarParaVoz(texto: String): String {
        // 1) Montos con símbolo de moneda: US$ / U$S / $  (usamos [$] para el símbolo literal).
        val montos = Regex("""(US[$]|U[$]S|[$])\s?(\d{1,3}(?:[.]\d{3})*|\d+)(?:,(\d{1,2}))?""")
        var t = montos.replace(texto) { m ->
            val simbolo = m.groupValues[1]
            val entero = m.groupValues[2].replace(".", "")
            val centavos = m.groupValues[3]
            val moneda = if (simbolo.startsWith("US") || simbolo.startsWith("U")) "dólares" else "pesos"
            val centTxt = if (centavos.isNotEmpty() && centavos.any { it != '0' }) " con $centavos centavos" else ""
            "$entero $moneda$centTxt"
        }
        // 2) Números con separador de miles sueltos (sin símbolo): 35.000 -> 35000.
        t = Regex("""\b\d{1,3}(?:[.]\d{3})+\b""").replace(t) { it.value.replace(".", "") }
        return t
    }

    fun detener() {
        pararEnvolvente()
        try { tts?.stop() } catch (_: Exception) {}
        liberarPlayer()
        _nivel.value = 0f
    }

    fun liberar() {
        detener()
        tts?.shutdown()
        tts = null
    }

    /* ---------------- Voz neuronal (ElevenLabs) ---------------- */

    private fun hablarEleven(texto: String, onFin: () -> Unit) {
        val cuerpo = JSONObject()
            .put("text", texto)
            .put("model_id", "eleven_multilingual_v2")
            .put(
                "voice_settings",
                JSONObject().put("stability", 0.5).put("similarity_boost", 0.75)
            )
            .toString()

        val req = Request.Builder()
            .url("$ELEVEN_URL/$ELEVEN_VOICE")
            .header("xi-api-key", elevenKey)
            .header("Accept", "audio/mpeg")
            .post(cuerpo.toRequestBody("application/json".toMediaType()))
            .build()

        http.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                // Sin internet u otro error de red -> voz del sistema.
                main.post { hablarSistema(texto, onFin) }
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { resp ->
                    val bytes = resp.body?.bytes()
                    if (!resp.isSuccessful || bytes == null || bytes.isEmpty()) {
                        main.post { hablarSistema(texto, onFin) }
                        return
                    }
                    val archivo = try {
                        File.createTempFile("asistente_voz", ".mp3", appContext.cacheDir).apply {
                            writeBytes(bytes)
                        }
                    } catch (e: Exception) {
                        main.post { hablarSistema(texto, onFin) }
                        return
                    }
                    main.post { reproducir(archivo, texto, onFin) }
                }
            }
        })
    }

    private fun reproducir(archivo: File, texto: String, onFin: () -> Unit) {
        try {
            liberarPlayer()
            val mp = MediaPlayer()
            player = mp
            mp.setDataSource(archivo.absolutePath)
            mp.setOnPreparedListener {
                // Enganchamos el medidor de nivel a ESTA sesión de audio. Si no se
                // puede (permiso/equipo), usamos la envolvente sintética: el orbe
                // igual se mueve mientras habla.
                if (!engancharVisualizer(it.audioSessionId)) arrancarEnvolvente()
                it.start()
            }
            mp.setOnCompletionListener {
                soltarVisualizer()
                pararEnvolvente()
                _nivel.value = 0f
                onFin()
                liberarPlayer()
                archivo.delete()
            }
            mp.setOnErrorListener { _, _, _ ->
                soltarVisualizer()
                pararEnvolvente()
                _nivel.value = 0f
                archivo.delete()
                // Si falla la reproducción, lo decimos con la voz del sistema.
                hablarSistema(texto, onFin)
                true
            }
            mp.prepareAsync()
        } catch (e: Exception) {
            archivo.delete()
            hablarSistema(texto, onFin)
        }
    }

    private fun liberarPlayer() {
        soltarVisualizer()
        player?.let {
            try { it.stop() } catch (_: Exception) {}
            it.release()
        }
        player = null
    }

    /* ---------------- Medición de nivel (orbe reactivo) ---------------- */

    /**
     * Engancha un Visualizer a la sesión de audio del MediaPlayer y publica el
     * RMS de la onda (0..1) en [_nivel]. Devuelve false si no se pudo (sin
     * permiso RECORD_AUDIO, equipo sin efecto, etc.) para activar el respaldo.
     *
     * El callback llega en un hilo aparte: MutableStateFlow.value es thread-safe,
     * así que está OK escribir desde ahí.
     */
    private fun engancharVisualizer(sessionId: Int): Boolean {
        return try {
            soltarVisualizer()
            val v = Visualizer(sessionId)
            // captureSize debe ser potencia de 2 dentro del rango soportado.
            v.captureSize = Visualizer.getCaptureSizeRange()[1].coerceAtMost(1024)
            v.setDataCaptureListener(
                object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(viz: Visualizer?, waveform: ByteArray?, samplingRate: Int) {
                        if (waveform == null) return
                        // RMS de PCM 8-bit sin signo (centrado en 128) -> 0..1.
                        var suma = 0.0
                        for (b in waveform) {
                            val muestra = (b.toInt() and 0xFF) - 128
                            suma += (muestra * muestra).toDouble()
                        }
                        val rms = sqrt(suma / waveform.size) / 128.0
                        // La voz ronda RMS bajo: gano y recorto.
                        val objetivo = (rms * 3.2).coerceIn(0.0, 1.0).toFloat()
                        // Ataque rápido, caída lenta: late con vida, no tiembla.
                        nivelSuavizado = if (objetivo > nivelSuavizado)
                            nivelSuavizado + (objetivo - nivelSuavizado) * 0.6f
                        else
                            nivelSuavizado + (objetivo - nivelSuavizado) * 0.25f
                        _nivel.value = nivelSuavizado
                    }

                    override fun onFftDataCapture(viz: Visualizer?, fft: ByteArray?, samplingRate: Int) {}
                },
                Visualizer.getMaxCaptureRate(),   // máxima fluidez
                true,    // queremos waveform
                false    // no FFT
            )
            v.enabled = true
            visualizer = v
            true
        } catch (e: Exception) {
            visualizer = null
            false
        }
    }

    private fun soltarVisualizer() {
        visualizer?.let {
            try { it.enabled = false } catch (_: Exception) {}
            try { it.release() } catch (_: Exception) {}
        }
        visualizer = null
        nivelSuavizado = 0f
    }

    /* ---- Envolvente sintética: respaldo cuando no hay Visualizer (voz del
     *      sistema, o equipo que no deja medir). Imita la cadencia del habla. ---- */

    private var envolventeActiva = false
    private var faseEnvolvente = 0f
    private val tickEnvolvente = object : Runnable {
        override fun run() {
            if (!envolventeActiva) return
            faseEnvolvente += 0.42f
            val s1 = 0.5 + 0.5 * sin(faseEnvolvente.toDouble())
            val s2 = 0.5 + 0.5 * sin(faseEnvolvente * 1.7 + 0.6)
            // ~0.30..0.85: nunca muerto, con altibajos tipo voz.
            _nivel.value = (0.30 + 0.55 * s1 * s2).toFloat().coerceIn(0f, 1f)
            main.postDelayed(this, 55)
        }
    }

    private fun arrancarEnvolvente() {
        if (envolventeActiva) return
        envolventeActiva = true
        faseEnvolvente = 0f
        main.post(tickEnvolvente)
    }

    private fun pararEnvolvente() {
        envolventeActiva = false
        main.removeCallbacks(tickEnvolvente)
        _nivel.value = 0f
    }

    /* ---------------- Voz del sistema (fallback) ---------------- */

    private fun hablarSistema(texto: String, onFin: () -> Unit) {
        val t = tts
        if (!ttsListo || t == null) { onFin(); return }
        alTerminarTts = onFin
        // La envolvente arranca en onStart del listener (cuando realmente suena).
        t.speak(texto, TextToSpeech.QUEUE_FLUSH, null, "asistente")
    }

    companion object {
        private const val ELEVEN_URL = "https://api.elevenlabs.io/v1/text-to-speech"
        // Voz "Eric": premade (gratis), masculino estadounidense "smooth, trustworthy, classy",
        // verificada en español. Rinde el español MÁS NEUTRO que la británica "Daniel"
        // (onwK4e9ZLuTAKqWW03F9) que anglicaba los números. Con eleven_multilingual_v2 suena bien.
        // OJO: las voces de BIBLIOTECA (como "Jorge", kydoJpcxFqcST9GLeNVy, latinoamericano) son
        // mejores aún para español PERO requieren plan PAGO (en el tier gratis dan 402). Si pagas
        // el plan, cambia este id por kydoJpcxFqcST9GLeNVy.
        private const val ELEVEN_VOICE = "cjVigY5qzO86Huf0OWal"
    }
}
