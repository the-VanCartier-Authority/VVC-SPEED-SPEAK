package com.vvc.speedspeak

import com.vvc.speedspeak.model.TtsEngineType
import com.vvc.speedspeak.tts.KittenVoiceCatalog
import com.vvc.speedspeak.tts.KokoroVoiceCatalog
import com.vvc.speedspeak.util.DocumentExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class VvcSpeedSpeakUnitTest {
    @Test
    fun testKittenVoiceCatalog() {
        val defaultVoice = KittenVoiceCatalog.getDefaultVoice()
        assertNotNull(defaultVoice)
        assertEquals("kitten_es_valentina", defaultVoice.id)
        assertTrue(defaultVoice.isKitten)
        assertTrue(KittenVoiceCatalog.kittenVoices.size >= 4)

        val mateoVoice = KittenVoiceCatalog.getVoiceById("kitten_es_mateo")
        assertNotNull(mateoVoice)
        assertEquals("Mateo", mateoVoice?.name)
    }

    @Test
    fun testKokoroFallbackVoiceCatalog() {
        val defaultVoice = KokoroVoiceCatalog.getDefaultVoice()
        assertNotNull(defaultVoice)
        assertEquals("es_m_diego", defaultVoice.id)
        assertTrue(defaultVoice.isKokoro)
        assertTrue(KokoroVoiceCatalog.kokoroVoices.size >= 5)

        val sofiaVoice = KokoroVoiceCatalog.getVoiceById("es_f_sofia")
        assertNotNull(sofiaVoice)
        assertEquals("Sofía", sofiaVoice?.name)
    }

    @Test
    fun testEngineTypesOrder() {
        // La familia Kitten es la principal (primera entrada)
        assertEquals(TtsEngineType.KITTEN_TTS, TtsEngineType.values()[0])
        // La familia Kokoro es la alternativa (segunda entrada)
        assertEquals(TtsEngineType.KOKORO_82M, TtsEngineType.values()[1])
        // Todas las familias se presentan al usuario como "Voz del sistema"
        assertTrue(TtsEngineType.entries.all { it.badge.startsWith("SISTEMA") })
    }

    @Test
    fun pdfMetadataIsNotTreatedAsDocumentText() {
        val pdf = "%PDF-1.4\n1 0 obj\n<< /Author (Texto de metadatos) >>\nendobj\n%%EOF"
        assertThrows(DocumentExtractor.DocumentReadException::class.java) {
            DocumentExtractor.extractPdfText(pdf.byteInputStream())
        }
    }

    @Test
    fun simplePdfTextStreamRemainsReadable() {
        val pdf = "%PDF-1.4\n<<>>\nstream\nBT (Hola Mexico.) Tj ET\nendstream\n%%EOF"
        assertEquals("Hola Mexico.", DocumentExtractor.extractPdfText(pdf.byteInputStream()))
    }

    @Test
    fun testDocumentExtractorSentenceParsing() {
        val sampleText = "Primera frase de prueba. Segunda frase con entonación natural. ¿Tercera frase interrogativa?"
        val doc = DocumentExtractor.buildExtractedDocument("test.txt", "TXT", sampleText)

        assertEquals("test.txt", doc.fileName)
        assertEquals("TXT", doc.fileType)
        assertEquals(3, doc.sentences.size)
        assertTrue(doc.wordCount > 5)
        assertTrue(doc.estimatedDurationMinutes > 0)
    }
}
