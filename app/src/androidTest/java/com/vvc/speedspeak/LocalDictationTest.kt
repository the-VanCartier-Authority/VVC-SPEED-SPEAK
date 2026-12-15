package com.vvc.speedspeak

import android.Manifest
import android.content.pm.PackageManager
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.vvc.speedspeak.asr.FRAME_SAMPLES
import com.vvc.speedspeak.asr.LocalTranscriber
import com.vvc.speedspeak.asr.MicrophoneSession
import com.vvc.speedspeak.asr.ParakeetModel
import com.vvc.speedspeak.asr.Transcript
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(AndroidJUnit4::class)
class LocalDictationTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun dictationAndReaderAreReachableWithoutModel() {
        rule.onNodeWithText("Instalar modelo local").assertIsDisplayed()
        rule.onNodeWithText("Lector").performClick()
        rule.onNodeWithText("Dictado").performClick()
        rule.onNodeWithText("Iniciar dictado").assertExists()
    }

    @Test
    fun applicationDeclaresMicrophoneWithoutInternet() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val manager = context.packageManager
        assertEquals(
            PackageManager.PERMISSION_DENIED,
            manager.checkPermission(Manifest.permission.INTERNET, context.packageName)
        )
        @Suppress("DEPRECATION")
        val permissions = manager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty()
        assertTrue(Manifest.permission.RECORD_AUDIO in permissions)
    }

    @Test
    fun microphoneProducesFramesAndStops() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.RECORD_AUDIO)
        val session = MicrophoneSession()
        var started = false
        var samples = 0
        withTimeout(10_000) {
            session.capture(onStarted = { started = true }) { frame ->
                assertTrue(frame.size in 1..FRAME_SAMPLES)
                samples += frame.size
                if (samples >= FRAME_SAMPLES * 3) session.stop()
            }
        }
        assertTrue(started)
        assertTrue(samples >= FRAME_SAMPLES * 3)
    }

    @Test
    fun transcribesLatinAmericanSpanishOnAndroidCpu() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        assumeTrue(InstrumentationRegistry.getArguments().getString("verifyAsr") == "true")
        val context = instrumentation.targetContext
        val model = File(context.cacheDir, "instrumentation-parakeet.litertlm")
        try {
            ParcelFileDescriptor.AutoCloseInputStream(
                instrumentation.uiAutomation.executeShellCommand("cat /data/local/tmp/vvc-parakeet.litertlm")
            ).use { input -> model.outputStream().use { input.copyTo(it) } }
            assertEquals(ParakeetModel.SIZE, model.length())
            val transcript = Transcript("")
            var partialCount = 0
            var streamingFinalCount = 0
            var flushFinalCount = 0
            LocalTranscriber(context, model).use { engine ->
                engine.prewarm()
                instrumentation.context.assets.open("fleurs-es419-2001.pcm").use { audio ->
                    val buffer = ByteArray(FRAME_SAMPLES * 2)
                    while (true) {
                        val bytes = audio.read(buffer)
                        if (bytes < 0) break
                        assertEquals(0, bytes % 2)
                        val pcm = ByteBuffer.wrap(buffer).order(ByteOrder.LITTLE_ENDIAN)
                        val segments = engine.push(FloatArray(bytes / 2) { pcm.short / 32768f })
                        partialCount += segments.count { !it.final && it.text.isNotBlank() }
                        streamingFinalCount += segments.count { it.final && it.text.isNotBlank() }
                        transcript.update(segments)
                    }
                }
                val tail = engine.finish()
                flushFinalCount += tail.count { it.final && it.text.isNotBlank() }
                transcript.update(tail, finished = true)
            }
            val counts = "partial=$partialCount streamingFinal=$streamingFinalCount flushFinal=$flushFinalCount"
            val hasKeywords = transcript.text.contains("viajeros", ignoreCase = true) &&
                transcript.text.contains("clima", ignoreCase = true)
            assertTrue("Expected interim and final reference words. $counts keywords=$hasKeywords",
                partialCount > 0 && hasKeywords
            )
        } finally {
            model.delete()
        }
    }
}
