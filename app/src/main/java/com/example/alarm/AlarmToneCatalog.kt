package com.example.alarm

import androidx.annotation.RawRes
import com.example.R

data class AlarmToneOption(
    val id: String,
    val title: String,
    val description: String,
    @RawRes val rawResId: Int? = null,
)

object AlarmToneCatalog {
    const val TONE_CLASSIC = "classic"
    const val TONE_BEEP = "beep"
    const val TONE_CHIME = "chime"
    const val TONE_RADAR = "radar"
    const val TONE_CUSTOM = "custom"

    const val DEFAULT_TONE_ID = TONE_CHIME

    val builtInTones: List<AlarmToneOption> = listOf(
        AlarmToneOption(
            id = TONE_CHIME,
            title = "Dawn Chime",
            description = "Warm rising three-note morning chime",
            rawResId = R.raw.tone_chime,
        ),
        AlarmToneOption(
            id = TONE_CLASSIC,
            title = "Classic Bell",
            description = "Retro twin-bell mechanical alarm ring",
            rawResId = R.raw.tone_classic,
        ),
        AlarmToneOption(
            id = TONE_BEEP,
            title = "Digital Beep",
            description = "Crisp four-pulse bedside clock beep",
            rawResId = R.raw.tone_beep,
        ),
        AlarmToneOption(
            id = TONE_RADAR,
            title = "Pulse Radar",
            description = "Urgent sweeping wake-up radar ping",
            rawResId = R.raw.tone_radar,
        ),
    )

    fun resolveOption(toneId: String, customToneName: String = ""): AlarmToneOption {
        if (toneId == TONE_CUSTOM && customToneName.isNotBlank()) {
            return AlarmToneOption(
                id = TONE_CUSTOM,
                title = customToneName,
                description = "Custom uploaded audio file",
                rawResId = null,
            )
        }
        return builtInTones.firstOrNull { it.id == toneId } ?: builtInTones.first()
    }

    fun rawResForTone(toneId: String): Int {
        return builtInTones.firstOrNull { it.id == toneId }?.rawResId ?: R.raw.tone_chime
    }
}
