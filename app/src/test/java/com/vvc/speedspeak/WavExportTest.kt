package com.vvc.speedspeak

import com.vvc.speedspeak.tts.WavConcatenator
import com.vvc.speedspeak.tts.WavExportPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Fase 1 (H1): segmentación y concatenación WAV sin dispositivo. */
class WavExportTest {

    @Test
    fun planChunksRespetaLimiteDelMotor() {
        val text = (1..200).joinToString(" ") { "Esta es la oración número $it del documento." }
        val chunks = WavExportPlanner.planChunks(text, maxLength = 200)
        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.length <= 200 })
        assertTrue(chunks.none { it.isBlank() })
        // No se pierde texto: las palabras coinciden en orden.
        assertEquals(
            text.replace(Regex("\\s+"), " ").trim(),
            chunks.joinToString(" ")
        )
    }

    @Test
    fun planChunksOracionLargaSeCortaEnEspacios() {
        val longSentence = (1..500).joinToString(" ") { "palabra$it" }
        val chunks = WavExportPlanner.planChunks(longSentence, maxLength = 100)
        assertTrue(chunks.all { it.length <= 100 })
        assertEquals(longSentence, chunks.joinToString(" "))
    }

    @Test
    fun planChunksDocumentoLargo50000() {
        val text = "Frase de prueba para exportar. ".repeat(1700) // ~52.700 caracteres
        val chunks = WavExportPlanner.planChunks(text, maxLength = 4000)
        assertTrue(chunks.size >= 13)
        assertTrue(chunks.all { it.length <= 4000 })
    }

    @Test
    fun planChunksVacio() {
        assertTrue(WavExportPlanner.planChunks("   ", 100).isEmpty())
        assertEquals(listOf("Hola."), WavExportPlanner.planChunks("Hola.", 100))
    }

    private fun wavSegment(samples: ShortArray, sampleRate: Int = 22050): ByteArray {
        val dataSize = samples.size * 2
        val out = ByteArray(44 + dataSize)
        fun ascii(offset: Int, value: String) =
            value.toByteArray(Charsets.US_ASCII).copyInto(out, offset)
        fun intLe(offset: Int, value: Int) {
            out[offset] = (value and 0xFF).toByte()
            out[offset + 1] = ((value shr 8) and 0xFF).toByte()
            out[offset + 2] = ((value shr 16) and 0xFF).toByte()
            out[offset + 3] = ((value shr 24) and 0xFF).toByte()
        }
        fun shortLe(offset: Int, value: Int) {
            out[offset] = (value and 0xFF).toByte()
            out[offset + 1] = ((value shr 8) and 0xFF).toByte()
        }
        ascii(0, "RIFF"); intLe(4, 36 + dataSize); ascii(8, "WAVE")
        ascii(12, "fmt "); intLe(16, 16)
        shortLe(20, 1) // PCM
        shortLe(22, 1) // mono
        intLe(24, sampleRate)
        intLe(28, sampleRate * 2)
        shortLe(32, 2); shortLe(34, 16)
        ascii(36, "data"); intLe(40, dataSize)
        samples.forEachIndexed { i, sample -> shortLe(44 + i * 2, sample.toInt()) }
        return out
    }

    @Test
    fun concatenarSegmentosSumaAudioYActualizaCabecera() {
        val a = wavSegment(shortArrayOf(1, 2, 3))
        val b = wavSegment(shortArrayOf(4, 5))
        val joined = WavConcatenator.concatenate(listOf(a, b))
        assertEquals(44 + 10, joined.size)
        // data size en offset 40 = 10 bytes; RIFF size = 36 + 10.
        assertEquals(10, joined[40].toInt() and 0xFF)
        assertEquals(46, joined[4].toInt() and 0xFF)
        // Las muestras quedan en orden tras la cabecera.
        assertEquals(1, joined[44].toInt())
        assertEquals(4, joined[50].toInt())
    }

    @Test
    fun concatenarFormatosDistintosFalla() {
        try {
            WavConcatenator.concatenate(
                listOf(wavSegment(shortArrayOf(1), 22050), wavSegment(shortArrayOf(1), 44100))
            )
            fail("Debió lanzar WavFormatException")
        } catch (expected: WavConcatenator.WavFormatException) {
            // esperado: nunca un WAV corrupto en silencio
        }
    }

    @Test
    fun concatenarBasuraFalla() {
        try {
            WavConcatenator.concatenate(listOf(ByteArray(100)))
            fail("Debió lanzar WavFormatException")
        } catch (expected: WavConcatenator.WavFormatException) {
            // esperado
        }
    }
}
