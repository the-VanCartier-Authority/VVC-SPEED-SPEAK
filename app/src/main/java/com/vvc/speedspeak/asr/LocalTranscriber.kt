package com.vvc.speedspeak.asr

import android.content.Context
import com.google.mediapipe.tasks.audio.audiotranscriber.AudioTranscriber
import com.google.mediapipe.tasks.audio.audiotranscriber.AudioTranscriberResult
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import java.io.File

internal const val SAMPLE_RATE = 16_000
internal const val FRAME_SAMPLES = 1_600

internal class LocalTranscriber(context: Context, model: File) : AutoCloseable {
    private val baseOptions = BaseOptions.builder()
        .setDelegate(Delegate.CPU)
        .setModelAssetPath(model.absolutePath)
        .build()

    private val cache = File(context.cacheDir, "asr-runtime").apply { mkdirs() }

    private val engine = AudioTranscriber.createFromOptions(
        context,
        AudioTranscriber.AudioTranscriberOptions.builder()
            .setBaseOptions(baseOptions)
            .setSampleRateHz(SAMPLE_RATE)
            .setEnableInterimResults(true)
            .setModelArchitecture(AudioTranscriber.ModelArchitecture.OMNI)
            .setCacheDir(cache.absolutePath)
            .build()
    )

    fun prewarm() {
        engine.prewarm()
        // Initialize and reset the streaming path before opening the microphone.
        engine.transcribe(FloatArray(FRAME_SAMPLES), false)
        engine.finishStream()
        engine.prewarm()
    }

    fun push(pcm: FloatArray): List<SpeechSegment> = engine.transcribe(pcm, false).toSpeechSegments()

    fun finish(): List<SpeechSegment> = engine.finishStream().toSpeechSegments()

    override fun close() = engine.close()

    private fun AudioTranscriberResult.toSpeechSegments() = segments().map { segment ->
        SpeechSegment(segment.transcript(), segment.isFinal, segment.fromTimestampMs(), segment.toTimestampMs())
    }
}

internal data class SpeechSegment(val text: String, val final: Boolean, val startMs: Long, val endMs: Long)

internal class Transcript(initialText: String) {
    var text: String = initialText
        private set
    var partial: String = ""
        private set
    private val recent = ArrayDeque<SpeechSegment>()

    fun update(segments: List<SpeechSegment>, finished: Boolean = false) {
        val additions = mutableListOf<String>()
        val interim = mutableListOf<String>()
        var receivedFinal = false
        for (segment in segments) {
            val spoken = segment.text.trim()
            if (spoken.isEmpty()) continue
            if (segment.final) {
                receivedFinal = true
                if (segment.endMs > segment.startMs && segment in recent) continue
                additions.add(spoken)
                if (recent.size == 24) recent.removeFirst()
                recent.addLast(segment)
            } else {
                interim.add(spoken)
            }
        }
        if (additions.isNotEmpty()) {
            text = (listOf(text.trimEnd()) + additions).filter(String::isNotEmpty).joinToString(" ")
        }
        if (finished || receivedFinal || interim.isNotEmpty()) {
            partial = if (finished) "" else interim.joinToString(" ")
        }
    }
}
