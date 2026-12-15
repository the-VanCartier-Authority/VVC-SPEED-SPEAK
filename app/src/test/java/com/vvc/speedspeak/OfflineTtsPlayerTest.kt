package com.vvc.speedspeak

import android.content.Context
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.test.core.app.ApplicationProvider
import com.vvc.speedspeak.model.PlaybackStatus
import com.vvc.speedspeak.tts.OfflineTtsPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OfflineTtsPlayerTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val mexico = Locale.forLanguageTag("es-MX")

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun networkVoiceIsNeverSelected() {
        ShadowTextToSpeech.addVoice(Voice("remote", mexico, 400, 200, true, emptySet()))
        val (player, engine) = playerAndEngine()
        player.setSentences(listOf("Prueba sin red."))
        player.play()

        assertNull(engine.currentVoice)
        assertEquals(emptyList<String>(), engine.spokenTextList)
        assertEquals(PlaybackStatus.ERROR, player.playbackStatus.value)
        player.shutdown()
    }

    @Test
    fun stoppedUtteranceDoesNotAdvanceNewDocument() {
        ShadowTextToSpeech.addVoice(Voice("local", mexico, 400, 200, false, emptySet()))
        val (player, engine) = playerAndEngine()
        player.setSentences(listOf("Texto anterior."))
        player.play()
        player.setSentences(listOf("Texto nuevo.", "Segunda frase."))
        engine.utteranceProgressListener.onDone("vvc_read_1")
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("local", engine.currentVoice.name)
        assertEquals(0, player.currentSentenceIndex.value)
        assertEquals(PlaybackStatus.IDLE, player.playbackStatus.value)
        assertEquals(listOf("Texto anterior."), engine.spokenTextList)
        player.shutdown()
    }

    @Test
    fun exportWaitsForSynthesisCallback() {
        ShadowTextToSpeech.addVoice(Voice("local", mexico, 400, 200, false, emptySet()))
        val (player, engine) = playerAndEngine()
        var exported: java.io.File? = null
        player.exportToFile("Prueba de exportación.") { exported = it }

        assertNull(exported)
        engine.utteranceProgressListener.onDone("vvc_export_1")
        shadowOf(Looper.getMainLooper()).idle()
        assertNotNull(exported)
        exported?.delete()
        player.shutdown()
    }

    private fun playerAndEngine(): Pair<OfflineTtsPlayer, ShadowTextToSpeech> {
        val player = OfflineTtsPlayer(ApplicationProvider.getApplicationContext<Context>(), scope)
        val engine = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance())
        player.onInit(TextToSpeech.SUCCESS)
        shadowOf(Looper.getMainLooper()).idle()
        return player to engine
    }
}
