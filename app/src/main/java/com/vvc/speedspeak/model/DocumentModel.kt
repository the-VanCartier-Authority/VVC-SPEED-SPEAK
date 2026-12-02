package com.vvc.speedspeak.model

/**
 * Familias de perfiles de voz disponibles.
 *
 * Todas se apoyan en el motor TTS del sistema Android (100% offline): cada
 * familia agrupa perfiles que ajustan tono y selección de voz. Los motores
 * neuronales (KittenTTS / Kokoro-82M) se integrarán en una fase posterior;
 * hasta entonces, el nombrado hacia el usuario es honesto: "Voz del sistema".
 */
enum class TtsEngineType(val label: String, val badge: String, val description: String) {
    KITTEN_TTS(
        label = "Voz del sistema (perfiles Kitten)",
        badge = "SISTEMA • KITTEN",
        description = "Perfiles preajustados sobre el motor TTS de Android, 100% offline. El motor neuronal KittenTTS se integrará en una fase posterior."
    ),
    KOKORO_82M(
        label = "Voz del sistema (perfiles Kokoro)",
        badge = "SISTEMA • KOKORO",
        description = "Perfiles alternativos del motor TTS de Android, 100% offline. El motor neuronal Kokoro-82M se integrará en una fase posterior."
    ),
    NATIVE_OFFLINE(
        label = "Voz del sistema (instaladas)",
        badge = "SISTEMA • INSTALADAS",
        description = "Todas las voces TTS instaladas en el dispositivo, 100% offline, para cada idioma disponible."
    )
}

data class TtsVoice(
    val id: String,
    val name: String,
    val localeTag: String,
    val displayName: String,
    val gender: String,
    val accentFlag: String,
    val isKokoro: Boolean = false,
    val isKitten: Boolean = false,
    val description: String = ""
)

data class ExtractedDocument(
    val fileName: String,
    val fileType: String,
    val fullText: String,
    val wordCount: Int,
    val charCount: Int,
    val paragraphs: List<String>,
    val sentences: List<String>,
    val estimatedDurationMinutes: Double
) {
    companion object {
        fun empty(): ExtractedDocument = ExtractedDocument(
            fileName = "",
            fileType = "",
            fullText = "",
            wordCount = 0,
            charCount = 0,
            paragraphs = emptyList(),
            sentences = emptyList(),
            estimatedDurationMinutes = 0.0
        )
    }
}

enum class PlaybackStatus {
    IDLE,
    PLAYING,
    PAUSED,
    COMPLETED,
    ERROR
}
