package com.vvc.speedspeak.tts

import com.vvc.speedspeak.model.TtsVoice

/**
 * Familia de perfiles "Kitten" sobre la voz del sistema Android.
 *
 * Cada perfil aplica un ajuste de tono (pitch) y una preferencia de selección
 * de voz del sistema por idioma y género. No son voces neuronales: el motor
 * KittenTTS se integrará en una fase posterior y entonces estos perfiles
 * pasarán a sintetizar con él sin cambiar su identificador.
 */
object KittenVoiceCatalog {

    val kittenVoices = listOf(
        TtsVoice(
            id = "kitten_es_valentina",
            name = "Valentina",
            localeTag = "es-MX",
            displayName = "Valentina • Voz del sistema (MX)",
            gender = "Femenino",
            accentFlag = "🇲🇽",
            isKitten = true,
            description = "Perfil cálido (+4% de tono) sobre la voz del sistema. Motor neuronal en integración."
        ),
        TtsVoice(
            id = "kitten_es_mateo",
            name = "Mateo",
            localeTag = "es-MX",
            displayName = "Mateo • Voz del sistema (MX)",
            gender = "Masculino",
            accentFlag = "🇲🇽",
            isKitten = true,
            description = "Perfil enérgico (-4% de tono), adecuado para lectura acelerada con la voz del sistema."
        ),
        TtsVoice(
            id = "kitten_es_lucas",
            name = "Lucas",
            localeTag = "es-419",
            displayName = "Lucas • Voz del sistema (LatAm)",
            gender = "Masculino",
            accentFlag = "🌎",
            isKitten = true,
            description = "Perfil grave (-12% de tono) para audiolibros y documentos extensos."
        ),
        TtsVoice(
            id = "kitten_es_camila",
            name = "Camila",
            localeTag = "es-ES",
            displayName = "Camila • Voz del sistema (ES)",
            gender = "Femenino",
            accentFlag = "🇪🇸",
            isKitten = true,
            description = "Perfil brillante (+8% de tono) con selección de voz peninsular."
        ),
        TtsVoice(
            id = "kitten_en_oliver",
            name = "Oliver",
            localeTag = "en-US",
            displayName = "Oliver • Voz del sistema (en-US)",
            gender = "Masculino",
            accentFlag = "🇺🇸",
            isKitten = true,
            description = "Perfil en inglés (EE. UU.) con tono ligeramente grave (-6%)."
        ),
        TtsVoice(
            id = "kitten_en_emma",
            name = "Emma",
            localeTag = "en-US",
            displayName = "Emma • Voz del sistema (en-US)",
            gender = "Femenino",
            accentFlag = "🇺🇸",
            isKitten = true,
            description = "Perfil en inglés (EE. UU.) con tono brillante (+6%)."
        )
    )

    fun getDefaultVoice(): TtsVoice = kittenVoices.first()

    fun getVoiceById(id: String): TtsVoice? = kittenVoices.find { it.id == id }

    fun getVoicePitchModifier(voiceId: String): Float = when (voiceId) {
        "kitten_es_valentina" -> 1.04f
        "kitten_es_mateo" -> 0.96f
        "kitten_es_lucas" -> 0.88f
        "kitten_es_camila" -> 1.08f
        "kitten_en_oliver" -> 0.94f
        "kitten_en_emma" -> 1.06f
        else -> 1.0f
    }
}
