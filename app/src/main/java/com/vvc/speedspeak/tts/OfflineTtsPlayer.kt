package com.vvc.speedspeak.tts

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.vvc.speedspeak.model.PlaybackStatus
import com.vvc.speedspeak.model.TtsEngineType
import com.vvc.speedspeak.model.TtsVoice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import java.io.File
import java.util.Locale

class OfflineTtsPlayer(
    private val context: Context,
    private val scope: CoroutineScope
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var isInitialized = false

    private val _playbackStatus = MutableStateFlow(PlaybackStatus.IDLE)
    val playbackStatus: StateFlow<PlaybackStatus> = _playbackStatus.asStateFlow()

    private val _currentSentenceIndex = MutableStateFlow(0)
    val currentSentenceIndex: StateFlow<Int> = _currentSentenceIndex.asStateFlow()

    private val _totalSentences = MutableStateFlow(0)
    val totalSentences: StateFlow<Int> = _totalSentences.asStateFlow()

    private val _availableNativeVoices = MutableStateFlow<List<TtsVoice>>(emptyList())
    val availableNativeVoices: StateFlow<List<TtsVoice>> = _availableNativeVoices.asStateFlow()

    // Perfil activo: por defecto, la familia Kitten sobre la voz del sistema
    private val _activeVoice = MutableStateFlow(KittenVoiceCatalog.getDefaultVoice())
    val activeVoice: StateFlow<TtsVoice> = _activeVoice.asStateFlow()

    // Familia de perfiles activa (todas usan el TTS del sistema)
    private val _engineType = MutableStateFlow(TtsEngineType.KITTEN_TTS)
    val engineType: StateFlow<TtsEngineType> = _engineType.asStateFlow()

    private val _fallbackTriggered = MutableStateFlow<String?>(null)
    val fallbackTriggered: StateFlow<String?> = _fallbackTriggered.asStateFlow()

    private val _speechRate = MutableStateFlow(1.0f)
    val speechRate: StateFlow<Float> = _speechRate.asStateFlow()

    private val _speechPitch = MutableStateFlow(1.0f)
    val speechPitch: StateFlow<Float> = _speechPitch.asStateFlow()

    /** Progreso de exportación WAV: null si no hay exportación en curso. */
    private val _exportProgress = MutableStateFlow<Float?>(null)
    val exportProgress: StateFlow<Float?> = _exportProgress.asStateFlow()

    // Callbacks de utterances de exportación, por utteranceId. El listener de
    // reproducción los ignora: éxito solo cuando TODOS los segmentos terminan.
    private val exportCallbacks = mutableMapOf<String, (Boolean) -> Unit>()
    @Volatile private var exportCancelled = false

    private var sentences: List<String> = emptyList()
    private var isPaused = false

    init {
        tts = TextToSpeech(context.applicationContext, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isInitialized = true
            setupProgressListener()
            loadAvailableVoices()
            applyVoiceConfig()
        } else {
            handleEngineFailure("Error de inicialización TTS")
        }
    }

    private fun setupProgressListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                if (utteranceId != null && exportCallbacks.containsKey(utteranceId)) return
                scope.launch(Dispatchers.Main) {
                    _playbackStatus.value = PlaybackStatus.PLAYING
                }
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId != null) {
                    exportCallbacks.remove(utteranceId)?.let { it(true); return }
                }
                scope.launch(Dispatchers.Main) {
                    if (isPaused) return@launch
                    val nextIndex = _currentSentenceIndex.value + 1
                    if (nextIndex < sentences.size) {
                        _currentSentenceIndex.value = nextIndex
                        speakCurrentSentence()
                    } else {
                        _playbackStatus.value = PlaybackStatus.COMPLETED
                        _currentSentenceIndex.value = 0
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (utteranceId != null) {
                    exportCallbacks.remove(utteranceId)?.let { it(false); return }
                }
                scope.launch(Dispatchers.Main) {
                    handleSpeechError()
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                if (utteranceId != null) {
                    exportCallbacks.remove(utteranceId)?.let { it(false); return }
                }
                scope.launch(Dispatchers.Main) {
                    handleSpeechError()
                }
            }
        })
    }

    /**
     * Reintento resiliente: si la familia de perfiles activa encuentra un error
     * al sintetizar, se reconfigura el motor TTS del sistema con la familia
     * alternativa para que la lectura continúe sin interrupción.
     */
    private fun handleSpeechError() {
        if (_engineType.value == TtsEngineType.KITTEN_TTS) {
            _fallbackTriggered.value = "Error de síntesis con el perfil actual. Reintentando con la familia de perfiles alternativa del sistema..."
            _engineType.value = TtsEngineType.KOKORO_82M
            _activeVoice.value = KokoroVoiceCatalog.getDefaultVoice()
            applyVoiceConfig()
            speakCurrentSentence()
        } else {
            _playbackStatus.value = PlaybackStatus.ERROR
        }
    }

    private fun handleEngineFailure(reason: String) {
        if (_engineType.value == TtsEngineType.KITTEN_TTS) {
            _fallbackTriggered.value = "Fallo en la voz del sistema ($reason). Cambiando a la familia de perfiles alternativa..."
            _engineType.value = TtsEngineType.KOKORO_82M
            _activeVoice.value = KokoroVoiceCatalog.getDefaultVoice()
        } else {
            _playbackStatus.value = PlaybackStatus.ERROR
        }
    }

    fun dismissFallbackNotice() {
        _fallbackTriggered.value = null
    }

    private fun loadAvailableVoices() {
        tts?.let { engine ->
            val nativeList = mutableListOf<TtsVoice>()
            try {
                val voices = engine.voices ?: emptySet()
                for (v in voices) {
                    val locale = v.locale
                    val isSpanish = locale.language.equals("es", ignoreCase = true)
                    val isEnglish = locale.language.equals("en", ignoreCase = true)
                    if (isSpanish || isEnglish) {
                        val flag = when (locale.country.uppercase(Locale.ROOT)) {
                            "MX" -> "🇲🇽"
                            "ES" -> "🇪🇸"
                            "US" -> "🇺🇸"
                            "GB" -> "🇬🇧"
                            "AR" -> "🇦🇷"
                            "CO" -> "🇨🇴"
                            else -> if (isSpanish) "🌎" else "🌐"
                        }
                        val gender = if (v.name.contains("female", ignoreCase = true) || v.name.contains("f0", ignoreCase = true)) "Femenino" else "Masculino"
                        nativeList.add(
                            TtsVoice(
                                id = v.name,
                                name = v.name,
                                localeTag = locale.toLanguageTag(),
                                displayName = "${locale.displayLanguage} (${locale.displayCountry.ifBlank { locale.country }})",
                                gender = gender,
                                accentFlag = flag,
                                isKokoro = false,
                                isKitten = false,
                                description = "Voz nativa instalada localmente en Android"
                            )
                        )
                    }
                }
            } catch (_: Exception) {
                // Voices lookup unsupported on some older engines
            }
            _availableNativeVoices.value = nativeList.sortedBy { it.displayName }
        }
    }

    fun setSentences(newSentences: List<String>) {
        stop()
        sentences = newSentences
        _totalSentences.value = newSentences.size
        _currentSentenceIndex.value = 0
    }

    fun play() {
        if (sentences.isEmpty()) return
        isPaused = false
        if (!isInitialized) return
        _playbackStatus.value = PlaybackStatus.PLAYING
        speakCurrentSentence()
    }

    fun pause() {
        if (_playbackStatus.value == PlaybackStatus.PLAYING) {
            isPaused = true
            tts?.stop()
            _playbackStatus.value = PlaybackStatus.PAUSED
        }
    }

    fun resume() {
        if (_playbackStatus.value == PlaybackStatus.PAUSED) {
            play()
        }
    }

    fun stop() {
        isPaused = false
        tts?.stop()
        _playbackStatus.value = PlaybackStatus.IDLE
        _currentSentenceIndex.value = 0
    }

    fun skipPrevious() {
        if (sentences.isEmpty()) return
        val wasPlaying = _playbackStatus.value == PlaybackStatus.PLAYING
        tts?.stop()
        val target = maxOf(0, _currentSentenceIndex.value - 1)
        _currentSentenceIndex.value = target
        if (wasPlaying) {
            speakCurrentSentence()
        }
    }

    fun skipNext() {
        if (sentences.isEmpty()) return
        val wasPlaying = _playbackStatus.value == PlaybackStatus.PLAYING
        tts?.stop()
        val target = minOf(sentences.size - 1, _currentSentenceIndex.value + 1)
        _currentSentenceIndex.value = target
        if (wasPlaying) {
            speakCurrentSentence()
        }
    }

    fun seekToSentence(index: Int) {
        if (index in sentences.indices) {
            val wasPlaying = _playbackStatus.value == PlaybackStatus.PLAYING
            tts?.stop()
            _currentSentenceIndex.value = index
            if (wasPlaying) {
                speakCurrentSentence()
            }
        }
    }

    fun setSpeed(rate: Float) {
        _speechRate.value = rate
        applyVoiceConfig()
        if (_playbackStatus.value == PlaybackStatus.PLAYING) {
            speakCurrentSentence()
        }
    }

    fun setPitch(pitch: Float) {
        _speechPitch.value = pitch
        applyVoiceConfig()
        if (_playbackStatus.value == PlaybackStatus.PLAYING) {
            speakCurrentSentence()
        }
    }

    fun setEngineType(engine: TtsEngineType) {
        _engineType.value = engine
        when (engine) {
            TtsEngineType.KITTEN_TTS -> {
                _activeVoice.value = KittenVoiceCatalog.getDefaultVoice()
            }
            TtsEngineType.KOKORO_82M -> {
                _activeVoice.value = KokoroVoiceCatalog.getDefaultVoice()
            }
            TtsEngineType.NATIVE_OFFLINE -> {
                if (_availableNativeVoices.value.isNotEmpty()) {
                    _activeVoice.value = _availableNativeVoices.value.first()
                }
            }
        }
        applyVoiceConfig()
    }

    fun setVoice(voice: TtsVoice) {
        _activeVoice.value = voice
        // Align engine with voice if needed
        if (voice.isKitten && _engineType.value != TtsEngineType.KITTEN_TTS) {
            _engineType.value = TtsEngineType.KITTEN_TTS
        } else if (voice.isKokoro && _engineType.value != TtsEngineType.KOKORO_82M) {
            _engineType.value = TtsEngineType.KOKORO_82M
        }
        applyVoiceConfig()
        if (_playbackStatus.value == PlaybackStatus.PLAYING) {
            speakCurrentSentence()
        }
    }

    private fun applyVoiceConfig() {
        val engine = tts ?: return
        val currentVoice = _activeVoice.value
        val engineType = _engineType.value

        val pitchMultiplier = when (engineType) {
            TtsEngineType.KITTEN_TTS -> KittenVoiceCatalog.getVoicePitchModifier(currentVoice.id)
            TtsEngineType.KOKORO_82M -> KokoroVoiceCatalog.getVoicePitchModifier(currentVoice.id)
            TtsEngineType.NATIVE_OFFLINE -> 1.0f
        }

        engine.setPitch(_speechPitch.value * pitchMultiplier)
        engine.setSpeechRate(_speechRate.value)

        // Busca la voz del sistema que mejor coincide con el perfil (idioma y género)
        // para el perfil activo, o usa la voz nativa seleccionada por su identificador.
        val targetLocale = Locale.forLanguageTag(currentVoice.localeTag)
        engine.language = targetLocale

        try {
            val voices = engine.voices
            if (voices != null) {
                val matched = voices.find { v ->
                    if (engineType == TtsEngineType.KITTEN_TTS || engineType == TtsEngineType.KOKORO_82M) {
                        v.locale.language == targetLocale.language &&
                            (currentVoice.gender == "Femenino" && (v.name.contains("f", true) || v.name.contains("female", true)) ||
                             currentVoice.gender == "Masculino" && (v.name.contains("m", true) || v.name.contains("male", true)))
                    } else {
                        v.name == currentVoice.id
                    }
                } ?: voices.find { it.locale.language == targetLocale.language }

                if (matched != null) {
                    engine.voice = matched
                }
            }
        } catch (_: Exception) {
            // ignore
        }
    }

    private fun speakCurrentSentence() {
        val idx = _currentSentenceIndex.value
        if (idx in sentences.indices) {
            val sentence = sentences[idx].trim()
            if (sentence.isNotBlank()) {
                val params = Bundle()
                val utteranceId = "vvc_utterance_$idx"
                tts?.speak(sentence, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
            } else {
                // empty sentence, advance
                if (idx + 1 < sentences.size) {
                    _currentSentenceIndex.value = idx + 1
                    speakCurrentSentence()
                } else {
                    _playbackStatus.value = PlaybackStatus.COMPLETED
                }
            }
        }
    }

    /**
     * Exportación WAV honesta (Fase 1, H1): sintetiza por trozos que
     * respetan el límite del motor, espera a que cada utterance termine de
     * verdad (listener), concatena los segmentos y escribe el resultado en
     * el destino elegido por el usuario vía SAF. Éxito solo si todos los
     * segmentos completaron y el archivo final se escribió; cualquier fallo
     * o cancelación produce error, nunca un «éxito» anticipado.
     */
    fun exportToUri(
        text: String,
        destination: Uri,
        onComplete: (Result<Long>) -> Unit
    ) {
        if (!isInitialized) {
            onComplete(Result.failure(IllegalStateException("El motor TTS aún no está listo")))
            return
        }
        if (text.isBlank()) {
            onComplete(Result.failure(IllegalArgumentException("No hay texto para exportar")))
            return
        }
        if (_exportProgress.value != null) {
            onComplete(Result.failure(IllegalStateException("Ya hay una exportación en curso")))
            return
        }
        exportCancelled = false
        _exportProgress.value = 0f
        stop()
        scope.launch(Dispatchers.IO) {
            val result = runCatching { exportInternal(text, destination) }
            _exportProgress.value = null
            scope.launch(Dispatchers.Main) { onComplete(result) }
        }
    }

    fun cancelExport() {
        exportCancelled = true
        tts?.stop()
        // Desbloquea la utterance en espera como fallo/cancelación.
        val pending = exportCallbacks.values.toList()
        exportCallbacks.clear()
        pending.forEach { it(false) }
    }

    private suspend fun exportInternal(text: String, destination: Uri): Long {
        val engine = tts ?: throw IllegalStateException("Motor TTS no disponible")
        val maxLength = TextToSpeech.getMaxSpeechInputLength().takeIf { it > 0 } ?: 4000
        val chunks = WavExportPlanner.planChunks(text, maxLength)
        if (chunks.isEmpty()) throw IllegalArgumentException("No hay texto para exportar")

        val segmentDir = File(context.cacheDir, "vvc_audio_exports").apply { mkdirs() }
        val segmentFiles = mutableListOf<File>()
        try {
            for ((index, chunk) in chunks.withIndex()) {
                if (exportCancelled) throw IllegalStateException("Exportación cancelada")
                _exportProgress.value = index.toFloat() / chunks.size
                val segment = File(segmentDir, "segment_${System.currentTimeMillis()}_$index.wav")
                segmentFiles.add(segment)
                val utteranceId = "vvc_export_${System.currentTimeMillis()}_$index"
                val ok = synthesizeSegment(engine, chunk, segment, utteranceId)
                if (exportCancelled) throw IllegalStateException("Exportación cancelada")
                if (!ok || !segment.exists() || segment.length() == 0L) {
                    throw IllegalStateException(
                        "El motor TTS no pudo sintetizar el segmento ${index + 1} de ${chunks.size} " +
                            "(¿soporta síntesis a archivo?)"
                    )
                }
            }
            _exportProgress.value = 1f
            val wav = WavConcatenator.concatenate(segmentFiles.map { it.readBytes() })
            val written = context.contentResolver.openOutputStream(destination, "wt")
                ?.use { stream -> stream.write(wav); wav.size.toLong() }
                ?: throw IllegalStateException("No se pudo abrir el destino elegido")
            return written
        } finally {
            segmentFiles.forEach { runCatching { it.delete() } }
        }
    }

    private suspend fun synthesizeSegment(
        engine: TextToSpeech,
        chunk: String,
        segment: File,
        utteranceId: String
    ): Boolean {
        val completed = withTimeoutOrNull(EXPORT_UTTERANCE_TIMEOUT_MS) {
            suspendCancellableCoroutine<Boolean> { continuation ->
                exportCallbacks[utteranceId] = { success ->
                    if (continuation.isActive) continuation.resume(success)
                }
                continuation.invokeOnCancellation { exportCallbacks.remove(utteranceId) }
                val status = engine.synthesizeToFile(chunk, Bundle(), segment, utteranceId)
                if (status != TextToSpeech.SUCCESS) {
                    exportCallbacks.remove(utteranceId)
                    if (continuation.isActive) continuation.resume(false)
                }
            }
        }
        if (completed == null) exportCallbacks.remove(utteranceId)
        return completed == true
    }

    private companion object {
        const val EXPORT_UTTERANCE_TIMEOUT_MS = 180_000L
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
