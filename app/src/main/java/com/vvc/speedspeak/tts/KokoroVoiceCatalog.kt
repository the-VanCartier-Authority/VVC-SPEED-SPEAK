package com.vvc.speedspeak.tts

import com.vvc.speedspeak.model.TtsVoice

/**
 * Familia de perfiles "Kokoro" sobre la voz del sistema Android.
 *
 * Cada perfil aplica un ajuste de tono (pitch) y una preferencia de selección
 * de voz del sistema por idioma y género. No son voces neuronales: el motor
 * Kokoro-82M se integrará en una fase posterior y entonces estos perfiles
 * pasarán a sintetizar con él sin cambiar su identificador.
 */
object KokoroVoiceCatalog {

    val kokoroVoices = listOf(
        TtsVoice(
            id = "es_m_diego",
            name = "Diego",
            localeTag = "es-MX",
            displayName = "Diego • Voz del sistema (MX)",
            gender = "Masculino",
            accentFlag = "🇲🇽",
            isKokoro = true,
            description = "Perfil alternativo cálido (-5% de tono) para audiolibros y artículos."
        ),
        TtsVoice(
            id = "es_f_sofia",
            name = "Sofía",
            localeTag = "es-MX",
            displayName = "Sofía • Voz del sistema (MX)",
            gender = "Femenino",
            accentFlag = "🇲🇽",
            isKokoro = true,
            description = "Perfil alternativo expresivo (+8% de tono) con cadencia latina."
        ),
        TtsVoice(
            id = "es_m_carlos",
            name = "Carlos",
            localeTag = "es-ES",
            displayName = "Carlos • Voz del sistema (ES)",
            gender = "Masculino",
            accentFlag = "🇪🇸",
            isKokoro = true,
            description = "Perfil alternativo grave (-10% de tono) para documentos técnicos y noticias."
        ),
        TtsVoice(
            id = "es_f_lucia",
            name = "Lucía",
            localeTag = "es-ES",
            displayName = "Lucía • Voz del sistema (ES)",
            gender = "Femenino",
            accentFlag = "🇪🇸",
            isKokoro = true,
            description = "Perfil alternativo brillante (+12% de tono) para lectura a alta velocidad."
        ),
        TtsVoice(
            id = "es_m_mateo",
            name = "Mateo",
            localeTag = "es-419",
            displayName = "Mateo • Voz del sistema (LatAm)",
            gender = "Masculino",
            accentFlag = "🌎",
            isKokoro = true,
            description = "Perfil alternativo dinámico (+2% de tono) para ritmo veloz."
        ),
        TtsVoice(
            id = "en_f_sarah",
            name = "Sarah",
            localeTag = "en-US",
            displayName = "Sarah • Voz del sistema (en-US)",
            gender = "Femenino",
            accentFlag = "🇺🇸",
            isKokoro = true,
            description = "Perfil alternativo en inglés (EE. UU.) con tono brillante (+5%)."
        ),
        TtsVoice(
            id = "en_m_michael",
            name = "Michael",
            localeTag = "en-US",
            displayName = "Michael • Voz del sistema (en-US)",
            gender = "Masculino",
            accentFlag = "🇺🇸",
            isKokoro = true,
            description = "Perfil alternativo en inglés (EE. UU.) de tono profundo (-12%)."
        ),
        TtsVoice(
            id = "en_f_bella",
            name = "Bella",
            localeTag = "en-GB",
            displayName = "Bella • Voz del sistema (en-GB)",
            gender = "Femenino",
            accentFlag = "🇬🇧",
            isKokoro = true,
            description = "Perfil alternativo en inglés (R. U.) con tono melódico (+10%)."
        )
    )

    fun getDefaultVoice(): TtsVoice = kokoroVoices.first()

    fun getVoiceById(id: String): TtsVoice? = kokoroVoices.find { it.id == id }

    fun getVoicePitchModifier(voiceId: String): Float = when (voiceId) {
        "es_m_diego" -> 0.95f
        "es_f_sofia" -> 1.08f
        "es_m_carlos" -> 0.90f
        "es_f_lucia" -> 1.12f
        "es_m_mateo" -> 1.02f
        "en_f_sarah" -> 1.05f
        "en_m_michael" -> 0.88f
        "en_f_bella" -> 1.10f
        else -> 1.0f
    }
}
