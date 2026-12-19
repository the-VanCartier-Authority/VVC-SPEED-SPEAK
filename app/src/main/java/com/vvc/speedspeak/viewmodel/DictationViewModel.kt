package com.vvc.speedspeak.viewmodel

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vvc.speedspeak.BuildConfig
import com.vvc.speedspeak.asr.LocalTranscriber
import com.vvc.speedspeak.asr.MicrophoneSession
import com.vvc.speedspeak.asr.ParakeetModel
import com.vvc.speedspeak.asr.Transcript
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

enum class DictationStatus { READY, IMPORTING, PREPARING, LISTENING, FINISHING }

data class DictationState(
    val modelInstalled: Boolean,
    val status: DictationStatus = DictationStatus.READY,
    val text: String = "",
    val partial: String = "",
    val message: String? = null
)

class DictationViewModel(private val application: Application) : AndroidViewModel(application) {
    private val model = ParakeetModel(application)
    private val engineThread = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private var session: MicrophoneSession? = null
    private var sessionJob: Job? = null
    private val _state = MutableStateFlow(DictationState(modelInstalled = model.installed))
    val state = _state.asStateFlow()

    init {
        if (BuildConfig.BUNDLED_MODEL && !model.installed) prepareBundledModel()
    }

    fun prepareBundledModel() {
        if (BuildConfig.BUNDLED_MODEL && !model.installed) installModel(uri = null)
    }

    fun importModel(uri: Uri) {
        installModel(uri)
    }

    private fun installModel(uri: Uri?) {
        if (_state.value.status != DictationStatus.READY) return
        _state.update { it.copy(status = DictationStatus.IMPORTING, message = null) }
        viewModelScope.launch {
            val message = try {
                withContext(Dispatchers.IO) {
                    if (uri == null) model.installBundled() else model.install(uri)
                }
                "Modelo listo para dictar."
            } catch (e: CancellationException) {
                throw e
            } catch (_: ParakeetModel.InvalidModel) {
                if (uri == null) {
                    "El modelo incluido en esta compilación está dañado."
                } else {
                    "El archivo no coincide con el modelo Parakeet INT8 requerido."
                }
            } catch (_: Exception) {
                if (uri == null) {
                    "No se pudo preparar el dictado. Se requieren 615 MB libres para preparar el modelo."
                } else {
                    "No se pudo instalar el modelo. Revisa el archivo y el espacio disponible."
                }
            }
            _state.update { it.copy(status = DictationStatus.READY, modelInstalled = model.installed, message = message) }
        }
    }

    fun permissionDenied() {
        _state.update { it.copy(message = "Activa el permiso de micrófono para iniciar el dictado.") }
    }

    fun start() {
        val current = _state.value
        if (current.status != DictationStatus.READY || !current.modelInstalled) return
        if (ContextCompat.checkSelfPermission(application, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            permissionDenied()
            return
        }
        val capture = MicrophoneSession()
        session = capture
        _state.update { it.copy(status = DictationStatus.PREPARING, message = null) }
        sessionJob = viewModelScope.launch {
            val transcript = Transcript(current.text)
            var failure: String? = null
            try {
                withContext(engineThread) {
                    if (capture.stopRequested) return@withContext
                    LocalTranscriber(application, model.file).use { engine ->
                        engine.prewarm()
                        if (capture.stopRequested) return@use
                        try {
                            capture.capture(onStarted = {
                                _state.update { state ->
                                    if (state.status == DictationStatus.PREPARING) {
                                        state.copy(status = DictationStatus.LISTENING)
                                    } else state
                                }
                            }) { frame ->
                                transcript.update(engine.push(frame))
                                publish(transcript)
                            }
                        } catch (e: MicrophoneSession.CaptureFailure) {
                            failure = e.message
                        } catch (_: SecurityException) {
                            failure = "Android retiró el acceso al micrófono."
                        }
                        _state.update { it.copy(status = DictationStatus.FINISHING) }
                        transcript.update(engine.finish(), finished = true)
                        publish(transcript)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: LinkageError) {
                failure = "El motor LiteRT no está disponible para este dispositivo."
            } catch (_: Exception) {
                failure = "Falló el motor local o la captura. Puedes volver a intentar."
            } finally {
                session = null
                _state.update { it.copy(status = DictationStatus.READY, partial = "", message = failure) }
            }
        }
    }

    private fun publish(transcript: Transcript) {
        _state.update { it.copy(text = transcript.text, partial = transcript.partial) }
    }

    fun stop() {
        val active = session ?: return
        _state.update { it.copy(status = DictationStatus.FINISHING) }
        active.stop()
    }

    fun edit(text: String) {
        if (_state.value.status == DictationStatus.READY) {
            _state.update { it.copy(text = text) }
        }
    }

    override fun onCleared() {
        session?.stop()
        sessionJob?.invokeOnCompletion { engineThread.close() } ?: engineThread.close()
        super.onCleared()
    }
}
