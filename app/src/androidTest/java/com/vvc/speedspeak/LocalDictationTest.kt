package com.vvc.speedspeak

import android.Manifest
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.vvc.speedspeak.asr.FRAME_SAMPLES
import com.vvc.speedspeak.asr.LocalTranscriber
import com.vvc.speedspeak.asr.MicrophoneSession
import com.vvc.speedspeak.asr.ParakeetModel
import com.vvc.speedspeak.asr.Transcript
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class LocalDictationTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Before
    fun waitForBundledModel() {
        if (BuildConfig.BUNDLED_MODEL) {
            rule.waitUntil(90_000) {
                rule.onAllNodes(hasText("Iniciar dictado") and isEnabled())
                    .fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    @Test
    fun dictationAndReaderAreReachableWithoutModel() {
        assumeTrue(!BuildConfig.BUNDLED_MODEL)
        rule.onNodeWithText("Instalar modelo local").assertIsDisplayed()
        rule.onNodeWithText("Lector").performClick()
        rule.onNodeWithText("Dictado").performClick()
        rule.onNodeWithText("Iniciar dictado").assertExists()
    }

    @Test
    fun bundledPilotStartsAndStopsDictationFromTheScreen() {
        assumeTrue(BuildConfig.BUNDLED_MODEL)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.RECORD_AUDIO)
        rule.onNodeWithText("Instalar modelo local").assertDoesNotExist()
        rule.onNodeWithText("Iniciar dictado").performScrollTo().performClick()
        rule.waitUntil(90_000) {
            rule.onAllNodes(hasText("Micrófono activo. Puedes hablar.")).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("Detener dictado").performClick()
        rule.waitUntil(30_000) {
            rule.onAllNodes(hasText("Iniciar dictado") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun copiesTheEditedTextWithoutChangingNumbersOrAccents() {
        val sample = "María pagó 250 pesos."
        rule.onNode(hasSetTextAction()).performTextInput(sample)
        rule.onNodeWithText("Copiar texto").performScrollTo().performClick()
        rule.onNodeWithText("Texto copiado").assertIsDisplayed()
        rule.runOnIdle {
            val clipboard = rule.activity.getSystemService(ClipboardManager::class.java)
            val clip = clipboard.primaryClip
            assertEquals(sample, clip?.getItemAt(0)?.text?.toString())
            assertTrue(clip?.description?.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true)
        }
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

    @Test(timeout = 150_000)
    fun transcribesLatinAmericanSpanishOnAndroidCpu() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        assumeTrue(InstrumentationRegistry.getArguments().getString("verifyAsr") == "true")
        val context = instrumentation.targetContext
        val model = if (BuildConfig.BUNDLED_MODEL) {
            ParakeetModel(context).file
        } else {
            File(context.cacheDir, ParakeetModel.FILE_NAME)
        }
        try {
            if (!BuildConfig.BUNDLED_MODEL) {
                ParcelFileDescriptor.AutoCloseInputStream(
                    instrumentation.uiAutomation.executeShellCommand("cat /data/local/tmp/vvc-parakeet.litertlm")
                ).use { input -> model.outputStream().use { input.copyTo(it) } }
            }
            assertEquals(ParakeetModel.SIZE, model.length())
            Log.i("VvcAsrInstrumentedTest", "Verified model copy size; opening LiteRT CPU")
            val transcript = Transcript("")
            var partialCount = 0
            var streamingFinalCount = 0
            var flushFinalCount = 0
            var deliveredSamples = 0
            var peak = 0f
            val digest = MessageDigest.getInstance("SHA-256")
            LocalTranscriber(context, model).use { engine ->
                engine.prewarm()
                Log.i("VvcAsrInstrumentedTest", "LiteRT ready; feeding the public FLEURS clip")
                instrumentation.context.assets.open("fleurs-es419-2001.pcm").use { audio ->
                    val buffer = ByteArray(FRAME_SAMPLES * 2)
                    val start = SystemClock.elapsedRealtime()
                    while (true) {
                        val bytes = audio.read(buffer)
                        if (bytes < 0) break
                        assertEquals(0, bytes % 2)
                        digest.update(buffer, 0, bytes)
                        val pcm = ByteBuffer.wrap(buffer).order(ByteOrder.LITTLE_ENDIAN)
                        val frame = FloatArray(bytes / 2) { pcm.short / 32768f }
                        peak = maxOf(peak, frame.maxOfOrNull { abs(it) } ?: 0f)
                        deliveredSamples += frame.size
                        val due = start + deliveredSamples * 1000L / 16000
                        SystemClock.sleep(maxOf(0L, due - SystemClock.elapsedRealtime()))
                        val segments = engine.push(frame)
                        if (deliveredSamples / 16000 != (deliveredSamples - frame.size) / 16000) {
                            Log.i("VvcAsrInstrumentedTest", "PCM samples accepted: $deliveredSamples")
                        }
                        partialCount += segments.count { !it.final && it.text.isNotBlank() }
                        streamingFinalCount += segments.count { it.final && it.text.isNotBlank() }
                        transcript.update(segments)
                    }
                }
                Log.i("VvcAsrInstrumentedTest", "PCM complete; flushing LiteRT")
                val tail = engine.finish()
                flushFinalCount += tail.count { it.final && it.text.isNotBlank() }
                transcript.update(tail, finished = true)
            }
            assertEquals(205_440, deliveredSamples)
            assertEquals(
                "e2b9e95c2670346bb4ef3e8161cd427576fc450c355109b9fb161380efdecbc7",
                digest.digest().joinToString("") { "%02x".format(it) }
            )
            assertTrue("Expected audible input, peak=$peak", peak > 0.05f)
            val counts = "partial=$partialCount streamingFinal=$streamingFinalCount flushFinal=$flushFinalCount"
            Log.i("VvcAsrInstrumentedTest", "$counts samples=$deliveredSamples peak=$peak")
            val hasKeywords = transcript.text.contains("viajeros", ignoreCase = true) &&
                transcript.text.contains("clima", ignoreCase = true)
            assertTrue("Expected interim and final reference words. $counts keywords=$hasKeywords",
                partialCount > 0 && hasKeywords
            )
        } finally {
            if (!BuildConfig.BUNDLED_MODEL) model.delete()
        }
    }
}
