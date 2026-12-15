package com.vvc.speedspeak

import com.vvc.speedspeak.asr.SpeechSegment
import com.vvc.speedspeak.asr.Transcript
import org.junit.Assert.assertEquals
import org.junit.Test

class TranscriptTest {
    @Test
    fun replacesInterimTextWithoutAppendingIt() {
        val transcript = Transcript("Primera nota.")
        transcript.update(listOf(SpeechSegment("Mañana habrá", false, 0, 700)))
        assertEquals("Mañana habrá", transcript.partial)
        transcript.update(listOf(SpeechSegment("Mañana habrá reunión.", true, 0, 1500)))
        assertEquals("Primera nota. Mañana habrá reunión.", transcript.text)
        assertEquals("", transcript.partial)
    }

    @Test
    fun finalClearsEarlierHypothesisAndPreservesExistingParagraph() {
        val transcript = Transcript("Primera nota.\n\n")
        transcript.update(listOf(
            SpeechSegment("El martes", false, 0, 450),
            SpeechSegment("El miércoles.", true, 0, 900)
        ))
        assertEquals("Primera nota.\n\nEl miércoles.", transcript.text)
        assertEquals("", transcript.partial)
    }

    @Test
    fun suppressesRepeatedEventButKeepsIntendedRepetition() {
        val transcript = Transcript("")
        val first = SpeechSegment("No,", true, 100, 400)
        val second = SpeechSegment("no,", true, 500, 800)
        transcript.update(listOf(first))
        transcript.update(listOf(first, second))
        transcript.update(emptyList(), finished = true)
        assertEquals("No, no,", transcript.text)
        assertEquals("", transcript.partial)
    }
}
