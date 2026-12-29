package com.panoli707.aetherio.nativeapp.player

import androidx.media3.common.Tracks
import java.util.Locale

internal fun Tracks.Group.audioTrackOption(index: Int, id: String, number: Int): PlayerTrackOption {
    val language = Locale.forLanguageTag(getTrackFormat(index).language.orEmpty().replace('_', '-'))
    val spanish = Locale.forLanguageTag("es")
    val label = language.getDisplayName(spanish).takeIf {
        language.language.isNotEmpty() && language.language != "und" &&
            !language.getDisplayLanguage(spanish).equals(language.language, ignoreCase = true)
    }?.replaceFirstChar { it.titlecase(spanish) } ?: "Pista $number"

    return PlayerTrackOption(
        id = id,
        label = label,
        selected = isTrackSelected(index),
        enabled = isTrackSupported(index, /* allowExceedsCapabilities = */ true)
    )
}
