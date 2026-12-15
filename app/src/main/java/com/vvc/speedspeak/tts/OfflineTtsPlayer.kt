package com.vvc.speedspeak.tts

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.vvc.speedspeak.model.PlaybackStatus
import com.vvc.speedspeak.model.TtsEngineType
import com.vvc.speedspeak.model.TtsVoice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

class OfflineTtsPlayer(
    private val context: Context,
    private val scope: CoroutineScope
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var localVoiceReady = false
    private var nextUtteranceId = 0L
    private var currentUtterance: String? = null
    private var pendingExport: AudioExport? = null

    private data class AudioExport(val id: String, val file: File, val complete: (File?) -> Unit)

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

    private var sentences: List<String> = emptyList()

    init {
        tts = TextToSpeech(context.applicationContext, this)
    }

    override fun onInit(status: Int) {
        scope.launch(Dispatchers.Main) {
            if (tts == null) return@launch
            if (status == TextToSpeech.SUCCESS) {
                isInitialized = true
                setupProgressListener()
                loadAvailableVoices()
                applyVoiceConfig()
            } else {
                showPlaybackError("No se pudo iniciar la voz del sistema.")
            }
        }
    }

    private fun setupProgressListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) {
                scope.launch(Dispatchers.Main) {
                    if (finishExport(utteranceId, succeeded = true)) return@launch
                    if (utteranceId == null || utteranceId != currentUtterance) return@launch
                    currentUtterance = null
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
                reportError(utteranceId)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                reportError(utteranceId)
            }

            private fun reportError(utteranceId: String?) {
                scope.launch(Dispatchers.Main) {
                    if (finishExport(utteranceId, succeeded = false)) return@launch
                    if (utteranceId == null || utteranceId != currentUtterance) return@launch
                    currentUtterance = null
                    handleSpeechError()
                }
            }
        })
    }

    private fun finishExport(id: String?, succeeded: Boolean): Boolean {
        val export = pendingExport ?: return false
        if (id != export.id) return false
        pendingExport = null
        val output = export.file.takeIf { succeeded && it.length() > 0 }
        if (output == null) export.file.delete()
        export.complete(output)
        return true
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
            showPlaybackError("La voz local no pudo leer esta frase.")
        }
    }

    private fun showPlaybackError(message: String) {
        _playbackStatus.value = PlaybackStatus.ERROR
        _fallbackTriggered.value = message
    }

    fun dismissFallbackNotice() {
        _fallbackTriggered.value = null
    }

    private fun loadAvailableVoices() {
        tts?.let { engine ->
            val nativeList = mutableListOf<TtsVoice>()
            try {
                val voices = localVoices(engine)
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
        if (sentences.isEmpty() || pendingExport != null) return
        if (!isInitialized || !localVoiceReady) {
            showPlaybackError("No hay una voz local disponible para este idioma. Revisa las voces instaladas de Android.")
            return
        }
        _playbackStatus.value = PlaybackStatus.PLAYING
        speakCurrentSentence()
    }

    fun pause() {
        if (_playbackStatus.value == PlaybackStatus.PLAYING) {
            stopUtterance()
            _playbackStatus.value = PlaybackStatus.PAUSED
        }
    }

    fun resume() {
        if (_playbackStatus.value == PlaybackStatus.PAUSED) {
            play()
        }
    }

    fun stop() {
        stopUtterance()
        _playbackStatus.value = PlaybackStatus.IDLE
        _currentSentenceIndex.value = 0
    }

    fun skipPrevious() {
        if (sentences.isEmpty()) return
        val wasPlaying = _playbackStatus.value == PlaybackStatus.PLAYING
        stopUtterance()
        val target = maxOf(0, _currentSentenceIndex.value - 1)
        _currentSentenceIndex.value = target
        if (wasPlaying) {
            speakCurrentSentence()
        }
    }

    fun skipNext() {
        if (sentences.isEmpty()) return
        val wasPlaying = _playbackStatus.value == PlaybackStatus.PLAYING
        stopUtterance()
        val target = minOf(sentences.size - 1, _currentSentenceIndex.value + 1)
        _currentSentenceIndex.value = target
        if (wasPlaying) {
            speakCurrentSentence()
        }
    }

    fun seekToSentence(index: Int) {
        if (index in sentences.indices) {
            val wasPlaying = _playbackStatus.value == PlaybackStatus.PLAYING
            stopUtterance()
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

    private fun localVoices(engine: TextToSpeech): List<Voice> =
        runCatching {
            engine.voices.orEmpty().filter { voice ->
                !voice.isNetworkConnectionRequired && "notInstalled" !in voice.features.orEmpty()
            }
        }.getOrDefault(emptyList())

    private fun stopUtterance() {
        currentUtterance = null
        if (pendingExport == null) tts?.stop()
    }

    private fun applyVoiceConfig() {
        localVoiceReady = false
        if (!isInitialized) return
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

        val targetLocale = Locale.forLanguageTag(currentVoice.localeTag)
        val voices = localVoices(engine)
        val selected = if (engineType == TtsEngineType.NATIVE_OFFLINE && !currentVoice.isKitten && !currentVoice.isKokoro) {
            voices.firstOrNull { it.name == currentVoice.id }
        } else {
            voices.firstOrNull { it.locale == targetLocale }
                ?: voices.firstOrNull { it.locale.language == targetLocale.language }
        }
        localVoiceReady = selected != null &&
            runCatching { engine.setVoice(selected) == TextToSpeech.SUCCESS }.getOrDefault(false)
    }

    private fun speakCurrentSentence() {
        if (!localVoiceReady) {
            stopUtterance()
            showPlaybackError("No hay una voz local disponible para este idioma.")
            return
        }
        val sentence = sentences.getOrNull(_currentSentenceIndex.value)?.trim() ?: return
        if (sentence.length > TextToSpeech.getMaxSpeechInputLength()) {
            stopUtterance()
            showPlaybackError("Esta frase supera el límite de la voz de Android.")
            return
        }
        val id = "vvc_read_${++nextUtteranceId}"
        currentUtterance = id
        if (tts?.speak(sentence, TextToSpeech.QUEUE_FLUSH, Bundle(), id) != TextToSpeech.SUCCESS) {
            currentUtterance = null
            handleSpeechError()
        }
    }

    fun exportToFile(text: String, onComplete: (File?) -> Unit) {
        if (!localVoiceReady || pendingExport != null || text.isBlank() ||
            text.length > TextToSpeech.getMaxSpeechInputLength()
        ) {
            onComplete(null)
            return
        }
        stop()
        val output = runCatching {
            File.createTempFile("vvc-speech-", ".wav", context.cacheDir)
        }.getOrNull()
        if (output == null) {
            onComplete(null)
            return
        }
        val id = "vvc_export_${++nextUtteranceId}"
        pendingExport = AudioExport(id, output, onComplete)
        if (tts?.synthesizeToFile(text, Bundle(), output, id) != TextToSpeech.SUCCESS) {
            finishExport(id, succeeded = false)
        }
    }

    fun shutdown() {
        val export = pendingExport
        pendingExport = null
        stopUtterance()
        tts?.shutdown()
        tts = null
        export?.file?.delete()
    }
}
