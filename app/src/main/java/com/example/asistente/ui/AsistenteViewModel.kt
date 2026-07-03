package com.example.asistente.ui

import android.app.Application
import android.content.Context
import android.speech.SpeechRecognizer
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.asistente.AsistenteApp
import com.example.asistente.api.AccionDto
import com.example.asistente.api.ClaudeClient
import com.example.asistente.api.ClaudeException
import com.example.asistente.api.SystemPrompt
import com.example.asistente.data.Categoria
import com.example.asistente.data.Config
import com.example.asistente.data.Cuenta
import com.example.asistente.data.DetalleCicloTarjeta
import com.example.asistente.data.Dinero
import com.example.asistente.data.EstadoFinanciero
import com.example.asistente.data.EstadoInteraccion
import com.example.asistente.data.FechasCicloTarjeta
import com.example.asistente.data.Importancia
import com.example.asistente.data.Interaccion
import com.example.asistente.data.Backup
import com.example.asistente.data.Lugar
import com.example.asistente.data.MedioPago
import com.example.asistente.data.ModoDev
import com.example.asistente.data.Moneda
import com.example.asistente.data.Preferencias
import com.example.asistente.data.ResumenTarjeta
import com.example.asistente.data.TipoInteraccion
import com.example.asistente.data.dao.LugarConStats
import com.example.asistente.data.dao.MovimientoVista
import com.example.asistente.data.dao.VencimientoDetalle
import com.example.asistente.data.dao.VencimientoHistorial
import com.example.asistente.logic.AccionAplicador
import com.example.asistente.notif.Recordatorios
import com.example.asistente.voice.Locutor
import com.example.asistente.voice.ReconocedorVoz
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/* ---- Modelos de estado de la UI ---- */

enum class Autor { USUARIO, ASISTENTE, SISTEMA }

data class Mensaje(val autor: Autor, val texto: String, val hora: Instant? = null)

data class ChatUi(
    val mensajes: List<Mensaje> = listOf(
        Mensaje(Autor.ASISTENTE, "A su disposición. ¿Qué movimiento registramos?")
    ),
    val escuchando: Boolean = false,
    val procesando: Boolean = false,
    val hablando: Boolean = false,    // Asistente está leyendo su respuesta en voz alta
    val parcial: String = ""          // lo que se va entendiendo en vivo al hablar
)

data class EstadoUi(
    val estado: EstadoFinanciero? = null,
    val cargando: Boolean = true
)

data class CatalogosUi(
    val cuentas: List<Cuenta> = emptyList(),
    val categorias: List<Categoria> = emptyList()
)

/** Estado del backup manual de producción para la pantalla de Ajustes. */
data class BackupUi(val existe: Boolean = false, val timestampMillis: Long = 0L)

/** Acción sensible esperando que el usuario confirme con botones en el chat. */
data class PendienteUi(
    val interaccionId: Long,
    val descripcion: String,
    val acciones: List<AccionDto>
)

/**
 * ViewModel ÚNICO de la app, compartido por todas las pantallas (mismo
 * ViewModelStoreOwner = la Activity). Así el dashboard, la carga manual y el
 * chat ven siempre el mismo estado y se refresca todo junto tras cada cambio.
 */
class AsistenteViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = (app as AsistenteApp).repository
    private val cliente = ClaudeClient()
    private val aplicador = AccionAplicador(repo)
    private val voz = ReconocedorVoz(app)
    private val locutor = Locutor(app)
    private val json = Json { encodeDefaults = true }
    private var erroresSilencio = 0   // silencios seguidos en modo conversación
    private var sesionVoz = 0         // token de sesión de voz: invalida callbacks viejos al cancelar

    private val _chat = MutableStateFlow(ChatUi())
    val chat: StateFlow<ChatUi> = _chat.asStateFlow()

    /** Nivel de voz (0..1) mientras Asistente habla. Alimenta el orbe reactivo. */
    val nivelVoz: StateFlow<Float> = locutor.nivel

    /** Nivel del micrófono (0..1) mientras el usuario habla. El orbe palpita con TU voz al escuchar. */
    val nivelEntrada: StateFlow<Float> = voz.nivel

    /** Acción sensible pendiente de confirmar (tarjeta con botones en el chat). */
    private val _pendiente = MutableStateFlow<PendienteUi?>(null)
    val pendiente: StateFlow<PendienteUi?> = _pendiente.asStateFlow()

    /* --- Estado financiero + listas: REACTIVOS. Salen de Flows de Room (stateIn):
     *     Room re-emite al cambiar las tablas, así la UI se actualiza SOLA tras
     *     cualquier acción (voz, manual o confirmación). No hay "refrescar a mano". --- */

    val estado: StateFlow<EstadoUi> = repo.estadoFlow
        .map { EstadoUi(estado = it, cargando = false) }
        .catch { emit(EstadoUi(cargando = false)) }   // ante un error, al menos cortamos el spinner
        .stateIn(viewModelScope, SharingStarted.Eagerly, EstadoUi(cargando = true))

    val historial: StateFlow<List<MovimientoVista>> =
        repo.historialFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Pantalla Tarjetas: movimientos en débito (filtrables) y ciclos de crédito.
    val debito: StateFlow<List<MovimientoVista>> =
        repo.debitoFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val ciclosTarjeta: StateFlow<List<ResumenTarjeta>> =
        repo.ciclosTarjetaFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Fechas (flexibles) de cierre/vencimiento del ciclo actual + próximos, editables.
    val fechasTarjeta: StateFlow<List<FechasCicloTarjeta>> =
        repo.fechasTarjetaFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Pantalla Vencimientos: abiertos (por pagar) y pagados del ciclo.
    val vencimientos: StateFlow<List<VencimientoDetalle>> =
        repo.vencimientosAbiertosFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val vencimientosPagados: StateFlow<List<VencimientoDetalle>> =
        repo.vencimientosPagadosFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // "Ciclos anteriores": vencimientos de meses pasados (con su monto y estado de pago).
    val vencimientosHistorial: StateFlow<List<VencimientoHistorial>> =
        repo.vencimientosHistorialFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Pantalla Lugares: lugares con stats derivadas del ledger.
    val lugares: StateFlow<List<LugarConStats>> =
        repo.lugaresFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Pantalla Ahorro: historial de depósitos/retiros de Ahorro (reactivo).
    val ahorroMovimientos: StateFlow<List<MovimientoVista>> =
        repo.ahorroMovimientosFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val config: StateFlow<Config?> =
        repo.configFlow.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /* --- Catálogos (cuentas/categorías) y preferencias: cambian poco, se cargan una vez. --- */
    private val _catalogos = MutableStateFlow(CatalogosUi())
    val catalogos: StateFlow<CatalogosUi> = _catalogos.asStateFlow()

    private val _preferencias = MutableStateFlow<Preferencias?>(null)
    val preferencias: StateFlow<Preferencias?> = _preferencias.asStateFlow()

    // Aviso fugaz para snackbars ("Listo, gasto cargado").
    private val _aviso = MutableStateFlow<String?>(null)
    val aviso: StateFlow<String?> = _aviso.asStateFlow()
    fun limpiarAviso() { _aviso.update { null } }

    // Texto dictado por el MICRÓFONO DEL CHAT (modo dictado, SIN IA): el Composer lo vuelca al
    // campo de texto y luego lo limpia. Es como el micrófono del teclado: no manda ni gasta API.
    private val _dictado = MutableStateFlow<String?>(null)
    val dictado: StateFlow<String?> = _dictado.asStateFlow()
    fun limpiarDictado() { _dictado.update { null } }

    // Bienvenida del primer arranque: ofrecer cargar datos de ejemplo o empezar limpio.
    private val _mostrarBienvenida = MutableStateFlow(false)
    val mostrarBienvenida: StateFlow<Boolean> = _mostrarBienvenida.asStateFlow()

    // Modo DEV ↔ PRODUCTIVO. Se lee una vez al crear el VM (solo cambia reiniciando la app).
    private val _modoDev = MutableStateFlow(ModoDev.enDev(app))
    val modoDev: StateFlow<Boolean> = _modoDev.asStateFlow()

    // Recordatorios (notificaciones diarias). Interruptor en Config; persiste en SharedPreferences.
    private val _recordatorios = MutableStateFlow(Recordatorios.habilitado(app))
    val recordatorios: StateFlow<Boolean> = _recordatorios.asStateFlow()
    fun setRecordatorios(on: Boolean) {
        Recordatorios.setHabilitado(getApplication(), on)
        _recordatorios.update { on }
        _aviso.update { if (on) "Recordatorios activados." else "Recordatorios apagados." }
    }

    // Backup manual de producción: ¿hay uno? + fecha (epoch millis, 0 = nunca). Para la UI de Ajustes.
    private val _backup = MutableStateFlow(BackupUi())
    val backup: StateFlow<BackupUi> = _backup.asStateFlow()
    private fun refrescarBackup() {
        val (existe, ts) = Backup.info(getApplication())
        _backup.update { BackupUi(existe, ts) }
    }

    // Modo conversación: Asistente responde HABLANDO y, al terminar, vuelve a
    // escuchar solo (diálogo fluido, manos libres).
    private val _modoConversacion = MutableStateFlow(false)
    val modoConversacion: StateFlow<Boolean> = _modoConversacion.asStateFlow()
    fun alternarConversacion() {
        val nuevo = !_modoConversacion.value
        _modoConversacion.update { nuevo }
        erroresSilencio = 0
        if (!nuevo) cancelarVozActual()
    }

    /**
     * Tap sobre el orbe / micrófono: máquina de estados de la voz.
     *  - hablando   -> interrumpe a Asistente y arranca a escuchar (barge-in)
     *  - escuchando -> corta el micrófono (sin procesar)
     *  - pensando   -> se ignora (no se puede cancelar la llamada de red en curso)
     *  - reposo     -> arranca a escuchar
     */
    fun alternarEscucha() {
        when {
            _chat.value.hablando -> { cancelarVozActual(); empezarAEscuchar() }
            // Escuchando: en el chat, tocar = TERMINAR y mandar (fuerza el resultado,
            // no descarta). En modo conversación, tocar = cortar (pausa el diálogo).
            _chat.value.escuchando ->
                if (_modoConversacion.value) cancelarVozActual() else voz.finalizar()
            _chat.value.procesando -> { /* no-op: la red ya está en vuelo */ }
            else -> empezarAEscuchar()
        }
    }

    /**
     * Invalida la sesión de voz: corta reconocedor + locutor y apaga flags.
     * Subir el token hace que cualquier reinicio automático pendiente (silencios,
     * o el onFin del locutor) se descarte: así la cancelación SIEMPRE pega.
     */
    private fun cancelarVozActual() {
        sesionVoz++
        voz.cancelar()
        locutor.detener()
        _chat.update { it.copy(escuchando = false, hablando = false, parcial = "") }
    }

    init {
        viewModelScope.launch {
            try {
                repo.asegurarBase()   // categorías, cuentas, config, preferencias (idempotente)
                cargarImperativos()
                hidratarChat()
                refrescarBackup()
                // Primer arranque: NO cargamos la demo de una vez. Preguntamos.
                if (!demoResuelto()) _mostrarBienvenida.update { true }
            } catch (e: Exception) {
                // Si el arranque falla (DB corrupta, migración, etc.), avisamos. El
                // estado/listas son reactivos: igual emiten lo que haya en la DB.
                agregar(Autor.SISTEMA, "Tuve un problema al iniciar: ${e.message ?: "error desconocido"}")
            }
        }
    }

    fun hayReconocimiento(): Boolean = voz.disponible()

    /* ===================================================================
     *  CARGA DE IMPERATIVOS
     *  Estado, listas y config son REACTIVOS (Flows + stateIn): se actualizan
     *  solos. Acá solo cargamos lo que NO es reactivo: catálogos (cuentas/
     *  categorías para dropdowns), preferencias y la confirmación pendiente.
     * =================================================================== */

    private suspend fun cargarImperativos() = coroutineScope {
        val catalogosD = async { CatalogosUi(repo.cuentasActivas(), repo.categorias()) }
        val prefsD = async { repo.preferencias() }
        val pendD = async { repo.confirmacionPendiente() }

        _catalogos.update { catalogosD.await() }
        _preferencias.update { prefsD.await() }
        // Si quedó una acción esperando confirmación (de una sesión anterior), restaura la tarjeta.
        val pend = pendD.await()
        val aj = pend?.accionJson
        _pendiente.update {
            if (pend != null && aj != null) {
                try { PendienteUi(pend.id, pend.resumen, json.decodeFromString<List<AccionDto>>(aj)) }
                catch (e: Exception) { null }
            } else null
        }
    }

    /**
     * Repuebla el chat de la UI con los últimos turnos guardados, para que al abrir la app el usuario
     * vea la conversación donde la dejó (la memoria que se manda a la API ya sale de la DB).
     */
    private suspend fun hidratarChat() {
        val turnos = repo.turnosRecientes(16)
        if (turnos.isEmpty()) return
        val mensajes = buildList {
            for (t in turnos) {
                add(Mensaje(Autor.USUARIO, t.usuario))
                add(Mensaje(Autor.ASISTENTE, t.asistente))
            }
        }
        _chat.update { it.copy(mensajes = mensajes) }
    }

    /** ¿Ya se resolvió qué hacer en el primer arranque (cargar demo o empezar limpio)? */
    private fun demoResuelto(): Boolean =
        getApplication<Application>()
            .getSharedPreferences("asistente", Context.MODE_PRIVATE)
            .getBoolean("demo_v1", false)

    /** Detalle de un ciclo de tarjeta (cuotas, totales, fechas). Lo pide la pantalla al entrar. */
    suspend fun detalleCiclo(ciclo: YearMonth): DetalleCicloTarjeta? = repo.resumenCicloDetallado(ciclo)

    /**
     * Fija a mano las fechas (cierre/vencimiento) de un ciclo de tarjeta desde la UI.
     * No hace falta refrescar: las fechas/tarjeta son reactivas (cambia tarjeta_ciclos).
     */
    fun ajustarCicloTarjeta(ciclo: YearMonth, cierre: LocalDate?, vencimiento: LocalDate?) {
        viewModelScope.launch {
            repo.ajustarCicloTarjeta(ciclo, cierre, vencimiento)
            _aviso.update { "Listo, fechas de la tarjeta actualizadas." }
        }
    }

    /** Paga el resumen de tarjeta de un ciclo en una moneda (pesos o dólares). */
    fun pagarTarjeta(ciclo: YearMonth, moneda: Moneda) = viewModelScope.launch {
        val ok = repo.pagarResumenTarjeta(ciclo, moneda)
        _aviso.update {
            if (ok) "Listo, registré el pago de la tarjeta."
            else "No lo pagué: o todavía no cerró, o no hay monto, o ya estaba pago."
        }
    }

    /* ===================================================================
     *  VOZ / CHAT
     * =================================================================== */

    fun empezarAEscuchar() {
        if (_chat.value.escuchando || _chat.value.procesando) return
        // Si el equipo no tiene motor de reconocimiento, avisamos claro (en vez de
        // quedar mudo) y no entramos en modo conversación a ciegas.
        if (!voz.disponible()) {
            agregar(Autor.SISTEMA, "Tu equipo no tiene reconocimiento de voz disponible. Escríbeme y listo.")
            _modoConversacion.update { false }
            return
        }
        locutor.detener()   // por si estaba hablando, no se pisa
        val token = ++sesionVoz
        _chat.update { it.copy(escuchando = true, parcial = "") }
        voz.escuchar(
            onParcial = { p -> if (token == sesionVoz) _chat.update { it.copy(parcial = p) } },
            onResultado = { frase ->
                if (token != sesionVoz) return@escuchar   // sesión cancelada: ignorar
                erroresSilencio = 0
                _chat.update { it.copy(parcial = "") }
                procesarFrase(frase)
            },
            onError = { codigo, msg -> if (token == sesionVoz) manejarErrorVoz(codigo, msg) },
            onFin = { if (token == sesionVoz) _chat.update { it.copy(escuchando = false) } }
        )
    }

    /* ===================================================================
     *  DICTADO (micrófono del chat) — transcribe al campo de texto, SIN IA.
     *  Como el micrófono del teclado: no manda nada ni gasta API; el usuario revisa
     *  y envía a mano. Más tolerante al silencio (no corta apenas haces una pausa).
     * =================================================================== */

    /** Tap del micrófono del chat: arranca a dictar, o termina y vuelca lo dicho al campo. */
    fun alternarDictado() {
        when {
            _chat.value.escuchando -> voz.finalizar()   // termina y fuerza el resultado al campo
            _chat.value.procesando -> { /* no-op */ }
            else -> dictar()
        }
    }

    private fun dictar() {
        if (_chat.value.escuchando || _chat.value.procesando) return
        if (!voz.disponible()) {
            agregar(Autor.SISTEMA, "Tu equipo no tiene reconocimiento de voz. Escríbeme y listo.")
            return
        }
        locutor.detener()
        val token = ++sesionVoz
        _chat.update { it.copy(escuchando = true, parcial = "") }
        voz.escuchar(
            onParcial = { p -> if (token == sesionVoz) _chat.update { it.copy(parcial = p) } },
            onResultado = { frase ->
                if (token != sesionVoz) return@escuchar
                _chat.update { it.copy(parcial = "", escuchando = false) }
                _dictado.update { frase }   // -> al campo de texto, NO a la IA
            },
            onError = { codigo, _ ->
                if (token != sesionVoz) return@escuchar
                _chat.update { it.copy(parcial = "", escuchando = false) }
                if (codigo == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
                    agregar(Autor.SISTEMA, "Necesito permiso de micrófono para dictar.")
                // Otros errores (silencio/no-match) no molestan: simplemente no agrega nada.
            },
            onFin = { if (token == sesionVoz) _chat.update { it.copy(escuchando = false) } },
            dictado = true
        )
    }

    /**
     * Manejo de errores del reconocedor. En modo conversación NO molestamos al
     * usuario: reintentamos escuchar solos. Tras varios silencios seguidos hacemos
     * una pausa (el orbe vuelve a mostrar "Hablar"). Fuera de conversación, solo
     * avisamos errores reales (no el ruido técnico del corte, como el código 11).
     */
    private fun manejarErrorVoz(codigo: Int, msg: String) {
        _chat.update { it.copy(parcial = "") }

        if (codigo == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
            agregar(Autor.SISTEMA, "Necesito permiso de micrófono para escucharte.")
            _modoConversacion.update { false }
            return
        }

        if (_modoConversacion.value) {
            val esSilencio = codigo == SpeechRecognizer.ERROR_NO_MATCH ||
                codigo == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
            if (esSilencio) erroresSilencio++ else erroresSilencio = 0
            if (erroresSilencio < 3) {
                val token = sesionVoz
                viewModelScope.launch {
                    delay(350)
                    if (token == sesionVoz && _modoConversacion.value &&
                        !_chat.value.escuchando && !_chat.value.procesando) {
                        empezarAEscuchar()
                    }
                }
            } else {
                erroresSilencio = 0   // pausa: el usuario retoma tocando el orbe
            }
            return
        }

        when (codigo) {
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                agregar(Autor.SISTEMA, "No te entendí. Prueba de nuevo.")
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
            SpeechRecognizer.ERROR_SERVER ->
                agregar(Autor.SISTEMA, "Problema con el reconocimiento de voz.")
            // Antes se tragaban en silencio (de ahí el "no pasa nada"). Ahora avisamos:
            // el rescate del parcial ya cubre el caso en que igual se entendió algo.
            SpeechRecognizer.ERROR_AUDIO, SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
            SpeechRecognizer.ERROR_CLIENT ->
                agregar(Autor.SISTEMA, "No pude capturar el audio. Prueba de nuevo.")
            else -> { /* otros códigos raros: no molestamos */ }
        }
    }

    fun procesarTexto(frase: String) {
        if (frase.isBlank()) return
        procesarFrase(frase.trim())
    }

    private fun procesarFrase(frase: String) {
        agregar(Autor.USUARIO, frase)
        _chat.update { it.copy(procesando = true) }
        val tokenTurno = sesionVoz   // si cancelan mientras pensamos, no hablamos al pedo

        viewModelScope.launch {
            try {
                // Las lecturas de contexto son independientes -> en paralelo, así el armado
                // del mensaje no suma latencia antes de la (lenta) llamada a la API.
                val estadoFin: EstadoFinanciero
                val turnos: List<com.example.asistente.data.TurnoChat>
                val cuentas: List<Cuenta>
                val categorias: List<Categoria>
                val pendiente: Interaccion?
                val prefs: Preferencias
                val movs: List<MovimientoVista>
                coroutineScope {
                    val estadoD = async { repo.estadoActual() }
                    val turnosD = async { repo.turnosRecientes(16) }
                    val cuentasD = async { repo.cuentasActivas() }
                    val categoriasD = async { repo.categorias() }
                    val pendienteD = async { repo.confirmacionPendiente() }
                    val prefsD = async { repo.preferencias() }
                    val movsD = async { repo.movimientosRecientes(60) }
                    estadoFin = estadoD.await(); turnos = turnosD.await()
                    cuentas = cuentasD.await(); categorias = categoriasD.await()
                    pendiente = pendienteD.await(); prefs = prefsD.await(); movs = movsD.await()
                }

                val system = SystemPrompt.systemPrompt(prefs.instruccionesExtra)
                // MEMORIA: la conversación previa va como turnos reales user/assistant.
                val historial = turnos.flatMap {
                    listOf("user" to it.usuario, "assistant" to it.asistente)
                }
                val mensaje = SystemPrompt.mensajeUsuario(
                    estado = estadoFin,
                    cuentas = cuentas,
                    categorias = categorias,
                    frase = frase,
                    movimientos = movs,
                    pendienteJson = pendiente?.accionJson
                )
                val resp = cliente.preguntar(system, historial, mensaje, prefs.modeloIa, prefs.maxTokens)

                val aplica = !resp.requiereConfirmacion && resp.acciones.isNotEmpty()
                if (aplica) aplicador.aplicar(resp.acciones)

                if (pendiente != null) {
                    // La pendiente se da por CONFIRMADA solo si esta respuesta aplica EXACTAMENTE esas
                    // mismas acciones; si el usuario cambió de tema (otras acciones o ninguna), se DESCARTA.
                    val confirmaPendiente = aplica &&
                        pendiente.accionJson == runCatching { json.encodeToString(resp.acciones) }.getOrNull()
                    repo.resolverConfirmacion(
                        pendiente.id,
                        if (confirmaPendiente) EstadoInteraccion.CONFIRMADA else EstadoInteraccion.DESCARTADA
                    )
                    _pendiente.update { null }   // se resolvió por conversación: sacamos la tarjeta
                }

                agregar(Autor.ASISTENTE, resp.respuesta)

                // Voz: Asistente responde HABLANDO solo en el modo conversación (el orbe). En el
                // chat, aunque dictes por micrófono, la respuesta va únicamente por TEXTO (no habla).
                // En conversación, al terminar de hablar vuelve a escuchar solo (diálogo fluido).
                // Si cancelaron/salieron mientras pensábamos (token cambiado), no empezamos a hablar.
                if (_modoConversacion.value && tokenTurno == sesionVoz) {
                    val token = ++sesionVoz
                    _chat.update { it.copy(hablando = true) }
                    locutor.hablar(resp.respuesta) {
                        if (token == sesionVoz) {
                            _chat.update { it.copy(hablando = false) }
                            if (_modoConversacion.value) viewModelScope.launch { empezarAEscuchar() }
                        }
                    }
                }

                val hayAcciones = resp.acciones.any { it.tipo != "consulta" }
                val nuevaId = repo.guardarInteraccion(
                    Interaccion(
                        fechaHora = Instant.now(),
                        tipo = if (hayAcciones) TipoInteraccion.ACCION else TipoInteraccion.CONSULTA,
                        resumen = resp.resumen ?: resp.respuesta,
                        importancia = if (hayAcciones) Importancia.ALTA else Importancia.NORMAL,
                        textoOriginal = frase,
                        respuestaAsistente = resp.respuesta,
                        accionJson = if (resp.requiereConfirmacion) json.encodeToString(resp.acciones) else null,
                        estado = if (resp.requiereConfirmacion)
                            EstadoInteraccion.PENDIENTE_CONFIRMACION
                        else EstadoInteraccion.EJECUTADA
                    )
                )

                // Acción sensible con acciones concretas -> mostramos la tarjeta de confirmación.
                if (resp.requiereConfirmacion && resp.acciones.isNotEmpty()) {
                    _pendiente.update { PendienteUi(nuevaId, resp.resumen ?: resp.respuesta, resp.acciones) }
                }
                // El estado/listas se actualizan solos (Flows reactivos) tras aplicar.
            } catch (e: ClaudeException) {
                agregar(Autor.SISTEMA, "No pude conectar con el servicio de IA: ${e.message}")
            } catch (e: Exception) {
                agregar(Autor.SISTEMA, "Algo salió mal: ${e.message}")
            } finally {
                _chat.update { it.copy(procesando = false) }
            }
        }
    }

    private fun agregar(autor: Autor, texto: String) {
        _chat.update { it.copy(mensajes = it.mensajes + Mensaje(autor, texto, Instant.now())) }
    }

    /* ===================================================================
     *  CONFIRMACIÓN IN-THREAD (tarjeta con botones en el chat)
     * =================================================================== */

    /** Confirma la acción sensible pendiente: la aplica y cierra la pendiente. */
    fun confirmarPendiente() = viewModelScope.launch {
        val p = _pendiente.value ?: return@launch
        _pendiente.update { null }   // null primero: evita doble aplicación si tocan dos veces
        try {
            aplicador.aplicar(p.acciones)
            repo.resolverConfirmacion(p.interaccionId, EstadoInteraccion.CONFIRMADA)
            // Persistimos el cierre como un turno: así la memoria (y el chat al reabrir) muestran que
            // se HIZO, y Asistente no vuelve a proponer la misma acción como si quedara sin responder.
            repo.guardarInteraccion(
                Interaccion(
                    fechaHora = Instant.now(),
                    tipo = TipoInteraccion.ACCION,
                    resumen = "Confirmado: ${p.descripcion}",
                    textoOriginal = "Sí, confirma.",
                    respuestaAsistente = "Hecho.",
                    importancia = Importancia.ALTA,
                    estado = EstadoInteraccion.EJECUTADA
                )
            )
            agregar(Autor.ASISTENTE, "Hecho.")
        } catch (e: Exception) {
            agregar(Autor.SISTEMA, "No pude aplicar la acción: ${e.message ?: "error"}")
        }
    }

    /** Descarta la acción sensible pendiente (no se aplica nada). */
    fun descartarPendiente() = viewModelScope.launch {
        val p = _pendiente.value ?: return@launch
        _pendiente.update { null }
        repo.resolverConfirmacion(p.interaccionId, EstadoInteraccion.DESCARTADA)
        repo.guardarInteraccion(
            Interaccion(
                fechaHora = Instant.now(),
                tipo = TipoInteraccion.DIALOGO,
                resumen = "Descartado: ${p.descripcion}",
                textoOriginal = "No, dejalo.",
                respuestaAsistente = "Listo, lo descarté.",
                estado = EstadoInteraccion.EJECUTADA
            )
        )
        agregar(Autor.ASISTENTE, "Listo, lo descarté.")
    }

    /* ===================================================================
     *  CARGA MANUAL (sin voz)
     * =================================================================== */

    fun cargarGasto(
        cuentaId: Long,
        montoCentavos: Long,
        categoriaId: Long?,
        medio: MedioPago,
        observaciones: String?
    ) = viewModelScope.launch {
        val cuenta = _catalogos.value.cuentas.firstOrNull { it.id == cuentaId } ?: return@launch
        repo.registrarEgreso(
            cuentaId = cuentaId,
            montoCentavos = montoCentavos,
            moneda = cuenta.moneda,
            categoriaId = categoriaId,
            medio = medio,
            observaciones = observaciones?.ifBlank { null }
        )
        _aviso.update { "Listo, gasto cargado." }    }

    fun cargarIngreso(
        cuentaId: Long,
        montoCentavos: Long,
        categoriaId: Long?,
        observaciones: String?
    ) = viewModelScope.launch {
        val cuenta = _catalogos.value.cuentas.firstOrNull { it.id == cuentaId } ?: return@launch
        repo.registrarIngreso(
            cuentaId = cuentaId,
            montoCentavos = montoCentavos,
            moneda = cuenta.moneda,
            categoriaId = categoriaId,
            observaciones = observaciones?.ifBlank { null }
        )
        _aviso.update { "Listo, ingreso cargado." }    }

    fun ajustarSaldo(cuentaId: Long, saldoObjetivoCentavos: Long) = viewModelScope.launch {
        repo.ajustarSaldo(cuentaId, saldoObjetivoCentavos)
        _aviso.update { "Saldo ajustado." }    }

    /** Edita la nota/observación de un movimiento del historial. */
    fun editarObservacion(id: Long, obs: String) = viewModelScope.launch {
        repo.editarObservacion(id, obs)
        _aviso.update { "Nota actualizada." }    }

    /** Elimina un movimiento y revierte su efecto (saldo + pago de obligación si lo había). */
    fun eliminarMovimiento(id: Long) = viewModelScope.launch {
        val r = repo.eliminarMovimiento(id)
        _aviso.update { if (r != null) "Listo, lo deshice y devolví el saldo." else "No encontré ese movimiento." }
    }

    /** Corrige un movimiento ya cargado (monto y/o nota). */
    fun editarMovimiento(id: Long, montoCentavos: Long?, observaciones: String?) = viewModelScope.launch {
        repo.editarMovimiento(id, montoCentavos, null, observaciones)
        _aviso.update { "Movimiento corregido." }
    }

    /* ===================================================================
     *  AHORRO (Ahorro): depositar / retirar desde la pantalla
     * =================================================================== */

    /** Manda dinero de la operativa UYU a Ahorro (sube el ahorro del ciclo). */
    fun enviarAAhorro(montoCentavos: Long) = viewModelScope.launch {
        val ok = repo.moverAAhorro(montoCentavos)
        _aviso.update {
            if (ok) "Listo, mandé ${Dinero.formatear(montoCentavos, Moneda.UYU)} a ahorro."
            else "No pude mover a ahorro. Revisa que estén las cuentas."
        }
    }

    /** Retira dinero del ahorro (Ahorro) de vuelta a la operativa UYU. */
    fun retirarDeAhorro(montoCentavos: Long) = viewModelScope.launch {
        val ok = repo.retirarDeAhorro(montoCentavos)
        _aviso.update {
            if (ok) "Listo, saqué ${Dinero.formatear(montoCentavos, Moneda.UYU)} del ahorro."
            else "No pude retirar: no puede superar lo que tienes en ahorro."
        }
    }

    /* ===================================================================
     *  VENCIMIENTOS (acciones desde la pantalla)
     * =================================================================== */

    /** Carga el monto real de una factura variable (pasa a FACTURADA). */
    fun facturar(instanciaId: Long, montoCentavos: Long) = viewModelScope.launch {
        repo.facturarInstancia(instanciaId, montoCentavos)
        _aviso.update { "Listo, factura cargada." }    }

    /** Marca un vencimiento como pagado (EGRESO desde la operativa de su moneda). */
    fun pagarVencimiento(instanciaId: Long) = viewModelScope.launch {
        val ok = repo.pagarVencimiento(instanciaId)
        _aviso.update { if (ok) "Hecho: vencimiento pagado." else "No lo pagué: ya estaba pago, o falta el monto/cuenta." }    }

    /** Marca un vencimiento como omitido (este mes no aplica). */
    fun omitirVencimiento(instanciaId: Long) = viewModelScope.launch {
        repo.omitirInstancia(instanciaId)
        _aviso.update { "Vencimiento omitido." }    }

    /**
     * Alta manual de una obligación (crea plantilla + primera instancia). 'primerVencimiento' es la
     * FECHA EXACTA del primer vencimiento: de ahí salen el día (para la plantilla recurrente) y el
     * mes/ciclo de la primera instancia. Así se puede fechar en otro mes (luz 01/07 estando a 28/06).
     */
    fun crearObligacion(
        concepto: String,
        categoriaId: Long,
        moneda: Moneda,
        montoCentavos: Long?,
        esVariable: Boolean,
        primerVencimiento: LocalDate,
        intervaloMeses: Int?
    ) = viewModelScope.launch {
        repo.crearObligacion(
            concepto = concepto,
            categoriaId = categoriaId,
            moneda = moneda,
            montoEstimadoCentavos = montoCentavos,
            esVariable = esVariable,
            diaVencimiento = primerVencimiento.dayOfMonth,
            intervaloMeses = intervaloMeses,
            ciclo = YearMonth.from(primerVencimiento)
        )
        _aviso.update { "Listo, sumé $concepto a tus vencimientos." }    }

    /** Edita un vencimiento existente (monto, fecha y/o concepto). */
    fun editarVencimiento(
        instanciaId: Long,
        montoCentavos: Long?,
        fecha: LocalDate?,
        concepto: String?
    ) = viewModelScope.launch {
        repo.editarVencimiento(instanciaId, montoCentavos, fecha, concepto)
        _aviso.update { "Vencimiento actualizado." }
    }

    /** Elimina un vencimiento (y su pago, si lo tenía). */
    fun eliminarVencimiento(instanciaId: Long) = viewModelScope.launch {
        repo.eliminarVencimiento(instanciaId)
        _aviso.update { "Vencimiento eliminado." }
    }

    /** Desmarca un pago hecho por error: devuelve el saldo y lo deja por pagar. */
    fun desmarcarPago(instanciaId: Long) = viewModelScope.launch {
        val ok = repo.desmarcarPagoVencimiento(instanciaId)
        _aviso.update { if (ok) "Listo, lo desmarqué y devolví el saldo." else "Ese vencimiento no estaba pago." }
    }

    /** Regenera los vencimientos del ciclo desde las plantillas (para un ciclo nuevo). */
    fun resetearVencimientos() = viewModelScope.launch {
        repo.resetearVencimientosDelCiclo()
        _aviso.update { "Vencimientos del ciclo regenerados." }
    }

    /* ===================================================================
     *  LUGARES (mini-CRM)
     * =================================================================== */

    /** Movimientos de un lugar (para el detalle). Lo pide la pantalla al entrar. */
    suspend fun movimientosDeLugar(lugarId: Long): List<MovimientoVista> = repo.movimientosDeLugar(lugarId)

    /** Alta de un lugar. */
    fun crearLugar(
        nombre: String,
        zona: String?,
        categoria: String?,
        costoTipicoCentavos: Long?,
        notas: String?
    ) = viewModelScope.launch {
        repo.crearLugar(nombre, zona, categoria, costoTipicoCentavos, notas)
        _aviso.update { "Anotado: $nombre va a la lista de lugares." }    }

    /** Edita un lugar (notas, zona, etc.). */
    fun editarLugar(lugar: Lugar) = viewModelScope.launch {
        repo.actualizarLugar(lugar)
        _aviso.update { "Lugar actualizado." }    }

    /* ===================================================================
     *  AJUSTES (preferencias de IA + config financiera)
     * =================================================================== */

    fun guardarPreferencias(p: Preferencias) = viewModelScope.launch {
        repo.guardarPreferencias(p)
        _preferencias.update { p }
        _aviso.update { "Preferencias guardadas." }
    }

    fun guardarConfig(c: Config) = viewModelScope.launch {
        repo.guardarConfig(c)
        // config es reactivo (configFlow) y dispara el recálculo del estado: nada que refrescar.
        _aviso.update { "Configuración guardada." }
    }

    /** Recarga el escenario de demo (borra lo transaccional y lo siembra de nuevo). */
    fun cargarDemo() = viewModelScope.launch {
        repo.cargarDemo()
        marcarDemoCargada()
        cargarImperativos()   // las listas/estado se actualizan solos; recargamos catálogos/pendiente
        hidratarChat()
        _aviso.update { "Listo, recargué los datos de demo." }
    }

    /** Bienvenida (1er arranque): cargar datos de EJEMPLO para explorar. */
    fun cargarDemoInicial() = viewModelScope.launch {
        repo.cargarDemo()
        marcarDemoCargada()
        _mostrarBienvenida.update { false }
        cargarImperativos(); hidratarChat()
        _aviso.update { "Listo, cargué datos de ejemplo para que explores." }
    }

    /** Bienvenida (1er arranque): empezar de cero (queda vacío; la demo no se vuelve a ofrecer). */
    fun empezarLimpio() {
        marcarDemoCargada()
        _mostrarBienvenida.update { false }
        _aviso.update { "Perfecto, empezamos limpio. Dime tus saldos cuando quieras." }
    }

    /**
     * RESET PRODUCTIVO para arrancar el nuevo ciclo: borra TODO lo transaccional y deja sembrados
     * tus vencimientos fijos con sus instancias del ciclo. Saldos en 0 (los fijas por voz).
     * Marca la demo como ya cargada para que NO vuelva a aparecer.
     */
    fun resetParaNuevoCiclo() = viewModelScope.launch {
        repo.resetParaNuevoCiclo(sembrarFijas = true)
        marcarDemoCargada()
        _chat.update { ChatUi() }
        cargarImperativos()
        _aviso.update { "Listo, app reseteada con tus vencimientos fijos. Empezamos limpio." }
    }

    /** Borra TODO sin sembrar nada (app totalmente vacía). */
    fun resetTotal() = viewModelScope.launch {
        repo.resetTotal()
        marcarDemoCargada()
        _chat.update { ChatUi() }
        cargarImperativos()
        _aviso.update { "Listo, borré todo. Empiezas de cero." }
    }

    /**
     * MODO DEV: respalda la base productiva y entra al sandbox. Sin reinicio: a partir de acá
     * todo lo que hagas (movimientos, vencimientos, charla) es descartable. Al salir vuelve todo.
     */
    fun entrarModoDev() = viewModelScope.launch {
        repo.checkpoint()                       // dejar el .db completo antes de copiarlo
        ModoDev.respaldarYEntrar(getApplication())
        _modoDev.update { true }
        _aviso.update { "Modo DEV activado. Prueba libre: al salir, vuelve todo a producción." }
    }

    /**
     * SALIR de DEV: restaura la base productiva exacta y descarta lo de dev. Reinicia la app para
     * sobreescribir el archivo con la base cerrada (sin riesgo de corrupción).
     */
    fun salirModoDev() = viewModelScope.launch {
        repo.checkpoint()
        ModoDev.restaurarYSalir(getApplication())   // reinicia la app
    }

    /**
     * BACKUP de producción: checkpointea la base y la copia al backup, sobreescribiendo el anterior.
     * Siempre queda UN backup ("el último"). No aplica en modo dev (ahí la base viva es el sandbox).
     */
    fun respaldarProduccion() = viewModelScope.launch {
        if (_modoDev.value) {
            _aviso.update { "Estás en modo dev. Salí a producción para respaldar tu data real." }
            return@launch
        }
        repo.checkpoint()   // dejar el .db completo antes de copiarlo
        Backup.respaldar(getApplication(), System.currentTimeMillis())
        refrescarBackup()
        _aviso.update { "Listo, backup de producción guardado." }
    }

    /**
     * RESTAURAR el último backup: sobreescribe la base con el backup y reinicia la app (la base se
     * restaura al arrancar, con Room cerrado => sin corrupción). El backup queda para volver a usarlo.
     */
    fun restaurarUltimoBackup() = viewModelScope.launch {
        repo.checkpoint()
        Backup.restaurarYReiniciar(getApplication())   // reinicia la app
    }

    /** Deja persistido que la demo ya no debe volver a cargarse en el próximo arranque. */
    private fun marcarDemoCargada() {
        getApplication<Application>()
            .getSharedPreferences("asistente", Context.MODE_PRIVATE)
            .edit().putBoolean("demo_v1", true).apply()
    }

    override fun onCleared() {
        super.onCleared()
        voz.destruir()
        locutor.liberar()
    }
}
