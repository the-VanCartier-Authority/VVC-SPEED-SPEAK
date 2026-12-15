package com.vvc.speedspeak.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vvc.speedspeak.model.ExtractedDocument
import com.vvc.speedspeak.model.PlaybackStatus
import com.vvc.speedspeak.model.TtsEngineType
import com.vvc.speedspeak.model.TtsVoice
import com.vvc.speedspeak.tts.KittenVoiceCatalog
import com.vvc.speedspeak.tts.KokoroVoiceCatalog
import com.vvc.speedspeak.tts.OfflineTtsPlayer
import com.vvc.speedspeak.util.DocumentExtractor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class VvcSpeedSpeakViewModel(application: Application) : AndroidViewModel(application) {

    private val player = OfflineTtsPlayer(application, viewModelScope)

    val playbackStatus: StateFlow<PlaybackStatus> = player.playbackStatus
    val currentSentenceIndex: StateFlow<Int> = player.currentSentenceIndex
    val totalSentences: StateFlow<Int> = player.totalSentences
    val speechRate: StateFlow<Float> = player.speechRate
    val speechPitch: StateFlow<Float> = player.speechPitch
    val engineType: StateFlow<TtsEngineType> = player.engineType
    val activeVoice: StateFlow<TtsVoice> = player.activeVoice
    val availableNativeVoices: StateFlow<List<TtsVoice>> = player.availableNativeVoices
    val availableKittenVoices: List<TtsVoice> = KittenVoiceCatalog.kittenVoices
    val availableKokoroVoices: List<TtsVoice> = KokoroVoiceCatalog.kokoroVoices
    val fallbackTriggered: StateFlow<String?> = player.fallbackTriggered

    private val _document = MutableStateFlow(ExtractedDocument.empty())
    val document: StateFlow<ExtractedDocument> = _document.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _exportMessage = MutableStateFlow<String?>(null)
    val exportMessage: StateFlow<String?> = _exportMessage.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private var importJob: Job? = null

    init {
        // Load default sample document
        val defaultSample = DocumentExtractor.sampleDocuments.first()
        loadSample(defaultSample.first, defaultSample.second)
    }

    private fun cancelImport() {
        importJob?.cancel()
        _isLoading.value = false
    }

    fun loadUri(uri: Uri) {
        cancelImport()
        importJob = viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            try {
                val doc = DocumentExtractor.extractFromUri(getApplication(), uri)
                _document.value = doc
                player.setSentences(doc.sentences)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _errorMessage.value = (e as? DocumentExtractor.DocumentReadException)?.message
                    ?: "No se pudo leer el archivo seleccionado."
            }
            _isLoading.value = false
        }
    }

    fun loadSample(title: String, content: String) {
        cancelImport()
        val doc = DocumentExtractor.buildExtractedDocument(title, "TEXTO DEMO", content)
        _document.value = doc
        player.setSentences(doc.sentences)
    }

    fun updateManualText(text: String) {
        cancelImport()
        val doc = DocumentExtractor.buildExtractedDocument("Texto Editado", "MANUAL", text)
        _document.value = doc
        player.setSentences(doc.sentences)
    }

    fun clearDocument() {
        cancelImport()
        player.stop()
        _document.value = ExtractedDocument.empty()
        player.setSentences(emptyList())
    }

    fun play() {
        if (_document.value.sentences.isEmpty()) return
        if (playbackStatus.value == PlaybackStatus.PAUSED) {
            player.resume()
        } else {
            player.play()
        }
    }

    fun pause() {
        player.pause()
    }

    fun stop() {
        player.stop()
    }

    fun skipPrevious() {
        player.skipPrevious()
    }

    fun skipNext() {
        player.skipNext()
    }

    fun seekToSentence(index: Int) {
        player.seekToSentence(index)
    }

    fun setSpeed(rate: Float) {
        player.setSpeed(rate)
    }

    fun setPitch(pitch: Float) {
        player.setPitch(pitch)
    }

    fun setEngineType(type: TtsEngineType) {
        player.setEngineType(type)
    }

    fun setVoice(voice: TtsVoice) {
        player.setVoice(voice)
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun dismissExportMessage() {
        _exportMessage.value = null
    }

    fun dismissErrorMessage() {
        _errorMessage.value = null
    }

    fun dismissFallbackNotice() {
        player.dismissFallbackNotice()
    }

    fun exportCurrentSpeechToAudio(destination: Uri) {
        val text = _document.value.fullText
        _exportMessage.value = "Generando archivo de audio local (WAV)…"
        player.exportToFile(text) { file ->
            if (file == null) {
                _exportMessage.value = "La voz local no pudo generar el WAV. Prueba con un texto más corto."
                return@exportToFile
            }
            viewModelScope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val output = getApplication<Application>().contentResolver.openOutputStream(destination, "wt")
                            ?: error("No se pudo abrir el destino")
                        output.use { stream -> file.inputStream().use { it.copyTo(stream) } }
                    }
                    _exportMessage.value = "Audio WAV guardado."
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    _exportMessage.value = "No se pudo guardar el WAV en el destino seleccionado."
                } finally {
                    file.delete()
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        player.shutdown()
    }
}
