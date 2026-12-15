package com.vvc.speedspeak.asr

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

internal class MicrophoneSession {
    private val stopped = AtomicBoolean(false)
    val stopRequested get() = stopped.get()

    fun stop() {
        stopped.set(true)
    }

    suspend fun capture(onStarted: () -> Unit, onFrame: (FloatArray) -> Unit) = coroutineScope {
        // Three seconds of PCM. Surface overload instead of silently dropping audio.
        val frames = Channel<FloatArray>(30)
        val producer = launch(Dispatchers.IO) {
            try {
                readFrames(frames, onStarted)
                frames.close()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                frames.close(e)
            } finally {
                frames.close()
            }
        }
        try {
            for (frame in frames) onFrame(frame)
        } finally {
            producer.cancel()
        }
    }

    @SuppressLint("MissingPermission") // Start is gated by the ViewModel; revocation is handled during capture.
    private suspend fun readFrames(frames: Channel<FloatArray>, onStarted: () -> Unit) {
        if (stopRequested) return
        val minimum = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        if (minimum <= 0) throw CaptureFailure("El dispositivo no acepta audio de 16 kHz.")
        val recorder = AudioRecord.Builder()
            .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
            .setAudioFormat(
                AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE).setChannelMask(AudioFormat.CHANNEL_IN_MONO).build()
            )
            .setBufferSizeInBytes(maxOf(minimum, FRAME_SAMPLES * 2 * 4))
            .build()
        try {
            if (recorder.state != AudioRecord.STATE_INITIALIZED) throw CaptureFailure("No se pudo abrir el micrófono.")
            if (stopRequested) return
            recorder.startRecording()
            if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                throw CaptureFailure("El micrófono no inició la captura.")
            }
            onStarted()
            drain(recorder, frames)
        } finally {
            if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                runCatching { recorder.stop() }
            }
            recorder.release()
        }
    }

    private suspend fun drain(recorder: AudioRecord, frames: Channel<FloatArray>) = coroutineScope {
        val buffer = ShortArray(FRAME_SAMPLES)
        var buffered = 0
        var lastReadAt = SystemClock.elapsedRealtime()
        var nextSilenceCheck = lastReadAt + 350
        while (isActive && !stopRequested) {
            val count = recorder.read(buffer, buffered, buffer.size - buffered, AudioRecord.READ_NON_BLOCKING)
            val now = SystemClock.elapsedRealtime()
            if (count < 0) throw CaptureFailure("Android interrumpió la captura de audio.")
            if (now >= nextSilenceCheck) {
                if (Build.VERSION.SDK_INT >= 29 && recorder.activeRecordingConfiguration?.isClientSilenced == true) {
                    throw CaptureFailure("Android silenció el micrófono. Puedes continuar el dictado cuando vuelva a estar disponible.")
                }
                nextSilenceCheck = now + 350
            }
            if (count == 0) {
                if (now - lastReadAt >= 5_000) throw CaptureFailure("El micrófono dejó de entregar audio.")
                delay(10)
                continue
            }
            lastReadAt = now
            buffered += count
            if (buffered == buffer.size) {
                enqueue(frames, buffer, buffered)
                buffered = 0
            }
        }
        if (isActive && stopRequested) {
            // Collect the available tail without waiting for more speech after Stop.
            val available = recorder.read(buffer, buffered, buffer.size - buffered, AudioRecord.READ_NON_BLOCKING)
            if (available > 0) buffered += available
            if (buffered > 0) enqueue(frames, buffer, buffered)
        }
    }

    private fun enqueue(frames: Channel<FloatArray>, buffer: ShortArray, count: Int) {
        if (frames.trySend(FloatArray(count) { buffer[it] / 32768f }).isFailure) {
            throw CaptureFailure("El motor no pudo seguir el ritmo del micrófono. Se conservó el texto reconocido.")
        }
    }

    class CaptureFailure(message: String) : IllegalStateException(message)
}
